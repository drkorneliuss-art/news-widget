package com.shamil.newswidget

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Локальное хранение: список каналов и настройки (SharedPreferences), кэш постов (JSON-файл). */
class Store(context: Context) {
    private val ctx = context.applicationContext
    private val sp = ctx.getSharedPreferences("news_widget", Context.MODE_PRIVATE)
    private val cacheFile = File(ctx.filesDir, "posts_cache.json")

    companion object {
        val DEFAULTS = listOf(
            Channel("proofzzz", "Zлой Пруф"),
            Channel("ASupersharij", "Анатолий Шарий"),
        )
        val INTERVALS = listOf(15, 30, 60)
        const val MAX_POSTS = 60
        const val THEME_AUTO = 0
        const val THEME_LIGHT = 1
        const val THEME_DARK = 2
    }

    // ---- каналы ----
    fun channels(): List<Channel> {
        val raw = sp.getString("channels", null) ?: return DEFAULTS
        return try {
            val a = JSONArray(raw)
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Channel(o.getString("u"), o.optString("t", o.getString("u")), o.optBoolean("e", true))
            }
        } catch (_: Exception) { DEFAULTS }
    }

    fun saveChannels(list: List<Channel>) {
        val a = JSONArray()
        list.forEach { a.put(JSONObject().put("u", it.username).put("t", it.title).put("e", it.enabled)) }
        sp.edit().putString("channels", a.toString()).apply()
    }

    fun addChannel(c: Channel): Boolean {
        val cur = channels()
        if (cur.any { it.username.equals(c.username, true) }) return false
        saveChannels(cur + c); return true
    }

    fun removeChannel(username: String) = saveChannels(channels().filterNot { it.username.equals(username, true) })

    fun setEnabled(username: String, enabled: Boolean) =
        saveChannels(channels().map { if (it.username.equals(username, true)) it.copy(enabled = enabled) else it })

    fun updateTitle(username: String, title: String) =
        saveChannels(channels().map { if (it.username.equals(username, true) && it.title != title) it.copy(title = title) else it })

    fun resetChannels() = saveChannels(DEFAULTS)

    // ---- настройки ----
    var intervalMin: Int
        get() = sp.getInt("interval", 30).let { if (it in INTERVALS) it else 30 }
        set(v) { sp.edit().putInt("interval", v).apply() }

    var theme: Int
        get() = sp.getInt("theme", THEME_AUTO)
        set(v) { sp.edit().putInt("theme", v).apply() }

    var lastUpdated: Long
        get() = sp.getLong("last_updated", 0L)
        set(v) { sp.edit().putLong("last_updated", v).apply() }

    var lastError: String?
        get() = sp.getString("last_error", null)
        set(v) { sp.edit().putString("last_error", v).apply() }

    // ---- кэш постов ----
    @Synchronized
    fun cachedPosts(): List<Post> = try {
        if (!cacheFile.isFile) emptyList() else {
            val a = JSONArray(cacheFile.readText())
            (0 until a.length()).map {
                val o = a.getJSONObject(it)
                Post(o.getString("c"), o.getString("ct"), o.getLong("id"), o.getString("ti"), o.optString("b"), o.getLong("tm"))
            }
        }
    } catch (_: Exception) { emptyList() }

    @Synchronized
    fun savePosts(posts: List<Post>) {
        val a = JSONArray()
        posts.forEach {
            a.put(JSONObject().put("c", it.channel).put("ct", it.channelTitle).put("id", it.id)
                .put("ti", it.title).put("b", it.body).put("tm", it.timeMillis))
        }
        val tmp = File(cacheFile.path + ".tmp")
        tmp.writeText(a.toString())
        tmp.renameTo(cacheFile)
    }

    /** Посты только из включённых каналов списка (после удаления канала его посты сразу пропадают). */
    fun visiblePosts(): List<Post> {
        val on = channels().filter { it.enabled }.associateBy { it.username.lowercase() }
        return cachedPosts().filter { it.channel.lowercase() in on }
            .map { p -> on[p.channel.lowercase()]?.let { p.copy(channelTitle = it.title) } ?: p }
    }
}

/** Слияние: свежие посты по каналам + старый кэш для каналов, которые сейчас не загрузились. */
object Merge {
    fun merge(fresh: Map<String, List<Post>>, old: List<Post>, enabled: Set<String>, max: Int): List<Post> {
        val freshKeys = fresh.keys.map { it.lowercase() }.toSet()
        val keepOld = old.filter { it.channel.lowercase() in enabled && it.channel.lowercase() !in freshKeys }
        return (fresh.values.flatten() + keepOld)
            .distinctBy { it.key.lowercase() }
            .sortedByDescending { it.timeMillis }
            .take(max)
    }
}
