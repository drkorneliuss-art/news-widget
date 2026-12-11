package com.shamil.newswidget

import org.junit.Assert.*
import org.junit.Test

class TgParserTest {
    private fun fixture(name: String) = javaClass.classLoader!!.getResource("fixtures/$name")!!.readText()

    @Test fun parsesZloyProof() {
        val html = fixture("proofzzz.html")
        assertTrue(TgParser.isChannelFeed(html))
        val page = TgParser.parse(html, "proofzzz")
        assertTrue(page.title.contains("Пруф"))
        assertTrue("постов: ${page.posts.size}", page.posts.size >= 10)
        checkCommon(page, "proofzzz")
    }

    @Test fun parsesSharij() {
        val html = fixture("ASupersharij.html")
        assertTrue(TgParser.isChannelFeed(html))
        val page = TgParser.parse(html, "ASupersharij")
        assertEquals("Анатолий Шарий", page.title)
        assertTrue("постов: ${page.posts.size}", page.posts.size >= 5)
        checkCommon(page, "ASupersharij")
    }

    private fun checkCommon(page: ChannelPage, user: String) {
        val p = page.posts
        assertTrue(p.all { it.channel.equals(user, true) })
        assertTrue(p.all { it.id > 0 })
        assertTrue(p.all { it.timeMillis > 1_600_000_000_000L })
        assertTrue(p.all { it.title.isNotBlank() })
        assertTrue(p.all { !it.title.contains('<') && !it.body.contains("<br") })
        assertTrue(p.all { it.title.length <= TgParser.TITLE_MAX + 1 })
        assertEquals(p.sortedByDescending { it.timeMillis }, p)
        assertEquals(p.size, p.map { it.id }.toSet().size)
        assertTrue(p.first().link.matches(Regex("https://t\\.me/$user/\\d+", RegexOption.IGNORE_CASE)))
        p.take(3).forEach { println("[${page.title}] ${it.id} ${java.time.Instant.ofEpochMilli(it.timeMillis)} | ${it.title}") }
    }

    @Test fun noPreviewChannelIsNotAFeed() {
        // t.me/s/zloyprof отдаёт 302 на t.me/zloyprof (3 подписчика, без веб-превью)
        val html = fixture("no_preview_zloyprof.html")
        assertFalse(TgParser.isChannelFeed(html))
        assertTrue(TgParser.parse(html, "zloyprof").posts.isEmpty())
    }

    @Test fun mediaOnlyAndHtml() {
        val html = """
            <div class="tgme_channel_info"><div class="tgme_channel_info_header_title"><span>Тест</span></div></div>
            <div class="tgme_widget_message" data-post="test_chan/10">
              <a class="tgme_widget_message_photo_wrap" href="#"></a>
              <div class="tgme_widget_message_date"><time datetime="2026-12-11T08:00:00+00:00">08:00</time></div>
            </div>
            <div class="tgme_widget_message" data-post="test_chan/11">
              <a class="tgme_widget_message_video_player" href="#"></a>
              <div class="tgme_widget_message_date"><time datetime="2026-12-11T09:00:00+00:00">09:00</time></div>
            </div>
            <div class="tgme_widget_message" data-post="test_chan/12">
              <div class="tgme_widget_message_text"><b>Главное</b> за день<br/>Вторая &amp; строка<br><a href="x">ссылка</a></div>
              <div class="tgme_widget_message_date"><time datetime="2026-12-11T10:00:00+00:00">10:00</time></div>
            </div>
        """.trimIndent()
        val page = TgParser.parse(html, "test_chan")
        assertEquals("Тест", page.title)
        assertEquals(listOf(12L, 11L, 10L), page.posts.map { it.id })
        assertEquals("Главное за день", page.posts[0].title)
        assertEquals("Вторая & строка\nссылка", page.posts[0].body)
        assertEquals("🎬 Видео", page.posts[1].title)
        assertEquals("📷 Фото", page.posts[2].title)
        assertEquals("https://t.me/test_chan/12", page.posts[0].link)
    }

    @Test fun longFirstLineIsCut() {
        val (t1, b1) = TgParser.splitTitle("Короткое первое предложение тут. " + "дальше очень длинный текст ".repeat(10))
        assertEquals("Короткое первое предложение тут.", t1)
        assertTrue(b1.startsWith("дальше"))
        val (t2, b2) = TgParser.splitTitle("слово ".repeat(60).trim())
        assertTrue(t2.endsWith("…")); assertTrue(t2.length <= TgParser.TITLE_MAX + 1); assertTrue(b2.isNotEmpty())
    }
}
