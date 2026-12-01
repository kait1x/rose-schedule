package ru.shadechat.roseschedule

import org.junit.Assert.*
import org.junit.Test
import java.io.File
import java.time.Clock
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

internal fun builtin(profile: Profile) = File("src/main/assets/${profile.key}/RoseSchedule-data.json").readText()
internal val monday: LocalDate = LocalDate.parse("2026-11-30")
internal val schoolZone = ScheduleEngine.SCHOOL_ZONE
internal fun moscow(date: LocalDate, time: String): Instant = date.atTime(LocalTime.parse(time)).atZone(schoolZone).toInstant()

class ScheduleEngineTest {
    private val physics = ScheduleJson.parse(builtin(Profile.PHYSICS))
    private val social = ScheduleJson.parse(builtin(Profile.SOCIAL))
    private fun engine(time: String, date: LocalDate = monday) =
        ScheduleEngine(Clock.fixed(moscow(date, time), ZoneId.of("UTC")))

    @Test fun bundledProfilesMatchAll35Slots() {
        val p = physics.week.toSortedMap().values.flatten()
        val s = social.week.toSortedMap().values.flatten()
        assertTrue(physics.week.values.all { it.size == 7 })
        assertTrue(social.week.values.all { it.size == 7 })
        assertEquals(35, p.size)
        assertEquals(35, s.size)
        assertEquals(28, p.zip(s).count { (a, b) -> a == b })
        assertEquals(5, p.count { it == "Физика (профиль)" })
        assertEquals(2, p.count { it == "История (база)" })
        assertEquals(5, s.count { it == "История (профиль)" })
        assertEquals(2, s.count { it == "Физика (база)" })
        assertEquals("Физика (профиль)", physics.week.getValue(DayOfWeek.MONDAY)[6])
        assertEquals("История (профиль)", social.week.getValue(DayOfWeek.MONDAY)[6])
    }

    @Test fun mondayAcceptanceTableBothProfiles() {
        data class Row(val time: String, val mode: Mode, val index: Int, val bell: String, val done: Int)
        val rows = listOf(
            Row("08:19", Mode.UPCOMING, 0, "08:20", 0),
            Row("08:20", Mode.ACTIVE, 0, "09:10", 0),
            Row("09:10", Mode.BREAK, 1, "09:20", 1),
            Row("09:20", Mode.ACTIVE, 1, "10:00", 1),
            Row("13:45", Mode.BREAK, 6, "13:55", 6),
            Row("13:55", Mode.ACTIVE, 6, "14:35", 6),
            Row("14:35", Mode.FINISHED, 0, "08:20", 7),
        )
        for (data in listOf(physics, social)) {
            for ((time, mode, index, bell, done) in rows) {
                val state = engine(time).state(data)
                val lesson = state.main!!
                assertEquals(time, mode, state.mode)
                assertEquals(time, index, lesson.index)
                assertEquals(time, bell, (if (mode == Mode.ACTIVE) lesson.bell.end else lesson.bell.start).toString())
                assertEquals(time, done, state.done)
                if (index == 6) assertTrue(state.following.isEmpty())
            }
            assertEquals("Разговоры о важном", engine("08:19").state(data).main!!.name)
            assertEquals("Геометрия", engine("14:35").state(data).main!!.name)
        }
        assertEquals("Физика (профиль)", engine("09:10").state(physics).main!!.name)
        assertEquals("История (профиль)", engine("09:10").state(social).main!!.name)
    }

    @Test fun futurePanelStaysInSameDayAndHasZeroToThreeRows() {
        for ((time, count) in listOf("09:20" to 3, "12:15" to 2, "13:05" to 1, "13:55" to 0)) {
            val state = engine(time).state(physics)
            assertEquals(count, state.following.size)
            assertTrue(state.following.all { it.date == state.main!!.date && it.index > state.main.index })
        }
        val finished = engine("14:35").state(physics)
        assertTrue(finished.following.all { it.date == monday.plusDays(1) })
    }

    @Test fun weekendAndFridayWrap() {
        val friday = engine("15:00", monday.plusDays(4)).state(physics)
        assertEquals(Mode.FINISHED, friday.mode)
        assertEquals(monday.plusWeeks(1), friday.main!!.date)
        for (i in 5L..6L) {
            val weekend = engine("08:20", monday.plusDays(i)).state(physics)
            assertEquals(Mode.FREE, weekend.mode)
            assertEquals(monday.plusWeeks(1), weekend.main!!.date)
            assertTrue(weekend.today.isEmpty())
        }
    }

    @Test fun nullSlotOverrideHolidayAndNotes() {
        val data = physics.copy(
            overrides = mapOf(monday to listOf("Новый урок", null, "География"), monday.plusDays(2) to emptyList()),
            holidays = setOf(monday, monday.plusDays(1)),
            rooms = mapOf(DayOfWeek.MONDAY to mapOf(2 to "Б–17")),
            homework = mapOf(monday to mapOf(2 to "§ 12")),
        )
        val lessons = engine("09:25").lessons(data, monday)
        assertEquals(listOf(0, 2), lessons.map { it.index })
        assertEquals("10:20", lessons.last().bell.start.toString())
        assertEquals("Б–17", lessons.last().room)
        assertEquals("§ 12", lessons.last().homework)
        assertTrue(lessons.first().changed)
        assertFalse(lessons.last().changed)
        val gap = engine("09:25").state(data)
        assertEquals(Mode.BREAK, gap.mode)
        assertEquals(1, gap.done)
        assertEquals(1, gap.day.indexOf(gap.main))
        assertEquals(monday.plusDays(3), engine("15:00").state(data).main!!.date)
        assertEquals(data, ScheduleJson.parse(ScheduleJson.encode(data)))
    }

    @Test fun searchesTwoWeeksAndAtMostSixtyDays() {
        val canceled = (0L..13L).map { monday.plusDays(it) }.toSet()
        assertEquals(monday.plusDays(14), engine("07:00").state(physics.copy(holidays = canceled)).main!!.date)
        val sixty = monday.plusDays(60)
        val empty = physics.copy(week = emptyMap(), overrides = mapOf(sixty.plusDays(1) to listOf("Урок")))
        assertNull(engine("07:00").state(empty).main)
        assertEquals(Mode.FREE, engine("07:00").state(empty).mode)
        assertEquals(sixty, engine("07:00").state(empty.copy(overrides = mapOf(sixty to listOf("Урок")))).main!!.date)
    }

    @Test fun schoolDateIsIndependentOfDeviceClockZone() {
        val instant = Instant.parse("2026-12-31T22:30:00Z")
        val clock = Clock.fixed(instant, ZoneId.of("America/New_York"))
        assertEquals(LocalDate.parse("2027-01-01"), ScheduleEngine(clock).state(physics).date)
        assertEquals(LocalDate.parse("2026-12-31"), ScheduleEngine(clock, ZoneId.of("UTC")).state(physics).date)
        val engine = ScheduleEngine(clock)
        assertEquals(LocalDate.parse("2026-12-28"), engine.weekStart(engine.state(physics).date, 0))
        assertEquals(LocalDate.parse("2027-01-04"), engine.weekStart(engine.state(physics).date, 1))
        assertEquals(Instant.parse("2027-01-01T04:20:00Z"), engine.state(physics).nextBoundary)
    }

    @Test fun nextBoundaryIsStrictlyFutureAndRespectsExactBell() {
        val before = engine("07:00").state(physics)
        assertFalse(before.showBell)
        assertEquals(moscow(monday, "07:20"), before.nextBoundary)
        val near = engine("07:20").state(physics)
        assertTrue(near.showBell)
        assertEquals(moscow(monday, "08:20"), near.nextBoundary)
        assertEquals(moscow(monday, "09:10"), engine("08:20").state(physics).nextBoundary)
        assertEquals(moscow(monday, "09:20"), engine("09:10").state(physics).nextBoundary)
        val exact = LocalDateTime.parse("2026-11-30T09:10:00").atZone(schoolZone).toInstant()
        val prior = ScheduleEngine(Clock.fixed(exact.minusMillis(1), schoolZone)).state(physics)
        assertEquals(Mode.ACTIVE, prior.mode)
    }
}
