package site.hellodeepak.telos

import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class VolumesTest {
    private val folder = File("../content")
    private val editions = Json.decodeFromString<List<Edition>>(File(folder, "editions.json").readText())

    @Test fun parseAllOfflineBooks() {
        val included = editions.filter { it.bundled }
        assertTrue(included.size >= 43)
        included.forEach { e ->
            val data = Volume.parse(File(folder, "books/${e.id}.txt").readText(), e.id)
            assertTrue(e.title, data.paragraphs.size > 10)
            assertTrue(e.title, data.notice.contains("Gutenberg"))
            assertTrue(e.title, data.license.contains("1.E.1."))
            assertTrue(data.paragraphs.all { it.length <= 4000 })
        }
    }

    @Test fun rejectsPartialOrUnrelatedText() {
        val raw = File(folder, "books/2680.txt").readText()
        assertThrows(IllegalArgumentException::class.java) { Volume.validate(raw, 71) }
        assertThrows(IllegalArgumentException::class.java) { Volume.validate(raw.take(8000), 2680) }
        assertThrows(IllegalArgumentException::class.java) { Volume.validate("<html>Not found</html>", 2680) }
    }

    @Test fun catalogueAndHeadingIndex() {
        assertEquals(editions.size, editions.distinctBy { it.id }.size)
        assertTrue(editions.size > 3700)
        val meditations = editions.first { it.id == 2680 }
        assertTrue("marcusaurelius" in meditations.index)
        val data = Volume.parse(File(folder, "books/2680.txt").readText(), 2680)
        assertTrue(data.headings.any { data.paragraphs[it] == "THE FIRST BOOK" })
        assertTrue(editions.any { it.id == 2388 && "bhagavadgita" in it.index })
    }
}
