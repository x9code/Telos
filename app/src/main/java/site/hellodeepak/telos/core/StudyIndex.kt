package site.hellodeepak.telos

import android.content.Context
import kotlin.random.Random
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable data class Credit(val title: String, val by: String, val source: String)

@Serializable data class Course(val title: String, val credit: Int)

@Serializable data class Passage(val kind: String, val body: String)

@Serializable data class Inquiry(val prompt: String, val book: Int, val related: String)

@Serializable data class StudyText(val id: String, val title: String, val author: String, val course: Int, val terms: Map<String, String>, val blocks: List<Passage>) {
    val minutes by lazy { (blocks.sumOf { it.body.count { c -> c == ' ' } } / 210).coerceAtLeast(1) }
    val key get() = "study:$id"
    val saved get() = "save$key"
}

@Serializable data class Curriculum(val credits: List<Credit>, val courses: List<Course>, val units: List<StudyText>)
data class Concept(val name: String, val definition: String, val unit: StudyText)
data class Hit(val unit: StudyText, val paragraph: Int, val sample: String, val rank: Int)

@Serializable data class Thinker(val name: String, val question: String, val lesson: String)
class StudyIndex(val data: Curriculum, val questions: Map<String, Inquiry>, val thinkers: List<Thinker>) {
    fun locate(person: Thinker): String {
        val u = units.getValue(person.lesson)
        val name = person.name.substringAfterLast(" ").normal()
        val block = u.blocks.withIndex().filter { it.value.body.length > 80 && name in it.value.body.normal() }
            .maxByOrNull { p -> p.value.body.normal().split(name).size }?.index ?: -1
        return u.key + ":" + (block + 1)
    }
    val units = data.units.associateBy { it.id }
    val terms = data.units.flatMap { u -> u.terms.map { Concept(it.key, it.value, u) } }.sortedBy { it.name.lowercase() }
    private val titles = data.units.map { (it.title + " " + it.author + " " + data.courses[it.course].title + " " + questions.getValue(it.id).prompt).normal() }
    private val paragraphs by lazy {
        data.units.map { u ->
            u.blocks.map { block ->
                java.text.Normalizer.normalize(block.body.lowercase(), java.text.Normalizer.Form.NFD)
                    .filter(Char::isLetterOrDigit)
            }
        }
    }

    fun search(query: String): List<Hit> {
        val words = query.split(Regex("\\s+")).map { it.normal() }.filter(String::isNotBlank)
        if (words.isEmpty()) return emptyList()
        return data.units.mapIndexedNotNull { i, u ->
            val title = titles[i]
            val remaining = words.filterNot { it in title }
            val index = paragraphs[i].indexOfFirst { line -> words.all { it in line } }
            when {
                remaining.isEmpty() -> Hit(u, 0, u.author, 0)
                index >= 0 -> Hit(u, index + 1, u.blocks[index].body.take(165).let { if (it.length == 165) "$it…" else it }, 1)
                remaining.all { word -> paragraphs[i].any { word in it } } -> Hit(u, paragraphs[i].indexOfFirst { remaining.first() in it } + 1, u.author, 2)
                else -> null
            }
        }.sortedBy { it.rank }
    }
    fun cards(seed: Int) = terms.shuffled(Random(seed)).distinctBy { it.name.normal() }.take(10)
}

fun Context.loadStudy(): StudyIndex {
    fun read(name: String) = assets.open(name).bufferedReader().use { it.readText() }
    return StudyIndex(Json.decodeFromString(read("study.json")), Json.decodeFromString(read("questions.json")), Json.decodeFromString(read("thinkers.json")))
}
