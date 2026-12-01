package ru.shadechat.roseschedule

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.SocketTimeoutException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

class RepositoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val group = Profile.PHYSICS
    private val other = Profile.SOCIAL
    private val start = Instant.parse("2026-11-30T07:00:00Z")

    private class MutableClock(var now: Instant) : Clock() {
        override fun instant() = now
        override fun getZone(): ZoneId = ZoneId.of("UTC")
        override fun withZone(zone: ZoneId): Clock = fixed(now, zone)
    }

    private fun repository(download: ScheduleDownload, clock: Clock = Clock.fixed(start, schoolZone)) =
        ScheduleRepository(AtomicScheduleCache(folder.root), download, ::builtin, clock)

    @Test fun offlineFirstStartAndProcessRestartHaveBothProfiles() {
        repeat(2) {
            val repo = repository({ throw SocketTimeoutException() })
            assertFalse(repo.sync(group, true))
            assertNull(repo.data.value.getValue(group).at)
            assertEquals(builtin(group), repo.data.value.getValue(group).json)
            assertEquals(builtin(other), repo.data.value.getValue(other).json)
        }
    }

    @Test fun ttlManualRefreshAndStaleCache() {
        val clock = MutableClock(start)
        var calls = 0
        val repo = repository({ calls++; builtin(it) }, clock)
        assertTrue(repo.sync(group, false))
        clock.now = start.plusSeconds(899)
        assertTrue(repo.sync(group, false))
        assertEquals(1, calls)
        assertTrue(repo.sync(group, true))
        assertEquals(2, calls)
        clock.now = start.plusSeconds(1799)
        assertTrue(repo.sync(group, false))
        assertEquals(3, calls)
    }

    @Test fun networkBadJsonAndPartialPayloadPreserveTheLastValidAtomicFile() {
        val first = builtin(group).replace("География", "Новая география")
        val original = repository({ first })
        assertTrue(original.sync(group, true))
        val expected = original.data.value.getValue(group)
        val actual = File(folder.root, "physics.json")
        val bytes = actual.readBytes()
        val cases = listOf<ScheduleDownload>(
            ScheduleDownload { throw SocketTimeoutException() },
            ScheduleDownload { error("HTTP 503") },
            ScheduleDownload { "" },
            ScheduleDownload { "{}" },
            ScheduleDownload { builtin(group).dropLast(10) },
            ScheduleDownload { """{"times":[["08:20","09:10"]],"week":{"1":["Урок"]}}""" },
        )
        for (failure in cases) {
            val repo = repository(failure)
            assertFalse(repo.sync(group, true))
            assertEquals(expected, repo.data.value.getValue(group))
            assertArrayEquals(bytes, actual.readBytes())
            assertEquals("Ошибка · кэш", repo.status.value.getValue(group).message)
        }
        File(folder.root, "physics.tmp").writeText("Незавершённая запись")
        assertEquals(expected, repository({ error("Офлайн") }).data.value.getValue(group))
    }

    @Test fun cacheCorruptionDoesNotAffectSecondProfile() {
        assertTrue(repository(::builtin).sync(other, true))
        File(folder.root, "physics.json").writeText("Неполный файл")
        val repo = repository({ "" })
        assertNull(repo.data.value.getValue(group).at)
        assertEquals(start, repo.data.value.getValue(other).at)
    }

    @Test fun profileSwitchWhileFirstNetworkRequestIsActive() {
        val entered = CountDownLatch(1)
        val finish = CountDownLatch(1)
        val repo = repository({ profile ->
            if (profile == group) {
                entered.countDown()
                check(finish.await(5, TimeUnit.SECONDS))
            }
            builtin(profile).replace("География", "${profile.label} География")
        })
        val pool = Executors.newSingleThreadExecutor()
        try {
            val work = pool.submit<Boolean> { repo.sync(group, true) }
            assertTrue(entered.await(5, TimeUnit.SECONDS))
            assertTrue(repo.status.value.getValue(group).active)
            assertFalse(repo.status.value.getValue(other).active)
            assertTrue(repo.sync(other, true))
            val visibleAfterSwitch = repo.data.value.getValue(other)
            finish.countDown()
            assertTrue(work.get(5, TimeUnit.SECONDS))
            assertEquals(visibleAfterSwitch, repo.data.value.getValue(other))
            assertTrue(visibleAfterSwitch.json.contains("Соц-эко География"))
            assertTrue(repo.data.value.getValue(group).json.contains("Физмат География"))
        } finally {
            finish.countDown()
            pool.shutdownNow()
        }
    }

    @Test fun strictStructureAndCalendarValidation() {
        val original = builtin(group)
        val invalid = listOf(
            "", "[]", "{}", original + "x", original.dropLast(5),
            original.replace("\"08:20\"", "\"8:20\""),
            original.replace("\"09:10\"", "\"09:25\""),
            original.replace("\"08:20\"", "820"),
            original.replace("\"week\"", "week"),
            original.replace("\"holidays\": []", "\"holidays\": [\"2026-02-29\"]"),
            original.replace("\"rooms\": {}", "\"rooms\": {\"1\":{\"8\":\"1\"}}"),
            original.replace("\"overrides\": {}", "\"overrides\": {\"2026-12-01\":[null,null,null,null,null,null,null,null]}"),
            original.replace("\"homework\": {}", "\"homework\": []"),
        )
        invalid.forEach { assertTrue("Unexpectedly accepted: ${it.take(200)}", runCatching { ScheduleJson.parse(it) }.isFailure) }
        val free = """{"times":[["08:20","09:10"]],"week":{"1":[],"2":[],"3":[],"4":[],"5":[]}}"""
        assertTrue(ScheduleJson.parse(free).week.values.all { it.isEmpty() })
    }

    @Test fun backgroundFailureIsThrottledButManualCanRetry() {
        val clock = MutableClock(start)
        var calls = 0
        val repo = repository({ calls++; throw SocketTimeoutException() }, clock)
        assertFalse(repo.sync(group, false))
        assertFalse(repo.sync(group, false))
        assertEquals(1, calls)
        assertFalse(repo.sync(group, true))
        assertEquals(2, calls)
        clock.now = start.plusSeconds(120)
        assertFalse(repo.sync(group, false))
        assertEquals(3, calls)
    }
}
