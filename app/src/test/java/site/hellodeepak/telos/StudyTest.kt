package site.hellodeepak.telos

import java.io.File
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test

class StudyTest {
    private val index = StudyIndex(Json.decodeFromString(File("../content/study.json").readText()), Json.decodeFromString(File("../content/questions.json").readText()), Json.decodeFromString(File("../content/thinkers.json").readText()))

    @Test fun allReadingsConnect() {
        assertEquals(69, index.units.size)
        assertEquals(index.units.keys, index.questions.keys)
        assertEquals(318, index.terms.size)
        assertEquals(65, index.thinkers.size)
        assertTrue(index.thinkers.all { !index.locate(it).endsWith(":0") })
        assertTrue(index.questions.values.all { it.related in index.units })
        assertTrue(index.units.values.all { it.blocks.size > 10 })
    }

    @Test fun searchAndRecall() {
        assertTrue(index.search("Nyaya").any { it.unit.id == "m00015" && it.paragraph > 0 })
        assertTrue(index.search("Hume").isNotEmpty())
        assertTrue(index.search("René Descartes").isNotEmpty())
        assertEquals(index.cards(47), index.cards(47))
        assertEquals(10, index.cards(47).distinctBy { it.name.normal() }.size)
    }
}
