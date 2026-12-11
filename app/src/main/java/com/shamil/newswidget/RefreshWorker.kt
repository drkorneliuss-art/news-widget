package com.shamil.newswidget

import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit

/** Фоновая загрузка всех включённых каналов → кэш → обновление виджетов. */
class RefreshWorker(ctx: Context, params: WorkerParameters) : Worker(ctx, params) {
    override fun doWork(): Result {
        val r = Refresher.refresh(applicationContext)
        return if (r.okChannels == 0 && r.failed.isNotEmpty() && runAttemptCount < 2) Result.retry() else Result.success()
    }

    companion object {
        private const val PERIODIC = "news_periodic"
        private const val ONCE = "news_now"

        private fun constraints() = Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build()

        fun schedule(ctx: Context, replace: Boolean = false) {
            val min = Store(ctx).intervalMin.toLong()
            val req = PeriodicWorkRequestBuilder<RefreshWorker>(min, TimeUnit.MINUTES)
                .setConstraints(constraints())
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(
                PERIODIC,
                if (replace) ExistingPeriodicWorkPolicy.UPDATE else ExistingPeriodicWorkPolicy.KEEP,
                req,
            )
        }

        fun refreshNow(ctx: Context) {
            val req = OneTimeWorkRequestBuilder<RefreshWorker>().build()
            WorkManager.getInstance(ctx).enqueueUniqueWork(ONCE, ExistingWorkPolicy.REPLACE, req)
        }

        fun cancelAll(ctx: Context) = WorkManager.getInstance(ctx).cancelUniqueWork(PERIODIC)
    }
}

object Refresher {
    data class Report(val okChannels: Int, val failed: List<String>, val total: Int)

    @Synchronized
    fun refresh(ctx: Context): Report {
        val store = Store(ctx)
        val enabled = store.channels().filter { it.enabled }
        val fresh = LinkedHashMap<String, List<Post>>()
        val failed = ArrayList<String>()
        for (c in enabled) {
            try {
                val page = TgFetcher.fetch(c.username)
                if (c.title.isBlank() || c.title.equals(c.username, true)) store.updateTitle(c.username, page.title)
                val title = c.title.takeUnless { it.isBlank() || it.equals(c.username, true) } ?: page.title
                fresh[c.username] = page.posts.map { it.copy(channel = c.username, channelTitle = title) }
            } catch (e: Exception) {
                failed.add("@${c.username}: ${e.message ?: e.javaClass.simpleName}")
            }
        }
        val merged = Merge.merge(fresh, store.cachedPosts(), enabled.map { it.username.lowercase() }.toSet(), Store.MAX_POSTS)
        store.savePosts(merged)
        if (fresh.isNotEmpty()) store.lastUpdated = System.currentTimeMillis()
        store.lastError = if (failed.isEmpty()) null else failed.joinToString("; ")
        NewsWidgetProvider.updateAll(ctx)
        return Report(fresh.size, failed, merged.size)
    }
}
