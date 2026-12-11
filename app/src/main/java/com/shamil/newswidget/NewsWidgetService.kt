package com.shamil.newswidget

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import android.widget.RemoteViewsService

class NewsWidgetService : RemoteViewsService() {
    override fun onGetViewFactory(intent: Intent): RemoteViewsFactory =
        NewsFactory(applicationContext, intent.data?.lastPathSegment == "d")
}

class NewsFactory(private val ctx: Context, private val dark: Boolean) : RemoteViewsService.RemoteViewsFactory {
    private var items: List<Post> = emptyList()
    private var order: Map<String, Int> = emptyMap()

    override fun onCreate() {}
    override fun onDataSetChanged() {
        val store = Store(ctx)
        order = store.channels().mapIndexed { i, c -> c.username.lowercase() to i }.toMap()
        items = store.visiblePosts()
    }
    override fun onDestroy() { items = emptyList() }
    override fun getCount() = items.size
    override fun getLoadingView(): RemoteViews? = null
    override fun getViewTypeCount() = 1
    override fun getItemId(position: Int) = items.getOrNull(position)?.key?.hashCode()?.toLong() ?: position.toLong()
    override fun hasStableIds() = true

    override fun getViewAt(position: Int): RemoteViews {
        val p = items.getOrNull(position)
        val rv = RemoteViews(ctx.packageName, if (dark) R.layout.widget_item_dark else R.layout.widget_item_light)
        if (p == null) return rv
        rv.setTextViewText(R.id.item_channel, p.channelTitle)
        rv.setTextViewText(R.id.item_time, TimeFormat.relative(p.timeMillis))
        rv.setTextViewText(R.id.item_title, p.title)
        if (p.body.isBlank()) rv.setViewVisibility(R.id.item_body, View.GONE) else {
            rv.setViewVisibility(R.id.item_body, View.VISIBLE)
            rv.setTextViewText(R.id.item_body, p.body.replace('\n', ' '))
        }
        rv.setTextColor(R.id.item_channel, ChannelColors.byIndex(order[p.channel.lowercase()] ?: 0, dark))
        // fill-in: ACTION_VIEW на https://t.me/<канал>/<id> — откроется Telegram, если установлен, иначе браузер.
        rv.setOnClickFillInIntent(R.id.item_root, Intent().setData(Uri.parse(p.link)))
        return rv
    }
}

object ChannelColors {
    private val light = intArrayOf(0xFF1E6FD9.toInt(), 0xFFD9480F.toInt(), 0xFF2B8A3E.toInt(), 0xFF862E9C.toInt(), 0xFFC2255C.toInt(), 0xFF0B7285.toInt())
    private val dark = intArrayOf(0xFF74B4FF.toInt(), 0xFFFFA94D.toInt(), 0xFF8CE99A.toInt(), 0xFFDA77F2.toInt(), 0xFFFF8FB1.toInt(), 0xFF66D9E8.toInt())
    fun byIndex(index: Int, isDark: Boolean): Int {
        val i = Math.floorMod(index, light.size)
        return if (isDark) dark[i] else light[i]
    }
}
