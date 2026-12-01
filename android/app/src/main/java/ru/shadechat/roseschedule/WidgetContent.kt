package ru.shadechat.roseschedule

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val headerFormat = DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.forLanguageTag("ru"))

internal fun LocalDate.widgetHeader(compact: Boolean): String =
    if (compact) shortDate() else format(headerFormat).replaceFirstChar { it.titlecase() }

internal fun ScheduleState.widgetContext(compact: Boolean): String? {
    val lesson = main ?: return null
    return when {
        lesson.date == date.plusDays(1) -> if (compact) "На завтра" else "Расписание на завтра"
        lesson.date != date -> if (compact) "Ближайшие" else "Ближайшие уроки"
        mode == Mode.ACTIVE -> "Сейчас идёт"
        mode == Mode.BREAK -> "Перемена"
        else -> "Следующий урок"
    }
}

internal fun ScheduleState.widgetTime(): String? {
    val lesson = main ?: return null
    return when (mode) {
        Mode.ACTIVE -> "До ${lesson.bell.end}"
        Mode.BREAK -> "С ${lesson.bell.start}"
        else -> "${lesson.bell.start} – ${lesson.bell.end}"
    }
}
