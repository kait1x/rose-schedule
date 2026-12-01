package ru.shadechat.roseschedule

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Clock
import java.time.LocalDate

class WidgetContentTest {
    private val schedule = ScheduleJson.parse(builtin(Profile.PHYSICS))
    private fun state(day: LocalDate, time: String, data: Schedule = schedule) =
        ScheduleEngine(Clock.fixed(moscow(day, time), schoolZone)).state(data)

    @Test fun tomorrowIsStatedOnlyByWidgetContext() {
        val afterSchool = state(monday, "14:35")
        assertEquals("Расписание на завтра", afterSchool.widgetContext(false))
        assertEquals("На завтра", afterSchool.widgetContext(true))
        assertEquals("Вторник, 1 дек.", afterSchool.main!!.date.widgetHeader(false))
        assertEquals("08:20 – 09:10", afterSchool.widgetTime())
    }

    @Test fun aLaterSchoolDayIsNotDescribedAsTomorrow() {
        val friday = state(monday.plusDays(4), "15:00")
        assertEquals("Ближайшие уроки", friday.widgetContext(false))
        assertEquals(monday.plusWeeks(1), friday.main!!.date)
        assertEquals("08:20 – 09:10", friday.widgetTime())
    }

    @Test fun runningLessonBreakAndEmptyScheduleHaveDistinctContent() {
        val active = state(monday, "09:20")
        assertEquals("Сейчас идёт", active.widgetContext(false))
        assertEquals("До 10:00", active.widgetTime())
        val breakState = state(monday, "09:10")
        assertEquals("Перемена", breakState.widgetContext(false))
        assertEquals("С 09:20", breakState.widgetTime())
        val empty = state(monday, "09:10", schedule.copy(week = emptyMap()))
        assertNull(empty.widgetContext(false))
        assertNull(empty.widgetTime())
    }
}
