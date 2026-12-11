package com.shamil.newswidget

/**
 * Нормализация того, что пользователь ввёл в поле «Добавить канал»:
 *  name, @name, t.me/name, https://t.me/name, t.me/s/name, t.me/name/123,
 *  telegram.me/name, tg://resolve?domain=name → "name".
 * Приватные инвайты (t.me/+xxx, t.me/joinchat/xxx) и мусор → null.
 */
object ChannelInput {
    private val USERNAME = Regex("^[A-Za-z][A-Za-z0-9_]{3,31}$")
    private val RESERVED = setOf("s", "joinchat", "addstickers", "share", "proxy", "socks", "iv", "login", "c", "addlist", "boost")

    fun normalize(raw: String?): String? {
        var s = raw?.trim() ?: return null
        if (s.isEmpty()) return null
        // tg://resolve?domain=name
        Regex("^tg://resolve\\?(?:.*&)?domain=([^&#]+)", RegexOption.IGNORE_CASE).find(s)?.let {
            return valid(it.groupValues[1])
        }
        s = s.removePrefix("@")
        val m = Regex("^(?:https?://)?(?:www\\.)?(?:t\\.me|telegram\\.me|telegram\\.dog)(/.*)?$", RegexOption.IGNORE_CASE).find(s)
        if (m != null) {
            val path = m.groupValues[1].substringBefore('?').substringBefore('#')
            val parts = path.split('/').filter { it.isNotEmpty() }.toMutableList()
            if (parts.isEmpty()) return null
            if (parts[0].equals("s", true)) parts.removeAt(0)
            if (parts.isEmpty()) return null
            val name = parts[0].removePrefix("@")
            if (name.startsWith("+") || name.lowercase() in RESERVED) return null
            return valid(name)
        }
        if (s.contains('/') || s.contains(' ')) return null
        return valid(s)
    }

    private fun valid(name: String): String? {
        val n = name.trim()
        if (!USERNAME.matches(n)) return null
        if (n.endsWith("_") || n.contains("__")) return null
        if (n.lowercase() in RESERVED) return null
        return n
    }
}
