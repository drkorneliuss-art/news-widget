package com.shamil.newswidget

import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Загрузка t.me/s/<канал> прямо с телефона: без сервера, аккаунта и ключей API. */
object TgFetcher {
    private const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0 Safari/537.36"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .callTimeout(25, TimeUnit.SECONDS)
            .followRedirects(false) // несуществующий/закрытый канал отвечает 302 на t.me/<name>
            .retryOnConnectionFailure(true)
            .build()
    }

    class NotAChannel(name: String) : IOException("@$name: нет публичной ленты t.me/s/$name")

    @Throws(IOException::class)
    fun fetchHtml(username: String): String {
        val req = Request.Builder()
            .url("https://t.me/s/$username")
            .header("User-Agent", UA)
            .header("Accept-Language", "ru-RU,ru;q=0.9,en;q=0.8")
            .build()
        client.newCall(req).execute().use { r ->
            if (r.code in 300..399) throw NotAChannel(username)
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            return r.body?.string() ?: throw IOException("пустой ответ")
        }
    }

    @Throws(IOException::class)
    fun fetch(username: String): ChannelPage {
        val html = fetchHtml(username)
        if (!TgParser.isChannelFeed(html)) throw NotAChannel(username)
        return TgParser.parse(html, username)
    }
}
