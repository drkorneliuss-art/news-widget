package com.shamil.newswidget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.net.Uri
import android.view.View
import android.widget.RemoteViews

class NewsWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, mgr: AppWidgetManager, ids: IntArray) {
        ids.forEach { mgr.updateAppWidget(it, build(context, it)) }
        mgr.notifyAppWidgetViewDataChanged(ids, R.id.list)
        RefreshWorker.schedule(context)
        if (Store(context).lastUpdated == 0L) RefreshWorker.refreshNow(context)
    }

    override fun onEnabled(context: Context) {
        RefreshWorker.schedule(context)
        RefreshWorker.refreshNow(context)
    }

    override fun onDisabled(context: Context) { RefreshWorker.cancelAll(context) }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action == ACTION_REFRESH) {
            showLoading(context)
            RefreshWorker.refreshNow(context)
        }
    }

    companion object {
        const val ACTION_REFRESH = "com.shamil.newswidget.REFRESH"

        fun isDark(ctx: Context): Boolean = when (Store(ctx).theme) {
            Store.THEME_LIGHT -> false
            Store.THEME_DARK -> true
            else -> (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        }

        fun build(ctx: Context, widgetId: Int, loading: Boolean = false): RemoteViews {
            val dark = isDark(ctx)
            val store = Store(ctx)
            val rv = RemoteViews(ctx.packageName, if (dark) R.layout.widget_news_dark else R.layout.widget_news_light)

            // Список через RemoteViewsService; уникальный data, чтобы у каждого виджета был свой адаптер.
            val svc = Intent(ctx, NewsWidgetService::class.java).apply {
                putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                data = Uri.parse("newswidget://list/$widgetId/${if (dark) "d" else "l"}")
            }
            rv.setRemoteAdapter(R.id.list, svc)
            rv.setEmptyView(R.id.list, R.id.empty)

            // Шаблон для тапа по новости; fill-in intent из фабрики подставляет ссылку t.me/<канал>/<id>.
            // Для шаблонов списков на Android 12+ PendingIntent обязан быть MUTABLE.
            val tmpl = Intent(Intent.ACTION_VIEW)
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
            rv.setPendingIntentTemplate(R.id.list, PendingIntent.getActivity(ctx, 100 + widgetId, tmpl, flags))

            val refresh = Intent(ctx, NewsWidgetProvider::class.java).setAction(ACTION_REFRESH)
            rv.setOnClickPendingIntent(R.id.btn_refresh,
                PendingIntent.getBroadcast(ctx, 1, refresh, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            val open = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            rv.setOnClickPendingIntent(R.id.header_title,
                PendingIntent.getActivity(ctx, 2, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
            rv.setOnClickPendingIntent(R.id.empty,
                PendingIntent.getBroadcast(ctx, 3, refresh, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))

            val last = store.lastUpdated
            val status = when {
                loading -> "обновляю…"
                last == 0L -> "ещё не обновлялся"
                store.lastError != null -> "⚠ " + TimeFormat.clock(last)
                else -> "обновлено " + TimeFormat.clock(last)
            }
            rv.setTextViewText(R.id.header_status, status)
            rv.setViewVisibility(R.id.progress, if (loading) View.VISIBLE else View.GONE)
            rv.setViewVisibility(R.id.btn_refresh, if (loading) View.GONE else View.VISIBLE)
            val enabled = store.channels().count { it.enabled }
            rv.setTextViewText(R.id.empty, when {
                enabled == 0 -> "Нет включённых каналов.\nОткройте «Новости ТГ» и добавьте канал."
                last == 0L -> "Загружаю новости…"
                else -> "Нет постов. Нажмите, чтобы обновить."
            })
            return rv
        }

        fun ids(ctx: Context): IntArray =
            AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, NewsWidgetProvider::class.java))

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = ids(ctx)
            ids.forEach { mgr.updateAppWidget(it, build(ctx, it)) }
            mgr.notifyAppWidgetViewDataChanged(ids, R.id.list)
        }

        private fun showLoading(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            ids(ctx).forEach { mgr.partiallyUpdateAppWidget(it, build(ctx, it, loading = true)) }
        }
    }
}
