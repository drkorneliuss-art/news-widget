package com.shamil.newswidget

import android.content.Context
import android.widget.FrameLayout
import android.widget.RemoteViews
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Разметки виджета должны содержать только классы, разрешённые RemoteViews
 * (иначе лаунчер покажет «Не удалось загрузить виджет», как было с <View> в крипто-виджете).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RemoteViewsLayoutTest {
    private val allowed = setOf(
        "FrameLayout", "LinearLayout", "RelativeLayout", "GridLayout",
        "AnalogClock", "Button", "Chronometer", "ImageButton", "ImageView", "ProgressBar", "TextView",
        "ViewFlipper", "ListView", "GridView", "StackView", "AdapterViewFlipper", "ViewStub",
    )

    private fun layoutDir(): File =
        listOf(File("src/main/res/layout"), File("app/src/main/res/layout")).first { it.isDirectory }

    @Test fun widgetLayoutsUseOnlyAllowedClasses() {
        val files = layoutDir().listFiles()!!.filter { it.name.startsWith("widget_") }
        assertTrue(files.size == 4)
        val bad = ArrayList<String>()
        val dbf = DocumentBuilderFactory.newInstance()
        for (f in files) {
            val all = dbf.newDocumentBuilder().parse(f).getElementsByTagName("*")
            for (i in 0 until all.length) if (all.item(i).nodeName !in allowed) bad.add("${f.name}: <${all.item(i).nodeName}>")
        }
        assertTrue("недопустимые элементы: $bad", bad.isEmpty())
    }

    @Test fun widgetLayoutsInflateThroughRemoteViews() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        for (id in listOf(R.layout.widget_news_light, R.layout.widget_news_dark, R.layout.widget_item_light, R.layout.widget_item_dark)) {
            val v = RemoteViews(ctx.packageName, id).apply(ctx, FrameLayout(ctx))
            assertNotNull(v)
        }
    }

    @Test fun providerBuildsAndFactoryRendersCachedPosts() {
        val ctx = ApplicationProvider.getApplicationContext<Context>()
        val store = Store(ctx)
        val html = javaClass.classLoader!!.getResource("fixtures/ASupersharij.html")!!.readText()
        store.savePosts(TgParser.parse(html, "ASupersharij").posts)
        val rv = NewsWidgetProvider.build(ctx, 1)
        assertNotNull(rv.apply(ctx, FrameLayout(ctx)))
        val f = NewsFactory(ctx, dark = true)
        f.onDataSetChanged()
        assertTrue(f.count > 0)
        assertNotNull(f.getViewAt(0).apply(ctx, FrameLayout(ctx)))
        // после удаления канала его посты пропадают с виджета без сети
        store.removeChannel("ASupersharij")
        f.onDataSetChanged()
        assertTrue(f.count == 0)
        store.resetChannels()
        f.onDataSetChanged()
        assertTrue(f.count > 0)
    }
}
