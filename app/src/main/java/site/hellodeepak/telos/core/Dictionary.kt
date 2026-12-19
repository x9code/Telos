@file:Suppress("InvalidPackageDeclaration")

package site.hellodeepak.telos

import android.content.res.AssetManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class Lookup(val word: String, val meanings: List<String>)

private const val BUCKETS = 128
private const val MAX_QUERY = 80

internal fun lookupKey(selection: String): String = selection.take(MAX_QUERY + 1)
    .replace('’', '\'').lowercase().trim { !it.isLetterOrDigit() }
    .removeSuffix("'s").replace(Regex("\\s+"), " ")

internal fun baseForms(word: String): List<String> = buildList {
    if (word.endsWith("ies")) add(word.removeSuffix("ies") + "y")
    if (word.endsWith("ied")) add(word.removeSuffix("ied") + "y")
    if (word.endsWith("s")) add(word.dropLast(1))
    if (word.endsWith("es")) add(word.dropLast(2))
    for (suffix in listOf("ed", "ing", "er", "est")) {
        if (!word.endsWith(suffix)) continue
        val stem = word.removeSuffix(suffix)
        add(stem)
        add(stem + "e")
        if (stem.length > 2 && stem.last() == stem[stem.lastIndex - 1]) add(stem.dropLast(1))
    }
}.filter { it.length > 1 }.distinct()

internal class Dictionary(private val assets: AssetManager) {
    private val usage by lazy {
        assets.open("usage.tsv").bufferedReader().useLines { lines ->
            lines.associate { line ->
                val (word, _, meaning) = line.split('\t')
                word to meaning
            }
        }
    }
    private val exceptions by lazy {
        assets.open("wordnet/exceptions.tsv").bufferedReader().useLines { lines ->
            lines.associate { line ->
                val fields = line.split('\t')
                fields.first() to fields.drop(1)
            }
        }
    }

    private fun english(word: String): List<String> {
        val bucket = word.sumOf { it.code } % BUCKETS
        val prefix = word + "\t"
        val entry = assets.open("wordnet/$bucket.tsv").bufferedReader().useLines { rows ->
            rows.firstOrNull { it.startsWith(prefix) }
        } ?: return emptyList()
        // Each pair is a grammatical label followed by its definition. Ignore incomplete pairs.
        return entry.removePrefix(prefix).split('\t').chunked(2).mapNotNull { it.getOrNull(1) }
    }

    suspend fun lookup(selection: String, repo: Repository): Lookup = withContext(Dispatchers.IO) {
        val word = lookupKey(selection)
        if (word.isBlank() || selection.length > MAX_QUERY) return@withContext Lookup("", emptyList())
        val terms = repo.book.await().chapters.flatMap { it.terms }
        val concepts = repo.study.terms
        for (key in (listOf(word) + exceptions[word].orEmpty() + baseForms(word)).distinct()) {
            val normal = key.normal()
            val meanings = buildList {
                terms.firstOrNull { it.word.normal() == normal }?.let { add(it.meaning) }
                concepts.firstOrNull { it.name.normal() == normal }?.let { add(it.definition) }
                usage[key]?.let { add(it) }
                addAll(english(key))
            }.filter(String::isNotBlank).distinct()
            if (meanings.isNotEmpty()) return@withContext Lookup(key, meanings)
        }
        Lookup(word, emptyList())
    }

    suspend fun license() = withContext(Dispatchers.IO) {
        assets.open("wordnet/LICENSE.txt").bufferedReader().use { it.readText() }
    }
}
