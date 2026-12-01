package ru.shadechat.roseschedule

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.util.concurrent.TimeUnit

class RoseWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { WidgetRuntime.render(context, it) }
        WidgetRuntime.reconcile(context)
    }

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) {
        WidgetRuntime.render(context, id)
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        context.rose.settings.removeWidgets(ids)
        WidgetRuntime.reconcile(context)
    }

    override fun onDisabled(context: Context) {
        WidgetRuntime.reconcile(context)
    }

    override fun onRestored(context: Context, oldIds: IntArray, newIds: IntArray) {
        oldIds.zip(newIds).forEach { (old, new) ->
            context.rose.settings.widget(old)?.let { context.rose.settings.setWidget(new, it) }
        }
        context.rose.settings.removeWidgets(oldIds.filterNot { it in newIds }.toIntArray())
    }
}

class RefreshReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val widgetId = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        if (widgetId !in WidgetRuntime.ids(context)) return
        if (intent.action == PINNED) {
            val profile = context.rose.settings.widget(widgetId) ?: Profile.from(intent.getStringExtra("profile")) ?: return
            context.rose.settings.setWidget(widgetId, profile)
            WidgetRuntime.render(context, widgetId)
            WidgetRuntime.reconcile(context)
            WidgetRuntime.requestSync(context, profile, false)
        } else {
            context.rose.settings.widget(widgetId)?.let { WidgetRuntime.requestSync(context, it, true) }
        }
    }

    companion object {
        const val PINNED = "ru.shadechat.roseschedule.PINNED"
    }
}

class BoundaryReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            TICK, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED, Intent.ACTION_LOCALE_CHANGED -> {
                WidgetRuntime.renderAll(context)
                WidgetRuntime.reconcile(context)
            }
        }
    }

    companion object {
        const val TICK = "ru.shadechat.roseschedule.TICK"
    }
}

class SyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val context = applicationContext
        val profile = Profile.from(inputData.getString("profile"))
        val profiles = profile?.let(::setOf) ?: WidgetRuntime.backgroundProfiles(context)
        var success = true
        for (group in profiles) {
            val result = context.rose.repository.sync(group, inputData.getBoolean("force", false)) {
                WidgetRuntime.renderAll(context, group)
            }
            success = success && result
            WidgetRuntime.renderAll(context, group)
        }
        WidgetRuntime.reconcile(context)
        if (success) Result.success() else Result.failure()
    }
}

object WidgetRuntime {
    private const val PERIODIC = "rose-periodic-sync"
    private const val CHANNEL = "lesson_starts"
    private const val ALERT_SECONDS = 300L

    fun ids(context: Context): IntArray = AppWidgetManager.getInstance(context)
        .getAppWidgetIds(ComponentName(context, RoseWidget::class.java))

    fun backgroundProfiles(context: Context): Set<Profile> =
        ids(context).map(context.rose.settings::widget).filterNotNull().toSet() + context.rose.settings.state.value.alerts

    private fun pending(context: Context, id: Int, intent: Intent): PendingIntent =
        PendingIntent.getBroadcast(context, id, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)

    fun openWeek(context: Context, profile: Profile, id: Int): PendingIntent =
        PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).putExtra("profile", profile.key).putExtra("week", true)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    fun renderAll(context: Context, profile: Profile? = null) {
        ids(context).filter { profile == null || context.rose.settings.widget(it) == profile }
            .forEach { render(context, it) }
    }

    fun render(context: Context, id: Int) {
        val profile = context.rose.settings.widget(id) ?: return
        val manager = AppWidgetManager.getInstance(context)
        val options = manager.getAppWidgetOptions(id)
        val schedule = context.rose.schedule(profile)
        val state = ScheduleEngine().state(schedule)
        val appearance = context.rose.settings.state.value.appearance.getValue(profile)
        val status = context.rose.repository.status.value.getValue(profile)
        val open = openWeek(context, profile, id)
        val refresh = pending(context, id, Intent(context, RefreshReceiver::class.java)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
        fun at(width: Float, height: Float): RemoteViews = WidgetViews.render(
            context, profile, appearance, state, width, height, status,
            context.rose.repository.data.value.getValue(profile).at,
        ).apply {
            setOnClickPendingIntent(R.id.widget_root, open)
            setOnClickPendingIntent(R.id.refresh, refresh)
        }

        val minWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 306).coerceAtLeast(105)
        val maxHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 160).coerceAtLeast(105)
        val views = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            val sizes = widgetSizes(options).orEmpty().filter { it.width >= 100 && it.height >= 100 }.distinct().take(6)
            if (sizes.isEmpty()) at(minWidth.toFloat(), maxHeight.toFloat())
            else RemoteViews(sizes.associateWith { at(it.width, it.height) })
        } else {
            val maxWidth = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, minWidth)
            val minHeight = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, maxHeight)
            RemoteViews(at(maxWidth.toFloat(), minHeight.toFloat()), at(minWidth.toFloat(), maxHeight.toFloat()))
        }
        manager.updateAppWidget(id, views)
    }

    @RequiresApi(31)
    @Suppress("DEPRECATION")
    private fun widgetSizes(options: Bundle): ArrayList<SizeF>? =
        if (Build.VERSION.SDK_INT >= 33) options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, SizeF::class.java)
        else options.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES)

    fun requestSync(context: Context, profile: Profile, force: Boolean) {
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setInputData(workDataOf("profile" to profile.key, "force" to force)).build()
        // Queue one manual refresh independently of automatic work, even without connectivity.
        val key = "rose-${profile.key}-${if (force) "manual" else "open"}"
        WorkManager.getInstance(context).enqueueUniqueWork(key, ExistingWorkPolicy.KEEP, request)
    }

    @Synchronized
    fun reconcile(context: Context) {
        val profiles = backgroundProfiles(context)
        val work = WorkManager.getInstance(context)
        val alarm = context.getSystemService(AlarmManager::class.java)
        val callback = pending(context, 0, Intent(context, BoundaryReceiver::class.java).setAction(BoundaryReceiver.TICK))
        if (profiles.isEmpty()) {
            alarm.cancel(callback)
            work.cancelUniqueWork(PERIODIC)
            return
        }

        val request = PeriodicWorkRequestBuilder<SyncWorker>(30, TimeUnit.MINUTES, 10, TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .build()
        work.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.KEEP, request)
        val alerts = context.rose.settings.state.value.alerts
        val engine = ScheduleEngine()
        var boundary: Instant? = null
        for (profile in profiles) {
            val state = engine.state(context.rose.schedule(profile))
            var next = state.nextBoundary
            val status = context.rose.repository.status.value.getValue(profile)
            val statusExpiry = status.changedAt?.plusSeconds(45)
            if (statusExpiry != null && statusExpiry > state.now && ids(context).isNotEmpty()) {
                next = minOf(next, statusExpiry)
            }
            if (profile in alerts && notificationsAllowed(context)) {
                for (lesson in state.today) {
                    if (lesson.start <= state.now) continue
                    val alertAt = lesson.start.minusSeconds(ALERT_SECONDS)
                    if (alertAt > state.now) {
                        next = minOf(next, alertAt)
                        break
                    }
                    val token = "${lesson.date}/${lesson.index}/${lesson.bell.start}"
                    if (context.rose.settings.alertSent(profile.key) != token) {
                        notify(context, profile, lesson)
                        context.rose.settings.setAlertSent(profile.key, token)
                    }
                }
            }
            boundary = boundary?.let { minOf(it, next) } ?: next
        }
        boundary?.let { alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, it.toEpochMilli(), callback) }
    }

    fun notificationsAllowed(context: Context): Boolean =
        (Build.VERSION.SDK_INT < 33 || context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED) && context.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    @SuppressLint("MissingPermission")
    private fun notify(context: Context, profile: Profile, lesson: Lesson) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, "Начало уроков", NotificationManager.IMPORTANCE_DEFAULT))
        val id = 1000 + profile.ordinal * 100 + lesson.index
        manager.notify(id, Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_book)
            .setContentTitle(lesson.name)
            .setContentText("${profile.label} · Начало в ${lesson.bell.start}")
            .setContentIntent(openWeek(context, profile, id))
            .setAutoCancel(true)
            .setTimeoutAfter(Duration.between(Instant.now(), lesson.start).toMillis().coerceAtLeast(1))
            .build())
    }
}
