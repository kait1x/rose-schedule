package ru.shadechat.roseschedule

import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class Profile(val key: String, val label: String, val folder: String) {
    PHYSICS("physics", "Физмат", ""),
    SOCIAL("soc-eco", "Соц-эко", "soc-eco/");

    val url get() = "https://raw.githubusercontent.com/kait1x/rose-schedule/main/${folder}RoseSchedule-data.json"

    companion object {
        fun from(key: String?) = entries.firstOrNull { it.key == key }
    }
}

data class Bell(val start: LocalTime, val end: LocalTime)

data class Schedule(
    val times: List<Bell>,
    val week: Map<DayOfWeek, List<String?>>,
    val rooms: Map<DayOfWeek, Map<Int, String>>,
    val overrides: Map<LocalDate, List<String?>>,
    val homework: Map<LocalDate, Map<Int, String>>,
    val holidays: Set<LocalDate>,
)

data class Lesson(
    val name: String,
    val index: Int,
    val date: LocalDate,
    val bell: Bell,
    val start: Instant,
    val end: Instant,
    val room: String?,
    val homework: String?,
    val changed: Boolean,
)

enum class Mode(val label: String, val compact: String) {
    ACTIVE("СЕЙЧАС ИДЁТ", "СЕЙЧАС"),
    BREAK("ПЕРЕМЕНА", "ПЕРЕМЕНА"),
    UPCOMING("СЛЕДУЮЩИЙ УРОК", "СЛЕДУЮЩИЙ"),
    FINISHED("УРОКИ ЗАКОНЧИЛИСЬ", "УРОКИ ОКОНЧЕНЫ"),
    FREE("СВОБОДНЫЙ ДЕНЬ", "СВОБОДНЫЙ ДЕНЬ"),
}

data class ScheduleState(
    val date: LocalDate,
    val mode: Mode,
    val now: Instant,
    val nextBoundary: Instant,
    val today: List<Lesson>,
    val done: Int,
    val day: List<Lesson>,
    val main: Lesson?,
    val following: List<Lesson>,
) {
    val showBell: Boolean get() = main != null && when (mode) {
        Mode.ACTIVE, Mode.BREAK -> true
        Mode.UPCOMING -> main.start <= now.plusSeconds(3600)
        else -> false
    }
}

class ScheduleEngine(private val clock: Clock = Clock.systemUTC(), private val zone: ZoneId = SCHOOL_ZONE) {
    fun lessons(schedule: Schedule, date: LocalDate): List<Lesson> {
        val standard = schedule.week[date.dayOfWeek].orEmpty()
        val replacement = schedule.overrides[date]
        val subjects = replacement ?: if (date in schedule.holidays) emptyList() else standard
        return subjects.mapIndexedNotNull { index, name ->
            if (name == null) return@mapIndexedNotNull null
            val bell = schedule.times[index]
            Lesson(
                name, index, date, bell,
                date.atTime(bell.start).atZone(zone).toInstant(),
                date.atTime(bell.end).atZone(zone).toInstant(),
                schedule.rooms[date.dayOfWeek]?.get(index),
                schedule.homework[date]?.get(index),
                replacement != null && name != standard.getOrNull(index),
            )
        }
    }

    fun state(schedule: Schedule): ScheduleState {
        val now = clock.instant()
        val date = now.atZone(zone).toLocalDate()
        val today = lessons(schedule, date)
        val done = today.count { it.end <= now }
        val day = if (done < today.size) today else (1..60).asSequence()
            .map { lessons(schedule, date.plusDays(it.toLong())) }
            .firstOrNull { it.isNotEmpty() }.orEmpty()
        val remaining = day.dropWhile { it.end <= now }
        val main = remaining.firstOrNull()
        val mode = when {
            main == null -> Mode.FREE
            main.start <= now -> Mode.ACTIVE
            main.date != date -> if (today.isEmpty()) Mode.FREE else Mode.FINISHED
            done == 0 -> Mode.UPCOMING
            else -> Mode.BREAK
        }
        val midnight = date.plusDays(1).atStartOfDay(zone).toInstant()
        val boundary = when (mode) {
            Mode.ACTIVE -> main!!.end
            Mode.BREAK -> main!!.start
            Mode.UPCOMING -> main!!.start.minusSeconds(3600).takeIf { it > now } ?: main.start
            else -> midnight
        }
        return ScheduleState(date, mode, now, minOf(midnight, boundary), today, done, day, main, remaining.drop(1).take(3))
    }

    fun weekStart(date: LocalDate, offset: Int) =
        date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)).plusWeeks(offset.toLong())

    companion object {
        val SCHOOL_ZONE: ZoneId = ZoneId.of("Europe/Moscow")
    }
}

private val russian = Locale.forLanguageTag("ru")
private val dateFormat = DateTimeFormatter.ofPattern("dd.MM", russian)
private val dayFormat = DateTimeFormatter.ofPattern("EEEE", russian)
fun LocalDate.shortDate(): String = format(dateFormat)
fun LocalDate.dayName(): String = format(dayFormat).replaceFirstChar { it.titlecase(russian) }
fun LocalDate.dayLabel(today: LocalDate): String = when (this) {
    today -> "Сегодня"
    today.plusDays(1) -> "Завтра"
    else -> "${dayName()} · ${shortDate()}"
}
