package com.shamil.newswidget

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object TimeFormat {
    private val HM = DateTimeFormatter.ofPattern("HH:mm")
    private val DMHM = DateTimeFormatter.ofPattern("dd.MM HH:mm")

    /** «только что», «5 мин назад», «сегодня → HH:mm», «вчера HH:mm», иначе «dd.MM HH:mm» — в часовом поясе устройства. */
    fun relative(t: Long, now: Long = System.currentTimeMillis(), zone: ZoneId = ZoneId.systemDefault()): String {
        val diff = now - t
        if (diff < 60_000) return "только что"
        if (diff < 60 * 60_000) return "${diff / 60_000} мин назад"
        val dt = Instant.ofEpochMilli(t).atZone(zone)
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        return when (dt.toLocalDate()) {
            today -> HM.format(dt)
            today.minusDays(1) -> "вчера " + HM.format(dt)
            else -> DMHM.format(dt)
        }
    }

    fun clock(t: Long, zone: ZoneId = ZoneId.systemDefault()): String = HM.format(Instant.ofEpochMilli(t).atZone(zone))
}
