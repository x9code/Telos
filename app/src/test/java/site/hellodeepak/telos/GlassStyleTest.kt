package site.hellodeepak.telos

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GlassStyleTest {
    @Test fun oldStylesKeepOpacityAndTextWhenSwitchingToGlass() {
        val old = Json.decodeFromString<Style>("""{"theme":"Transparent","opacity":29,"light":true}""")
        val glass = old.selectPaper(GLASS_PAPER)
        assertEquals(old.copy(theme = GLASS_PAPER), glass)
        assertTrue(Style().selectPaper(GLASS_PAPER).light)
        assertEquals(70, glass.glassIntensity)
        val adjusted = glass.copy(glassIntensity = 91)
        assertEquals(adjusted, Json.decodeFromString<Style>(Json.encodeToString(adjusted)))
        assertEquals(29, adjusted.opacity)
        assertEquals(100, adjusted.selectPaper("Ivory").opacity)
    }

    @Test fun softGlassIsSeparateAndPreservesTheLiquidSettings() {
        val liquid = Style(theme = GLASS_PAPER, glassTint = true, glassIntensity = 95, opacity = 29)
        val soft = liquid.selectPaper(SOFT_GLASS)
        assertTrue(soft.adaptive && soft.samplesWallpaper)
        assertEquals(SOFT_GLASS, soft.theme)
        assertEquals(soft, Json.decodeFromString<Style>(Json.encodeToString(soft)))
        assertEquals(liquid, soft.selectPaper(GLASS_PAPER))
        assertTrue(soft.forWallpaper(null) == soft)
    }

    @Test fun clockDefaultsOffAndPersistsItsPrecision() {
        val old = Json.decodeFromString<Style>("""{"brand":true,"date":true}""")
        assertTrue(!old.showTime && !old.showSeconds)
        val clock = old.copy(showTime = true, showSeconds = true)
        assertEquals(clock, Json.decodeFromString<Style>(Json.encodeToString(clock)))
    }

    @Test fun sliderIsBounded() {
        assertEquals(0, widgetAlpha(-1))
        assertEquals(0, widgetAlpha(0))
        assertEquals(127, widgetAlpha(50))
        assertEquals(255, widgetAlpha(100))
        assertEquals(255, widgetAlpha(120))
    }
}
