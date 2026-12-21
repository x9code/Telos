package site.hellodeepak.telos

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Color
import android.os.Bundle
import android.text.format.DateFormat
import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextClock
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetGlassTest {
    private val context get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun launcherDimensionsDetermineThePreview() {
        val options = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 331)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 140)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 436)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 73)
        }
        assertEquals(WidgetSize(331, 140), options.currentWidgetSize(false))
        assertEquals("Strip", options.currentWidgetSize(true).format)
        if (android.os.Build.VERSION.SDK_INT >= 31) {
            val sizes = arrayListOf(SizeF(436f, 73f), SizeF(330f, 141f))
            options.putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, sizes)
            assertEquals(WidgetSize(330, 141), options.currentWidgetSize(false))
            assertEquals(WidgetSize(436, 73), options.currentWidgetSize(true))
        }
        assertEquals("Medium", Bundle().currentWidgetSize(false).format)
    }

    @Test fun longSourcesGetTheirOwnLine() = runBlocking {
        val thought = context.repo.daily()
        val tile = context.repo.tile(Style(), thought)
        val style = Style(theme = GLASS_PAPER, source = true)
        val work = "Utilitarianism II and On Liberty II–III"
        val frame = WidgetFrame(-1, style, tile, "Ivory", work, thought.id)
        val view = context.render(frame, 330, 330).apply(context, FrameLayout(context))
        assertEquals(work, view.findViewById<TextView>(R.id.widget_source).text.toString())
        val name = view.findViewById<TextView>(R.id.author).text.toString()
        val credit = view.findViewById<TextView>(R.id.widget_credit).text.toString()
        assertEquals(tile.by, name + credit)
    }

    private fun assertClockFormats(time: TextClock, seconds: TextClock, period: TextClock) {
        for (instant in listOf(0L, 59000L, 60000L)) {
            fun format(pattern: CharSequence?) = DateFormat.format(requireNotNull(pattern), instant).toString()
            val h12 = format(time.format12Hour) + ":" + format(seconds.format12Hour) + format(period.format12Hour)
            val h24 = format(time.format24Hour) + ":" + format(seconds.format24Hour) + format(period.format24Hour)
            assertEquals(format("h:mm:ss a"), h12.replace('\u00a0', ' '))
            assertEquals(format("HH:mm:ss"), h24.trimEnd('\u200b'))
        }
    }

    @Test fun clockWithAndWithoutSeconds() = runBlocking {
        val thought = context.repo.daily()
        val tile = context.repo.tile(Style(), thought)
        val style = Style(theme = SOFT_GLASS, showTime = true, showSeconds = true)
        for ((width, height) in listOf(320 to 64, 150 to 150, 330 to 140, 360 to 285)) {
            fun views(s: Style) = context.render(WidgetFrame(-1, s, tile, "Ivory", "", thought.id), width, height)
            val root = views(style).apply(context, FrameLayout(context))
            val strip = height == 64
            val clock = root.findViewById<View>(if (strip) R.id.strip_clock else R.id.widget_clock)
            val time = clock.findViewById<TextClock>(if (strip) R.id.strip_time else R.id.widget_time)
            val seconds = clock.findViewById<TextClock>(if (strip) R.id.strip_seconds else R.id.widget_seconds)
            val colon = clock.findViewById<TextView>(if (strip) R.id.strip_colon else R.id.widget_colon)
            val period = clock.findViewById<TextClock>(if (strip) R.id.strip_period else R.id.widget_period)
            assertEquals(View.VISIBLE, clock.visibility)
            assertEquals(View.VISIBLE, seconds.visibility)
            assertEquals(":", colon.text.toString())
            assertClockFormats(time, seconds, period)
            assertEquals(time.currentTextColor, colon.currentTextColor)
            assertEquals(time.currentTextColor, period.currentTextColor)
            assertEquals(Color.parseColor("#A9462A"), seconds.currentTextColor)
            val dark = views(style.copy(light = true)).apply(context, FrameLayout(context))
            assertEquals(Color.parseColor("#F59B7A"), dark.findViewById<TextClock>(seconds.id).currentTextColor)
            views(style.copy(showSeconds = false)).reapply(context, root)
            assertEquals(View.GONE, seconds.visibility)
            assertEquals(View.GONE, colon.visibility)
            assertEquals(View.VISIBLE, time.visibility)
            views(style).reapply(context, root)
            assertEquals(View.VISIBLE, seconds.visibility)
            assertEquals(View.VISIBLE, colon.visibility)
            views(style.copy(showTime = false)).reapply(context, root)
            assertEquals(View.GONE, clock.visibility)
            assertEquals(thought.text, root.findViewById<TextView>(R.id.quote).text.toString())
        }
    }

    @Test fun lensShaderAndReducedTransparency() {
        val style = Style().selectPaper(GLASS_PAPER)
        val opaque = style.accessiblePaper(true)
        assertEquals(100, opaque.opacity)
        assertEquals(0, opaque.glassIntensity)
        assertEquals(style, style.accessiblePaper(false))
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            val preview = PreviewLens(WidgetWallpaper(Color.BLUE, Color.WHITE, false))
            preview.resize(620f, 280f, 2f, 34f)
            preview.material(1f, .6f, androidx.compose.ui.geometry.Offset(60f, 80f))
        }
    }

    @Test fun edgeFitsAndLeavesWallpaperVisible() {
        for ((w, h) in listOf(106 to 48, 150 to 150, 350 to 132, 360 to 285, 960 to 600)) {
            val lens = context.glassMaterial(w, h, Style(), null, MAX_WIDGET_SIZES)
            val bitmap = lens.reflections
            val metrics = context.resources.displayMetrics
            assertTrue((bitmap.byteCount + lens.mask.byteCount) * MAX_WIDGET_SIZES <= metrics.widthPixels * metrics.heightPixels * 6)
            fun alpha(x: Int, y: Int) = Color.alpha(bitmap.getPixel(x, y))
            assertEquals(0, alpha(0, 0))
            val center = alpha(bitmap.width / 2, bitmap.height / 2)
            assertTrue(center < 60)
            val edge = (0 until bitmap.height / 4).maxOf { alpha(bitmap.width / 2, it) }
            assertTrue("Glass $w x $h has edge alpha $edge and center alpha $center", edge > center)
            assertEquals(0, Color.alpha(lens.mask.getPixel(0, 0)))
            assertEquals(255, Color.alpha(lens.mask.getPixel(bitmap.width / 2, bitmap.height / 2)))
        }
    }

    @Test fun singleEdgeAndDiffuseCenter() {
        val wallpaper = WidgetWallpaper(Color.rgb(218, 149, 96), Color.rgb(246, 187, 104), true)
        val clear = Style(theme = GLASS_PAPER)
        val styles = listOf(clear, clear.copy(glassTint = true), clear.selectPaper(SOFT_GLASS))
        for (style in styles) {
            val bitmap = context.glassMaterial(320, 150, style, wallpaper, 1).reflections
            val x = bitmap.width / 5
            fun opacity(y: Int) = Color.alpha(bitmap.getPixel(x, y))
            val scale = bitmap.width / 320f
            val edge = (0..(3 * scale).toInt()).maxOf { opacity(it) }
            val inside = ((4 * scale).toInt()..(14 * scale).toInt()).map { opacity(it) }
            assertTrue(edge > inside.max())
            // No second band of light between the rim and the text.
            assertTrue(inside.zipWithNext().all { (a, b) -> b <= a + 2 })
            assertEquals(style.theme == SOFT_GLASS, opacity(bitmap.height / 2) > 120)
        }
    }

    @Test fun wallpaperContrastCoversTextAndTint() = runBlocking {
        val repo = context.repo
        val thought = repo.daily()
        val glass = Style().selectPaper(GLASS_PAPER)
        val tile = repo.tile(glass, thought)
        val day = WidgetWallpaper(Color.rgb(245, 205, 155), Color.WHITE, false)
        val night = WidgetWallpaper(Color.BLACK, Color.DKGRAY, false)
        val manual = glass.copy(autoContrast = false, light = true)
        assertEquals(manual, manual.forWallpaper(day))
        assertTrue(glass.forWallpaper(night.copy(secondary = Color.WHITE)).light)
        assertTrue(!glass.forWallpaper(day.copy(secondary = Color.BLACK)).light)
        assertEquals(glass, glass.forWallpaper(null))
        assertEquals(Style(), Style().forWallpaper(night))
        assertTrue(!glass.forWallpaper(night.copy(supportsDarkText = true)).light)
        for (paper in listOf(glass, glass.copy(theme = "Transparent"), manual)) {
            for (wall in listOf(day, night)) {
                val style = paper.forWallpaper(wall)
                val views = context.render(WidgetFrame(-1, style, tile, "Ivory", "", thought.id), 330, 260)
                val root = views.apply(context, FrameLayout(context))
                val white = wall == night || paper == manual
                val quote = root.findViewById<TextView>(R.id.quote).currentTextColor
                assertEquals(white, Color.luminance(quote) > 0.5f)
                val clay = Color.parseColor(if (white) "#F59B7A" else "#A9462A")
                for (label in listOf(R.id.date, R.id.save, R.id.write)) {
                    assertEquals(clay, root.findViewById<TextView>(label).currentTextColor)
                }
                if (style.adaptive) {
                    assertEquals(clay, root.findViewById<TextView>(R.id.author).currentTextColor)
                    assertEquals(quote, root.findViewById<TextView>(R.id.widget_credit).currentTextColor)
                }
                if (paper != manual) {
                    val tint = root.findViewById<ImageView>(R.id.paper).imageTintList!!.defaultColor
                    assertEquals(!white, Color.luminance(tint) > 0.5f)
                }
            }
        }
    }

    @Test fun launcherUpdatesGlassWithoutChangingTheQuoteOrOpacity() = runBlocking {
        val repo = context.repo
        val thought = repo.daily()
        val glass = Style().selectPaper(GLASS_PAPER).copy(opacity = 29)
        val tile = repo.tile(glass, thought)
        fun views(style: Style) = context.render(WidgetFrame(-1, style, tile, "Ivory", "", thought.id), 330, 154)
        val root = views(Style()).apply(context, FrameLayout(context))
        val layer = root.findViewById<ImageView>(R.id.glass)
        assertEquals(View.GONE, layer.visibility)
        for (strength in listOf(0, 42, 100)) {
            views(glass.copy(glassIntensity = strength)).reapply(context, root)
            assertEquals(View.VISIBLE, layer.visibility)
            assertEquals(widgetAlpha(strength), layer.imageAlpha)
            assertEquals(widgetAlpha(29), root.findViewById<ImageView>(R.id.paper).imageAlpha)
            assertEquals(thought.text, root.findViewById<TextView>(R.id.quote).text.toString())
        }
        views(Style(theme = "Charcoal")).reapply(context, root)
        assertEquals(View.GONE, layer.visibility)
    }
}
