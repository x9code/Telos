package site.hellodeepak.telos

import org.junit.Assert.*
import org.junit.Test

class ReadingUiTest {
    @Test fun barRequiresDeliberateReverseTravel() {
        val bar = BarTravel(12f)
        assertFalse(bar.move(-8f, 0f, hidden = false))
        assertTrue(bar.move(-5f, 0f, hidden = false))
        repeat(100) { assertTrue(bar.move(0f, 0f, hidden = true)) }
        assertTrue(bar.move(8f, 0f, hidden = true))
        assertTrue(bar.move(-1f, 0f, hidden = true))
        assertTrue(bar.move(5f, 0f, hidden = true))
        assertFalse(bar.move(7f, 0f, hidden = true))
        assertFalse(bar.move(0f, -30f, hidden = false))
        assertFalse(bar.move(1f, 20f, hidden = true))
    }

    @Test fun lookupNormalizesTypographyAndInflections() {
        assertEquals("courage", lookupKey(" “Courage,” "))
        assertEquals("socrates", lookupKey("Socrates’"))
        assertEquals("virtue", lookupKey("virtue’s"))
        assertEquals("free will", lookupKey("Free   will"))
        assertTrue("notice" in baseForms("noticing"))
        assertTrue("try" in baseForms("tries"))
        assertTrue("stop" in baseForms("stopped"))
    }
}
