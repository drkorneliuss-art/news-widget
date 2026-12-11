package com.shamil.newswidget

import android.annotation.SuppressLint
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.view.LayoutInflater
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.*
import java.util.concurrent.Executors

class MainActivity : Activity() {
    private lateinit var store: Store
    private val bg = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    private lateinit var channelsBox: LinearLayout
    private lateinit var previewBox: LinearLayout
    private lateinit var previewStatus: TextView
    private lateinit var addInput: EditText
    private lateinit var addStatus: TextView
    private lateinit var addBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        store = Store(this)
        channelsBox = findViewById(R.id.channels_box)
        previewBox = findViewById(R.id.preview_box)
        previewStatus = findViewById(R.id.preview_status)
        addInput = findViewById(R.id.add_input)
        addStatus = findViewById(R.id.add_status)
        addBtn = findViewById(R.id.add_btn)

        addBtn.setOnClickListener { onAdd() }
        addInput.setOnEditorActionListener { _, id, _ -> if (id == EditorInfo.IME_ACTION_DONE) { onAdd(); true } else false }
        findViewById<Button>(R.id.reset_btn).setOnClickListener { onReset() }
        findViewById<Button>(R.id.refresh_btn).setOnClickListener { refreshNow() }

        val ig = findViewById<RadioGroup>(R.id.interval_group)
        ig.check(when (store.intervalMin) { 15 -> R.id.int15; 60 -> R.id.int60; else -> R.id.int30 })
        ig.setOnCheckedChangeListener { _, id ->
            store.intervalMin = when (id) { R.id.int15 -> 15; R.id.int60 -> 60; else -> 30 }
            RefreshWorker.schedule(this, replace = true)
            toast("Обновление каждые ${store.intervalMin} мин")
        }
        val tg = findViewById<RadioGroup>(R.id.theme_group)
        tg.check(when (store.theme) { Store.THEME_LIGHT -> R.id.th_light; Store.THEME_DARK -> R.id.th_dark; else -> R.id.th_auto })
        tg.setOnCheckedChangeListener { _, id ->
            store.theme = when (id) { R.id.th_light -> Store.THEME_LIGHT; R.id.th_dark -> Store.THEME_DARK; else -> Store.THEME_AUTO }
            NewsWidgetProvider.updateAll(this)
        }
        findViewById<Button>(R.id.battery_btn).setOnClickListener { requestBattery() }
        findViewById<Button>(R.id.appinfo_btn).setOnClickListener {
            startSafe(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }

        RefreshWorker.schedule(this)
        renderChannels()
        renderPreview()
        if (store.lastUpdated == 0L) refreshNow()
    }

    override fun onResume() {
        super.onResume()
        renderBattery()
        renderPreview()
    }

    override fun onDestroy() { bg.shutdown(); super.onDestroy() }

    // ---------- каналы ----------
    private fun renderChannels() {
        channelsBox.removeAllViews()
        val list = store.channels()
        if (list.isEmpty()) {
            channelsBox.addView(TextView(this).apply {
                text = "Список пуст. Добавьте канал ниже или нажмите «Сбросить к стандартным»."
                setTextColor(getColor(R.color.sub)); textSize = 13f
            })
        }
        val dark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        list.forEachIndexed { i, c ->
            val row = LayoutInflater.from(this).inflate(R.layout.row_channel, channelsBox, false)
            row.findViewById<TextView>(R.id.dot).setTextColor(ChannelColors.byIndex(i, dark))
            row.findViewById<TextView>(R.id.title).text = c.title
            row.findViewById<TextView>(R.id.username).text = "@${c.username}"
            val sw = row.findViewById<Switch>(R.id.toggle)
            sw.isChecked = c.enabled
            sw.setOnCheckedChangeListener { _, on ->
                store.setEnabled(c.username, on)
                onListChanged()
            }
            row.findViewById<View>(R.id.delete).setOnClickListener { confirmDelete(c) }
            row.setOnLongClickListener { confirmDelete(c); true }
            channelsBox.addView(row)
        }
    }

    private fun confirmDelete(c: Channel) {
        AlertDialog.Builder(this)
            .setTitle("Удалить канал?")
            .setMessage("«${c.title}» (@${c.username}) пропадёт из списка и с виджета.")
            .setPositiveButton("Удалить") { _, _ ->
                store.removeChannel(c.username)
                renderChannels(); onListChanged()
                toast("Канал @${c.username} удалён")
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    private fun onReset() {
        AlertDialog.Builder(this)
            .setTitle("Сбросить к стандартным?")
            .setMessage("В списке останутся только «Zлой Пруф» (@proofzzz) и «Анатолий Шарий» (@ASupersharij).")
            .setPositiveButton("Сбросить") { _, _ ->
                store.resetChannels(); renderChannels(); onListChanged()
            }
            .setNegativeButton("Отмена", null)
            .show()
    }

    @SuppressLint("SetTextI18n")
    private fun onAdd() {
        val raw = addInput.text.toString()
        val name = ChannelInput.normalize(raw)
        if (name == null) {
            showAddStatus("Не похоже на публичный канал. Введите @username или ссылку вида t.me/username.", error = true)
            return
        }
        if (store.channels().any { it.username.equals(name, true) }) {
            showAddStatus("@$name уже есть в списке.", error = true); return
        }
        addBtn.isEnabled = false
        showAddStatus("Проверяю t.me/s/$name…", error = false)
        bg.execute {
            val result = runCatching { TgFetcher.fetch(name) }
            main.post {
                if (isFinishing || isDestroyed) return@post
                addBtn.isEnabled = true
                result.onSuccess { page ->
                    if (page.posts.isEmpty()) {
                        showAddStatus("У @$name нет публичных постов в веб-превью — добавить нельзя.", error = true)
                        return@onSuccess
                    }
                    val canonical = page.posts.first().channel.ifBlank { name }
                    val last = page.posts.first()
                    showAddStatus("Найден канал «${page.title}»: ${page.posts.size} постов.", error = false)
                    AlertDialog.Builder(this)
                        .setTitle("Добавить «${page.title}»?")
                        .setMessage("@$canonical\n\nПоследний пост (${TimeFormat.relative(last.timeMillis)}):\n${last.title}")
                        .setPositiveButton("Добавить") { _, _ ->
                            if (store.addChannel(Channel(canonical, page.title))) {
                                // сразу кладём посты в кэш, чтобы виджет показал их без ожидания
                                val merged = Merge.merge(mapOf(canonical to page.posts.map { it.copy(channel = canonical) }),
                                    store.cachedPosts(), store.channels().filter { it.enabled }.map { it.username.lowercase() }.toSet(), Store.MAX_POSTS)
                                store.savePosts(merged)
                                addInput.setText("")
                                showAddStatus("Канал «${page.title}» добавлен.", error = false)
                                renderChannels(); onListChanged()
                            }
                        }
                        .setNegativeButton("Отмена", null)
                        .show()
                }.onFailure { e ->
                    val msg = if (e is TgFetcher.NotAChannel)
                        "@$name не найден или у него нет публичной ленты t.me/s/$name (приватный канал, бот или пользователь)."
                    else "Не удалось проверить @$name: ${e.message ?: "нет сети"}. Если t.me заблокирован — включите VPN."
                    showAddStatus(msg, error = true)
                }
            }
        }
    }

    private fun showAddStatus(text: String, error: Boolean) {
        addStatus.visibility = View.VISIBLE
        addStatus.text = text
        addStatus.setTextColor(getColor(if (error) R.color.danger else R.color.sub))
    }

    /** Список изменился → виджет перерисовывается сразу и запускается загрузка. */
    private fun onListChanged() {
        NewsWidgetProvider.updateAll(this)
        renderPreview()
        refreshNow()
    }

    // ---------- превью ----------
    private fun refreshNow() {
        previewStatus.text = "Обновляю…"
        bg.execute {
            val r = runCatching { Refresher.refresh(applicationContext) }
            main.post {
                if (isFinishing || isDestroyed) return@post
                renderChannels()
                renderPreview()
                r.onFailure { previewStatus.text = "Ошибка: ${it.message}" }
            }
        }
    }

    private fun renderPreview() {
        previewBox.removeAllViews()
        val posts = store.visiblePosts().take(15)
        val last = store.lastUpdated
        val err = store.lastError
        previewStatus.text = buildString {
            append(if (last == 0L) "Ещё не обновлялось" else "Обновлено: ${TimeFormat.relative(last)}")
            if (err != null) append("\n⚠ $err")
        }
        val dark = (resources.configuration.uiMode and android.content.res.Configuration.UI_MODE_NIGHT_MASK) ==
            android.content.res.Configuration.UI_MODE_NIGHT_YES
        val order = store.channels().mapIndexed { i, c -> c.username.lowercase() to i }.toMap()
        for (p in posts) {
            val row = LayoutInflater.from(this).inflate(R.layout.row_post, previewBox, false)
            row.findViewById<TextView>(R.id.meta).apply {
                text = "${p.channelTitle} · ${TimeFormat.relative(p.timeMillis)}"
                setTextColor(ChannelColors.byIndex(order[p.channel.lowercase()] ?: 0, dark))
            }
            row.findViewById<TextView>(R.id.title).text = p.title
            row.findViewById<TextView>(R.id.body).apply {
                text = p.body; visibility = if (p.body.isBlank()) View.GONE else View.VISIBLE
            }
            row.setOnClickListener { startSafe(Intent(Intent.ACTION_VIEW, Uri.parse(p.link))) }
            previewBox.addView(row)
        }
    }

    // ---------- батарея ----------
    private fun renderBattery() {
        val pm = getSystemService(PowerManager::class.java)
        val ok = pm?.isIgnoringBatteryOptimizations(packageName) == true
        findViewById<TextView>(R.id.battery_text).text = if (ok)
            "✅ Оптимизация батареи для приложения отключена — фоновое обновление не будет прерываться."
        else
            "OnePlus агрессивно останавливает фоновые задачи, и виджет может перестать обновляться. " +
                "Отключите оптимизацию батареи, а в настройках приложения → «Батарея» разрешите работу в фоне и автозапуск."
        findViewById<Button>(R.id.battery_btn).visibility = if (ok) View.GONE else View.VISIBLE
    }

    @SuppressLint("BatteryLife")
    private fun requestBattery() {
        val direct = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:$packageName"))
        if (!startSafe(direct)) startSafe(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }

    private fun startSafe(i: Intent): Boolean = try { startActivity(i); true } catch (_: Exception) {
        toast("Не удалось открыть экран"); false
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()
}
