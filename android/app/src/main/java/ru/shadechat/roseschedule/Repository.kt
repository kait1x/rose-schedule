package ru.shadechat.roseschedule

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import com.google.gson.JsonObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.net.URL
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.net.ssl.HttpsURLConnection

data class CachedSchedule(val schedule: Schedule, val json: String, val at: Instant?)
data class SyncStatus(val active: Boolean = false, val message: String? = null, val changedAt: Instant? = null)

fun interface ScheduleDownload {
    fun fetch(profile: Profile): String
}

class HttpsScheduleDownload : ScheduleDownload {
    override fun fetch(profile: Profile): String {
        val connection = URL(profile.url).openConnection() as HttpsURLConnection
        try {
            connection.connectTimeout = 4000
            connection.readTimeout = 5000
            connection.instanceFollowRedirects = false
            connection.useCaches = false
            connection.setRequestProperty("Accept", "application/json")
            check(connection.responseCode == 200) { "HTTP ${connection.responseCode}" }
            check(connection.contentLength <= ScheduleJson.MAX_BYTES)
            val deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos()
            return connection.inputStream.use { input ->
                val output = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                while (true) {
                    check(System.nanoTime() < deadline) { "Тайм-аут загрузки" }
                    val read = input.read(buffer)
                    if (read == -1) break
                    check(output.size() + read <= ScheduleJson.MAX_BYTES)
                    output.write(buffer, 0, read)
                }
                check(connection.contentLength < 0 || output.size() == connection.contentLength)
                Charsets.UTF_8.newDecoder().decode(java.nio.ByteBuffer.wrap(output.toByteArray())).toString()
            }
        } finally {
            connection.disconnect()
        }
    }
}

interface ScheduleCache {
    fun read(profile: Profile): CachedSchedule?
    fun write(profile: Profile, value: CachedSchedule)
}

class AtomicScheduleCache(private val directory: File) : ScheduleCache {
    private fun file(profile: Profile) = File(directory, "${profile.key}.json")

    override fun read(profile: Profile): CachedSchedule? = runCatching {
        val root = ScheduleJson.gson.fromJson(file(profile).readText(), JsonObject::class.java)
        check(root.get("profile").asString == profile.key)
        val json = root.get("data").asString
        CachedSchedule(ScheduleJson.parse(json), json, Instant.ofEpochMilli(root.get("at").asLong))
    }.getOrNull()

    override fun write(profile: Profile, value: CachedSchedule) {
        check(directory.isDirectory || directory.mkdirs() || directory.isDirectory)
        val destination = file(profile)
        val encoded = JsonObject().apply {
            addProperty("profile", profile.key)
            addProperty("at", requireNotNull(value.at).toEpochMilli())
            addProperty("data", value.json)
        }.toString().encodeToByteArray()
        val temporary = File(directory, "${profile.key}.tmp")
        try {
            FileOutputStream(temporary).use { output ->
                output.write(encoded)
                output.fd.sync()
            }
            Files.move(temporary.toPath(), destination.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } finally {
            temporary.delete()
        }
    }
}

class ScheduleRepository(
    private val cache: ScheduleCache,
    private val download: ScheduleDownload,
    builtin: (Profile) -> String,
    private val clock: Clock = Clock.systemUTC(),
) {
    private val locks = Profile.entries.associateWith { Any() }
    private val _data = MutableStateFlow(Profile.entries.associateWith { profile ->
        cache.read(profile) ?: builtin(profile).let { CachedSchedule(ScheduleJson.parse(it), it, null) }
    })
    private val _status = MutableStateFlow(Profile.entries.associateWith { SyncStatus() })
    val data = _data.asStateFlow()
    val status = _status.asStateFlow()

    fun sync(profile: Profile, force: Boolean, onStart: () -> Unit = {}): Boolean = synchronized(locks.getValue(profile)) {
        val old = _data.value.getValue(profile)
        val now = clock.instant()
        val age = old.at?.let { Duration.between(it, now) }
        if (!force && age != null && !age.isNegative && age < Duration.ofMinutes(15)) return true
        val attemptAge = _status.value.getValue(profile).changedAt?.let { Duration.between(it, now) }
        if (!force && attemptAge != null && !attemptAge.isNegative && attemptAge < Duration.ofMinutes(2)) return false
        _status.update { it + (profile to SyncStatus(active = true)) }
        val success = try {
            onStart()
            val json = download.fetch(profile)
            val schedule = ScheduleJson.parse(json)
            // Omitting an existing weekday is treated as an incomplete response. To cancel it, use [].
            require(schedule.week.keys.containsAll(old.schedule.week.keys))
            val fresh = CachedSchedule(schedule, json, clock.instant())
            cache.write(profile, fresh)
            _data.update { it + (profile to fresh) }
            true
        } catch (_: Exception) {
            false
        }
        _status.update {
            it + (profile to SyncStatus(
                message = if (success) "Обновлено" else if (old.at == null) "Офлайн · встроенное" else "Ошибка · кэш",
                changedAt = clock.instant(),
            ))
        }
        success
    }
}

enum class RoseTheme(val label: String) {
    System("Системная"), Rose("Rose"), AMOLED("AMOLED"), Lavender("Lavender"), Cream("Cream"),
}

data class Appearance(val theme: RoseTheme = RoseTheme.System, val accent: String = "", val solid: Boolean = false)

data class Preferences(
    val profile: Profile? = null,
    val appearance: Map<Profile, Appearance> = Profile.entries.associateWith { Appearance() },
    val alerts: Set<Profile> = emptySet(),
    val sharedHomeworkUrl: String? = null,
)

class RoseSettings(context: Context) {
    private val prefs = context.getSharedPreferences("rose_settings", Context.MODE_PRIVATE)
    private val _state = MutableStateFlow(read())
    val state = _state.asStateFlow()

    private fun read() = Preferences(
        Profile.from(prefs.getString("profile", null)),
        Profile.entries.associateWith {
            Appearance(
                RoseTheme.entries.firstOrNull { theme -> theme.name == prefs.getString("theme_${it.key}", null) }
                    ?: RoseTheme.System,
                prefs.getString("accent_${it.key}", "")!!,
                prefs.getBoolean("solid_${it.key}", false),
            )
        },
        Profile.entries.filter { prefs.getBoolean("alert_${it.key}", false) }.toSet(),
        prefs.getString("shared_homework_url", null)?.let(::sharedHomeworkAddress),
    )

    @Synchronized
    fun select(profile: Profile) {
        prefs.edit().putString("profile", profile.key).apply()
        _state.value = read()
    }

    @Synchronized
    fun appearance(profile: Profile, value: Appearance) {
        prefs.edit().putString("theme_${profile.key}", value.theme.name)
            .putString("accent_${profile.key}", value.accent)
            .putBoolean("solid_${profile.key}", value.solid).apply()
        _state.value = read()
    }

    @Synchronized
    fun alerts(profile: Profile, enabled: Boolean) {
        prefs.edit().putBoolean("alert_${profile.key}", enabled).apply()
        _state.value = read()
    }

    @Synchronized
    fun saveSharedHomeworkUrl(value: String): Boolean {
        val validated = if (value.isBlank()) null else sharedHomeworkAddress(value) ?: return false
        val edit = prefs.edit()
        if (validated == null) edit.remove("shared_homework_url")
        else edit.putString("shared_homework_url", validated)
        edit.apply()
        _state.value = read()
        return true
    }

    fun widget(id: Int) = Profile.from(prefs.getString("widget_$id", null))

    fun setWidget(id: Int, profile: Profile) = prefs.edit().putString("widget_$id", profile.key).apply()

    fun removeWidgets(ids: IntArray) {
        val edit = prefs.edit()
        ids.forEach { edit.remove("widget_$it") }
        edit.apply()
    }

    fun alertSent(key: String) = prefs.getString("sent_$key", null)
    fun setAlertSent(key: String, value: String) = prefs.edit().putString("sent_$key", value).apply()
}

class RoseApp : android.app.Application() {
    val settings by lazy { RoseSettings(this) }
    val repository by lazy {
        ScheduleRepository(
            AtomicScheduleCache(File(filesDir, "schedule")),
            HttpsScheduleDownload(),
            { profile -> assets.open("${profile.key}/RoseSchedule-data.json").bufferedReader().use { it.readText() } },
        )
    }

    val edits by lazy { LocalEdits(this) }
    val updater by lazy { AppUpdater(this) }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        WidgetRuntime.renderAll(this)
    }

    fun schedule(profile: Profile) = edits.apply(profile, repository.data.value.getValue(profile).schedule)
}

val Context.rose: RoseApp get() = applicationContext as RoseApp
