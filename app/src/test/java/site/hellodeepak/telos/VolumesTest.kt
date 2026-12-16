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
            assertTrue(data.paragraphs.all { it.length <= 950 })
            val source = File(folder, "books/${e.id}.txt").readText().substringAfter("*** START OF").substringAfter('\n').substringBeforeLast("*** END OF")
            assertEquals(e.title, source.filterNot(Char::isWhitespace), data.paragraphs.joinToString("").filterNot(Char::isWhitespace))
        }
    }

    @Test fun proseVerseAndNumberedEntries() {
        val first = "I. The first observation spans more than one printed line in this edition\nand finishes here."
        val second = "II. Here is another."
        assertEquals(listOf(first.replace('\n', ' '), second), BookLayout.layout(first + "\n" + second))
        val verse = "  The water flows,\n  the reed bends,\n  the light returns."
        assertEquals(listOf("The water flows,\nthe reed bends,\nthe light returns."), BookLayout.layout(verse))
        val long = List(150) { "This is an example of a complete sentence." }.joinToString(" ")
        val parts = BookLayout.layout(long)
        assertEquals(long, parts.joinToString(" "))
        assertTrue(parts.size > 5 && parts.all { it.endsWith('.') })
    }

    @Test fun positionsSurviveReflow() {
        val body = List(40) { "Thought is an activity we can practise." }.joinToString(" ")
        val data = Volume.parse("[#42]\n*** START OF TEST\n$body\n\nCHAPTER II\n\nA new thought.\n*** END OF TEST\n1.E.1.", 42)
        val chapter = data.paragraphs.indexOf("CHAPTER II")
        assertTrue(chapter > 1)
        assertEquals(chapter to 8, data.position("1,8"))
        assertEquals(1 to 8, data.position("1,8,v2"))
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
