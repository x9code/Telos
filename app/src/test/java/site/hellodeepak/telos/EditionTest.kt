package site.hellodeepak.telos

import java.io.File
import java.time.*
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class EditionTest {
    private val b = Json.decodeFromString<Book>(File("../content/book.json").readText())
    private val date = LocalDate.of(2026, 12, 16)

    @Test fun fullCycle() {
        val picks = b.pool.indices.map { DailyQuotationProvider.pick(b.pool, date.plusDays(it.toLong()), null) }
        assertEquals(b.pool.toSet(), picks.toSet())
        assertTrue(picks.zipWithNext().all { b.chapter(it.first) != b.chapter(it.second) })
    }

    @Test fun storedSelectionSurvivesReordering() {
        val thought = b.pool.first()
        assertEquals(thought, DailyQuotationProvider.pick(b.pool.reversed(), date, thought.id))
    }

    @Test fun handlesRemovedId() {
        assertNotNull(DailyQuotationProvider.pick(b.pool, date, "gone"))
    }

    @Test fun daylightSaving() {
        val zone = ZoneId.of("America/New_York")
        for ((d, hours) in mapOf("2026-03-08" to 23L, "2026-11-01" to 25L)) {
            val start = LocalDate.parse(d).atStartOfDay(zone)
            assertEquals(hours * 3600000, DailyQuotationProvider.delay(start, LocalTime.MIDNIGHT))
        }
    }

    @Test fun customBoundary() {
        val start = date.atStartOfDay(ZoneId.of("Asia/Kolkata"))
        assertEquals(date.minusDays(1), DailyQuotationProvider.day(start, LocalTime.NOON))
        assertEquals(date, DailyQuotationProvider.day(start.plusHours(12), LocalTime.NOON))
    }

    @Test fun search() {
        assertEquals("hume", b.search("Dávid HUME!").first().id)
        assertTrue(b.search("Zzzzz").isEmpty())
    }

    @Test fun uniqueRoutes() {
        assertEquals(b.entries.size, b.entries.distinctBy { it.id }.size)
        b.pool.forEach { assertEquals(it, b.entry(it.id)?.thought) }
    }

    @Test fun invalidEditionRejected() {
        assertThrows(IllegalArgumentException::class.java) { b.copy(chapters = b.chapters + b.chapters.first()) }
    }
}
