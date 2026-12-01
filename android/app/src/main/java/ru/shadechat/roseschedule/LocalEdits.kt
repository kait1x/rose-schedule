package ru.shadechat.roseschedule

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.DayOfWeek
import java.time.LocalDate

/** Local changes overlay the shared schedule and remain isolated by profile. */
class LocalEdits(context: Context) {
    private val prefs = context.getSharedPreferences("rose_local_edits", Context.MODE_PRIVATE)
    private val _revision = MutableStateFlow(0)
    val revision = _revision.asStateFlow()

    fun apply(profile: Profile, schedule: Schedule): Schedule {
        val prefix = "${profile.key}/"
        val week = schedule.week.toMutableMap()
        val overrides = schedule.overrides.toMutableMap()
        val homework = schedule.homework.toMutableMap()
        val holidays = schedule.holidays.toMutableSet()
        prefs.all.forEach { (key, value) ->
            if (!key.startsWith(prefix) || value !is String) return@forEach
            val parts = key.removePrefix(prefix).split('/')
            when (parts[0]) {
                "week" -> week[DayOfWeek.of(parts[1].toInt())] = slots(value, schedule.times.size)
                "override" -> overrides[LocalDate.parse(parts[1])] = slots(value, schedule.times.size)
                "homework" -> {
                    val date = LocalDate.parse(parts[1])
                    val index = parts[2].toInt()
                    if (index < schedule.times.size) {
                        val notes = homework[date].orEmpty().toMutableMap()
                        if (value.isBlank()) notes.remove(index) else notes[index] = value
                        homework[date] = notes
                    }
                }
                "holiday" -> if (value == "true") holidays.add(LocalDate.parse(parts[1]))
                    else holidays.remove(LocalDate.parse(parts[1]))
            }
        }
        return schedule.copy(week = week, overrides = overrides, homework = homework, holidays = holidays)
    }

    private fun slots(value: String, count: Int) =
        if (value.isEmpty()) emptyList() else value.lines().take(count).map { it.trim().ifEmpty { null } }

    fun week(profile: Profile, day: DayOfWeek, value: String?) = save(profile, "week/${day.value}", value)
    fun override(profile: Profile, date: LocalDate, value: String?) = save(profile, "override/$date", value)
    fun homework(profile: Profile, date: LocalDate, index: Int, value: String?) =
        save(profile, "homework/$date/$index", value)
    fun holiday(profile: Profile, date: LocalDate, value: Boolean?) = save(profile, "holiday/$date", value?.toString())

    @Synchronized
    private fun save(profile: Profile, key: String, value: String?) {
        prefs.edit().putString("${profile.key}/$key", value).apply()
        _revision.value += 1
    }
}
