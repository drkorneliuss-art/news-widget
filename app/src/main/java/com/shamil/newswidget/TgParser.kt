package com.shamil.newswidget

import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import org.jsoup.nodes.TextNode
import java.time.OffsetDateTime

/**
 * Разбор публичного веб-превью канала https://t.me/s/<username>.
 * Каждый пост — div.tgme_widget_message[data-post="channel/123"].
 */
object TgParser {
    const val TITLE_MAX = 110

    fun parse(html: String, requested: String): ChannelPage {
        val doc = Jsoup.parse(html, "https://t.me/s/$requested")
        val channelTitle = doc.selectFirst(".tgme_channel_info_header_title")?.text()?.trim()?.ifEmpty { null }
            ?: doc.selectFirst("meta[property=og:title]")?.attr("content")?.trim()?.ifEmpty { null }
            ?: requested
        val posts = ArrayList<Post>()
        for (msg in doc.select("div.tgme_widget_message[data-post]")) {
            val dataPost = msg.attr("data-post")
            val slash = dataPost.lastIndexOf('/')
            if (slash <= 0) continue
            val user = dataPost.substring(0, slash)
            val id = dataPost.substring(slash + 1).toLongOrNull() ?: continue
            if (msg.hasClass("service_message")) continue
            val time = msg.selectFirst(".tgme_widget_message_date time[datetime]") ?: msg.selectFirst("time[datetime]")
            val millis = time?.attr("datetime")?.let { parseTime(it) } ?: continue
            // Текст поста; у ответа/пересылки цитата лежит в .tgme_widget_message_reply — её пропускаем.
            val textEl = msg.select(".tgme_widget_message_text").firstOrNull { it.parents().none { p -> p.hasClass("tgme_widget_message_reply") } }
            val text = textEl?.let { htmlToText(it) }.orEmpty()
            val (title, body) = if (text.isNotBlank()) splitTitle(text) else mediaPlaceholder(msg) to ""
            posts.add(Post(user, channelTitle, id, title, body, millis))
        }
        return ChannelPage(requested, channelTitle, posts.distinctBy { it.key }.sortedByDescending { it.timeMillis })
    }

    /** true, если страница — действительно лента публичного канала (а не редирект на t.me/<name>). */
    fun isChannelFeed(html: String): Boolean =
        html.contains("tgme_channel_info") && html.contains("tgme_widget_message")

    fun parseTime(s: String): Long? = try {
        OffsetDateTime.parse(s).toInstant().toEpochMilli()
    } catch (_: Exception) { null }

    fun htmlToText(el: Element): String {
        val c = el.clone()
        c.select("br").forEach { it.replaceWith(TextNode("\n")) }
        c.select("tg-emoji, i.emoji").forEach { e -> e.replaceWith(TextNode(e.text())) }
        return c.wholeText()
            .replace('\u00A0', ' ')
            .replace(Regex("[ \t]{2,}"), " ")
            .lines().joinToString("\n") { it.trim() }
            .replace(Regex("\n{3,}"), "\n\n")
            .trim()
    }

    /** Заголовок = первая строка (или первое предложение, если строка длинная), обрезанная; остальное — тело. */
    fun splitTitle(text: String): Pair<String, String> {
        val t = text.trim()
        val nl = t.indexOf('\n')
        var first = if (nl >= 0) t.substring(0, nl).trim() else t
        var rest = if (nl >= 0) t.substring(nl + 1).trim() else ""
        if (first.length > TITLE_MAX) {
            val m = Regex("[.!?…](\\s|$)").find(first)
            if (m != null && m.range.first in 15 until TITLE_MAX) {
                val cut = m.range.first + 1
                rest = (first.substring(cut).trim() + if (rest.isNotEmpty()) "\n" + rest else "").trim()
                first = first.substring(0, cut).trim()
            } else {
                var cut = first.lastIndexOf(' ', TITLE_MAX - 1)
                if (cut < TITLE_MAX / 2) cut = TITLE_MAX - 1
                rest = (first.substring(cut).trim() + if (rest.isNotEmpty()) "\n" + rest else "").trim()
                first = first.substring(0, cut).trimEnd(',', ';', ':', ' ', '-', '—') + "…"
            }
        }
        return first to rest
    }

    fun mediaPlaceholder(msg: Element): String = when {
        msg.selectFirst(".tgme_widget_message_video_player, .tgme_widget_message_video, .tgme_widget_message_roundvideo_player") != null -> "🎬 Видео"
        msg.selectFirst(".tgme_widget_message_photo_wrap, .tgme_widget_message_photo") != null -> "📷 Фото"
        msg.selectFirst(".tgme_widget_message_voice_player, .tgme_widget_message_voice") != null -> "🎤 Голосовое сообщение"
        msg.selectFirst(".tgme_widget_message_poll") != null -> "📊 Опрос: " + (msg.selectFirst(".tgme_widget_message_poll_question")?.text() ?: "")
        msg.selectFirst(".tgme_widget_message_document_wrap, .tgme_widget_message_document") != null -> "📎 Файл"
        msg.selectFirst(".tgme_widget_message_sticker_wrap, .tgme_widget_message_sticker") != null -> "Стикер"
        msg.selectFirst(".tgme_widget_message_location_wrap") != null -> "📍 Геопозиция"
        msg.selectFirst(".message_media_not_supported") != null -> "🎬 Медиа"
        else -> "Пост без текста"
    }.trim()
}
