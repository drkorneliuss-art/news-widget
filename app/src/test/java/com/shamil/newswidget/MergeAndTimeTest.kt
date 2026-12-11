package com.shamil.newswidget

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class MergeAndTimeTest {
    private fun p(ch: String, id: Long, t: Long) = Post(ch, ch, id, "t$id", "", t)

    @Test fun mergeSortsNewestFirstAndKeepsOldForFailedChannel() {
        val old = listOf(p("a", 1, 100), p("b", 5, 300), p("gone", 9, 999))
        val fresh = mapOf("a" to listOf(p("a", 2, 400), p("a", 1, 100)))
        val m = Merge.merge(fresh, old, setOf("a", "b"), 10)
        assertEquals(listOf("a/2", "b/5", "a/1"), m.map { it.key })
    }

    @Test fun mergeRespectsLimit() {
        val fresh = mapOf("a" to (1..100L).map { p("a", it, it) })
        assertEquals(60, Merge.merge(fresh, emptyList(), setOf("a"), 60).size)
    }

    @Test fun relativeTime() {
        val z = ZoneId.of("Asia/Dushanbe")
        val now = ZonedDateTime.of(2026, 12, 11, 13, 0, 0, 0, z).toInstant().toEpochMilli()
        assertEquals("только что", TimeFormat.relative(now - 20_000, now, z))
        assertEquals("5 мин назад", TimeFormat.relative(now - 5 * 60_000, now, z))
        assertEquals("10:15", TimeFormat.relative(now - (2 * 60 + 45) * 60_000L, now, z))
        assertEquals("вчера 23:00", TimeFormat.relative(now - 14 * 3600_000L, now, z))
        assertEquals("09.12 13:00", TimeFormat.relative(now - 48 * 3600_000L, now, z))
    }
}
