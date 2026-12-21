package site.hellodeepak.telos

import java.text.Normalizer
import java.time.*
import kotlinx.serialization.Serializable

@Serializable data class Book(val version: Int, val language: String, val license: String, val kind: String, val review: String, val chapters: List<Chapter>, val templates: Map<String, String>, val labs: List<Lab>) {
    init {
        require(version == 1 && kind == "PARAPHRASE" && chapters.isNotEmpty())
        require(chapters.distinctBy { it.id }.size == chapters.size)
        require(chapters.all { it.thoughts.isNotEmpty() && it.blocks.isNotEmpty() && it.terms.isNotEmpty() })
        val ids = chapters.flatMap { it.thoughts }.map { it.id }
        require(ids.distinct().size == ids.size)
    }
    val entries by lazy {
        buildList {
            chapters.groupBy { it.school }.forEach { (school, cs) ->
                add(Entry("school-" + cs.first().id, "School", school, cs.joinToString("\n\n") { it.bio }, cs.first()))
            }
            chapters.groupBy { it.path }.forEach { (path, cs) ->
                add(Entry("path-" + cs.first().id, "Path", path, cs.joinToString { it.title }, cs.first()))
            }
            chapters.forEach { c ->
                add(Entry(c.id, "Philosopher", c.name, c.bio, c))
                add(Entry("lesson-" + c.id, "Lesson", c.title, c.blocks.joinToString("\n\n"), c))
                add(Entry("practice-" + c.id, "Practice", c.practice, "", c))
                c.terms.forEach { add(Entry("term-" + it.word, "Concept", it.word, it.meaning, c)) }
                c.thoughts.forEach {
                    add(Entry(it.id, "Thought", it.text, it.reading, c, it))
                    add(Entry("q-" + it.id, "Question", it.question, it.reading, c, it))
                }
            }
            labs.forEach { add(Entry("lab-" + it.title, "Thought Lab", it.title, it.caseText, chapters.first(), lab = it)) }
        }
    }
    fun entry(id: String) = entries.firstOrNull { it.id == id }
    val pool by lazy { chapters.flatMap { it.thoughts }.sortedBy { it.id.substringAfterLast('-') } }
    fun chapter(t: Thought) = chapters.first { t in it.thoughts }
    fun search(query: String): List<Entry> {
        val q = query.normal()
        return entries.mapNotNull { e ->
            val title = e.title.normal()
            val rank = when {
                q == title -> 0
                title.startsWith(q) -> 1
                q in title -> 2
                e.lab != null && q in e.body.normal() -> 3
                q in (e.body + " " + e.c.topic + " " + e.c.name + " " + e.c.school).normal() && e.lab == null -> 3
                else -> return@mapNotNull null
            }
            rank to e
        }.sortedBy { it.first }.map { it.second }
    }
}
fun String.normal() = Normalizer.normalize(lowercase(), Normalizer.Form.NFD).replace(Regex("[^\\p{L}\\p{N}]"), "")

@Serializable data class Chapter(val id: String, val name: String, val school: String, val topic: String, val path: String, val work: String, val url: String, val bio: String, val terms: List<Term>, val thoughts: List<Thought>, val title: String, val blocks: List<String>, val practice: String, val check: String)

@Serializable data class Thought(val id: String, val text: String, val question: String, val reading: String)

@Serializable data class Term(val word: String, val meaning: String)

@Serializable data class Lab(val title: String, val caseText: String, val reply: String, val study: String)
data class Entry(val id: String, val type: String, val title: String, val body: String, val c: Chapter, val thought: Thought? = null, val lab: Lab? = null)
object DailyQuotationProvider {
    fun pick(pool: List<Thought>, day: LocalDate, stored: String?) = pool.find { it.id == stored } ?: pool[Math.floorMod(day.toEpochDay(), pool.size.toLong()).toInt()]
    fun day(now: ZonedDateTime, time: LocalTime) = now.toLocalDate().let {
        if (now.isBefore(it.atTime(time).atZone(now.zone))) it.minusDays(1) else it
    }
    fun delay(now: ZonedDateTime, time: LocalTime): Long {
        val next = day(now, time).plusDays(1).atTime(time).atZone(now.zone)
        return Duration.between(now, next).toMillis().coerceAtLeast(1000)
    }
}

@Serializable data class Style(
    val theme: String = "Ivory",
    val filter: String = "Daily",
    val font: String = "Serif",
    val size: Int = 0,
    val align: String = "Left",
    val opacity: Int = 100,
    val light: Boolean = false,
    val padding: Int = 0,
    val marks: Boolean = false,
    val author: Boolean = true,
    val source: Boolean = false,
    val date: Boolean = false,
    val brand: Boolean = false,
    val bookmark: Boolean = false,
    val reflect: Boolean = false,
    val tap: String = "Meaning",
    val time: String = "00:00",
    val ownTime: Boolean = false,
    val radius: String = "Soft",
    val interval: Int = 0,
    val glassIntensity: Int = 70,
    val autoContrast: Boolean = true,
    val glassTint: Boolean = false,
    val showTime: Boolean = false,
    val showSeconds: Boolean = false
)

internal val Style.followsApp get() = !ownTime && time == "00:00"
