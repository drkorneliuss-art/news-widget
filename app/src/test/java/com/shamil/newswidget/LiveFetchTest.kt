package com.shamil.newswidget

import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/** Живая проверка с сетью: ./gradlew testDebugUnitTest -Dlive=1 --tests '*LiveFetchTest*' */
class LiveFetchTest {
    @Test fun fetchBothDefaultChannels() {
        assumeTrue(System.getProperty("live") == "1")
        val z = ZoneId.of("Asia/Dushanbe")
        val all = ArrayList<Post>()
        for (c in Store.DEFAULTS) {
            val page = TgFetcher.fetch(c.username)
            println("LIVE @${c.username} «${page.title}»: ${page.posts.size} постов")
            assertTrue(page.posts.isNotEmpty())
            all += page.posts
        }
        val merged = Merge.merge(all.groupBy { it.channel }, emptyList(), all.map { it.channel.lowercase() }.toSet(), 60)
        merged.take(6).forEach {
            println("LIVE ${it.channelTitle} | ${Instant.ofEpochMilli(it.timeMillis).atZone(z).toLocalDateTime()} | ${it.title} | ${it.link}")
        }
        val out = java.io.File(System.getProperty("user.dir"), "build/live_posts.json")
        out.parentFile.mkdirs()
        out.writeText(merged.joinToString(",\n", "[", "]") { p ->
            fun q(x: String) = org.json.JSONObject.quote(x)
            "{\"ch\":${q(p.channelTitle)},\"u\":${q(p.channel)},\"t\":${p.timeMillis},\"title\":${q(p.title)},\"body\":${q(p.body)}}"
        })
        var failed = false
        try { TgFetcher.fetch("zloyprof") } catch (e: TgFetcher.NotAChannel) { failed = true }
        println("LIVE validation of @zloyprof rejected=$failed")
        assertTrue(failed)
    }
}
