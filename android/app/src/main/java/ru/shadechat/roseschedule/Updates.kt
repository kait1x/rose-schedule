package ru.shadechat.roseschedule

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import com.google.gson.JsonArray
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.net.URL
import java.time.Duration
import java.time.Instant
import javax.net.ssl.HttpsURLConnection

data class AppUpdate(val version: String, val notes: String, val apkUrl: String, val size: Long)

sealed interface UpdateState {
    data object Idle : UpdateState
    data object Checking : UpdateState
    data object UpToDate : UpdateState
    data class Available(val update: AppUpdate) : UpdateState
    data class Downloading(val update: AppUpdate, val progress: Float) : UpdateState
    data class Installing(val update: AppUpdate) : UpdateState
    data class Failed(val message: String, val update: AppUpdate? = null) : UpdateState
}

/** Android OTA: new APKs are published as GitHub releases tagged `android-v<version>`. */
object AppVersions {
    const val RELEASES = "https://api.github.com/repos/kait1x/rose-schedule/releases?per_page=20"
    const val TAG_PREFIX = "android-v"
    private val trustedHosts = setOf("github.com", "objects.githubusercontent.com", "release-assets.githubusercontent.com")

    /** Compares dotted versions numerically: 0.10.0 > 0.9.2. Non-numeric parts count as 0. */
    fun compare(a: String, b: String): Int {
        val left = a.split('.').map { it.toIntOrNull() ?: 0 }
        val right = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(left.size, right.size)) {
            val diff = left.getOrElse(i) { 0 }.compareTo(right.getOrElse(i) { 0 })
            if (diff != 0) return diff
        }
        return 0
    }

    /** Picks the newest stable Android release newer than [current] from the GitHub releases JSON. */
    fun pick(json: String, current: String): AppUpdate? {
        val releases = ScheduleJson.gson.fromJson(json, JsonArray::class.java) ?: return null
        return releases.mapNotNull { element ->
            val release = element.asJsonObject
            val tag = release.get("tag_name")?.asString.orEmpty()
            if (!tag.startsWith(TAG_PREFIX)) return@mapNotNull null
            if (release.get("draft")?.asBoolean == true || release.get("prerelease")?.asBoolean == true) return@mapNotNull null
            val asset = release.getAsJsonArray("assets")?.map { it.asJsonObject }
                ?.firstOrNull { it.get("name").asString.endsWith(".apk") } ?: return@mapNotNull null
            val url = asset.get("browser_download_url").asString
            if (!trusted(url)) return@mapNotNull null
            AppUpdate(
                tag.removePrefix(TAG_PREFIX),
                release.get("body")?.takeIf { !it.isJsonNull }?.asString.orEmpty(),
                url,
                asset.get("size")?.asLong ?: 0,
            )
        }.filter { compare(it.version, current) > 0 }.maxWithOrNull { a, b -> compare(a.version, b.version) }
    }

    fun trusted(url: String) = runCatching { URL(url) }.getOrNull()?.let { it.protocol == "https" && it.host in trustedHosts } == true

    fun current(context: Context): String =
        context.packageManager.getPackageInfo(context.packageName, 0).versionName ?: "0"
}

class AppUpdater(private val context: Context) {
    private val prefs = context.getSharedPreferences("updates", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow<UpdateState>(UpdateState.Idle)
    val state = _state.asStateFlow()
    private val apk get() = File(File(context.cacheDir, "updates").apply { mkdirs() }, "update.apk")

    /** Checks GitHub at most every 6 hours unless [force]. */
    suspend fun refresh(force: Boolean) {
        val busy = _state.value.let { it is UpdateState.Checking || it is UpdateState.Downloading || it is UpdateState.Installing }
        if (busy) return
        val last = Instant.ofEpochMilli(prefs.getLong("checked", 0))
        if (!force && Duration.between(last, Instant.now()) < Duration.ofHours(6)) {
            prefs.getString("available", null)?.let { cached ->
                runCatching { AppVersions.pick(cached, AppVersions.current(context)) }.getOrNull()
                    ?.let { _state.value = UpdateState.Available(it) }
            }
            return
        }
        _state.value = UpdateState.Checking
        _state.value = runCatching {
            val json = withContext(Dispatchers.IO) { get(AppVersions.RELEASES) }
            prefs.edit().putLong("checked", System.currentTimeMillis()).putString("available", json).apply()
            AppVersions.pick(json, AppVersions.current(context))
                ?.let { UpdateState.Available(it) } ?: UpdateState.UpToDate
        }.getOrElse { UpdateState.Failed("Не удалось проверить обновления") }
    }

    suspend fun install(update: AppUpdate) {
        if (Build.VERSION.SDK_INT >= 26 && !context.packageManager.canRequestPackageInstalls()) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
            _state.value = UpdateState.Failed("Разреши установку из Rose Schedule и нажми «Обновить» ещё раз", update)
            return
        }
        _state.value = UpdateState.Downloading(update, 0f)
        runCatching {
            withContext(Dispatchers.IO) {
                download(update)
                commit()
            }
            _state.value = UpdateState.Installing(update)
        }.onFailure { _state.value = UpdateState.Failed("Не удалось скачать обновление", update) }
    }

    fun installFailed(message: String?) {
        val update = (_state.value as? UpdateState.Installing)?.update
        _state.value = UpdateState.Failed(message ?: "Установка отменена", update)
    }

    private fun get(url: String): String {
        val connection = URL(url).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 5000
            connection.readTimeout = 8000
            connection.setRequestProperty("Accept", "application/vnd.github+json")
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun download(update: AppUpdate) {
        var url = URL(update.apkUrl)
        // Follow GitHub's redirect to its asset CDN by hand, accepting only GitHub hosts.
        repeat(5) {
            check(AppVersions.trusted(url.toString())) { "Недоверенный адрес" }
            val connection = url.openConnection() as HttpsURLConnection
            try {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 8000
                connection.readTimeout = 15000
                when (connection.responseCode) {
                    in 300..399 -> {
                        url = URL(url, requireNotNull(connection.getHeaderField("Location")))
                        return@repeat
                    }
                    200 -> {
                        val total = connection.contentLengthLong.takeIf { it > 0 } ?: update.size
                        check(total <= MAX_BYTES)
                        connection.inputStream.use { input ->
                            apk.outputStream().use { output ->
                                val buffer = ByteArray(64 * 1024)
                                var done = 0L
                                while (true) {
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    done += read
                                    check(done <= MAX_BYTES)
                                    output.write(buffer, 0, read)
                                    if (total > 0) _state.value = UpdateState.Downloading(update, (done.toFloat() / total).coerceAtMost(1f))
                                }
                            }
                        }
                        return
                    }
                    else -> error("HTTP ${connection.responseCode}")
                }
            } finally {
                connection.disconnect()
            }
        }
        error("Слишком много перенаправлений")
    }

    private fun commit() {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL).apply {
            setAppPackageName(context.packageName)
            if (Build.VERSION.SDK_INT >= 31) setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
        }
        val id = installer.createSession(params)
        installer.openSession(id).use { session ->
            session.openWrite("rose.apk", 0, apk.length()).use { out ->
                apk.inputStream().use { it.copyTo(out) }
                session.fsync(out)
            }
            val mutable = if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0
            val callback = PendingIntent.getBroadcast(
                context, id, Intent(context, UpdateReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or mutable,
            )
            session.commit(callback.intentSender)
        }
    }

    private companion object {
        const val MAX_BYTES = 64L * 1024 * 1024
    }
}

/** Receives PackageInstaller results: asks the user to confirm, or reports a failure. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (val status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                @Suppress("DEPRECATION")
                val confirm = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                    else intent.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
                confirm?.let { context.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }
            PackageInstaller.STATUS_SUCCESS -> Unit
            else -> context.rose.updater.installFailed(
                if (status == PackageInstaller.STATUS_FAILURE_CONFLICT || status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE)
                    "Эта версия подписана другим ключом. Удали приложение и установи APK из релиза вручную"
                else intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE),
            )
        }
    }
}
