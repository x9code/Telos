package site.hellodeepak.telos

import android.content.Context
import java.io.File
import java.net.URL
import java.util.Locale
import javax.net.ssl.HttpsURLConnection
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class Edition(
    val id: Int,
    val title: String,
    val author: String,
    val lang: String,
    val subjects: String,
    val index: String,
    val sha: String = ""
) {
    val bundled get() = sha.isNotBlank()
    val source get() = "https://www.gutenberg.org/ebooks/$id"
    val language by lazy { lang.split(";").joinToString { Locale.forLanguageTag(it.trim()).getDisplayLanguage(Locale.ENGLISH) } }
    val by by lazy {
        val primary = author.substringBefore(";")
        val name = primary.replace(Regex(", [-0-9?].*$"), "")
        when {
            id == 2680 -> "Marcus Aurelius"
            id == 2388 -> "Trans. Edwin Arnold"
            id == 2017 -> "Trans. Max Müller"
            primary.isBlank() -> "Author unlisted"
            primary.contains("[") -> primary
            name.count { it == ',' } == 1 && name.contains(", ") && name.substringAfter(", ").isNotBlank() -> name.substringAfter(", ") + " " + name.substringBefore(",")
            else -> name
        }
    }
}
class Catalogue(private val ctx: Context) {
    private val folder get() = File(ctx.filesDir, "editions")
    private fun file(id: Int) = File(folder, "$id.txt")
    val editions by lazy {
        ctx.assets.open("editions.json").bufferedReader().use { Json.decodeFromString<List<Edition>>(it.readText()) }
    }
    fun available() = folder.listFiles().orEmpty().filter { it.extension == "txt" }.mapNotNull { it.nameWithoutExtension.toIntOrNull() }.toSet()
    fun remove(id: Int) = file(id).delete()
    fun read(e: Edition): Volume {
        val input = if (e.bundled)ctx.assets.open("books/${e.id}.txt") else file(e.id).inputStream()
        return input.use { Volume.parse(it.bufferedReader().readText(), e.id) }
    }

    // Only a deliberate download action can cross the network boundary.
    suspend fun fetch(e: Edition, local: android.net.Uri? = null) = withContext(Dispatchers.IO) {
        require(!e.bundled && e.id > 0)
        val url = URL("https://gutenberg.pglaf.org/cache/epub/${e.id}/pg${e.id}.txt")
        val connection = if (local == null)url.openConnection() as HttpsURLConnection else null
        folder.mkdirs()
        val temp = File.createTempFile("book", ".part", folder)
        try {
            val stream = if (connection != null) {
                connection.instanceFollowRedirects = false
                connection.connectTimeout = 15000
                connection.readTimeout = 30000
                connection.useCaches = false
                check(connection.responseCode == 200)
                connection.inputStream
            } else {
                requireNotNull(ctx.contentResolver.openInputStream(requireNotNull(local)))
            }
            stream.use { source ->
                temp.outputStream().use { output ->
                    val buffer = ByteArray(32768)
                    var total = 0
                    while (true) {
                        ensureActive()
                        val count = source.read(buffer)
                        if (count < 0)break
                        total += count
                        require(total <= 8 * 1024 * 1024)
                        output.write(buffer, 0, count)
                    }
                }
            }
            Volume.validate(temp.readText(), e.id)
            ensureActive()
            check(temp.renameTo(file(e.id)))
        } finally {
            connection?.disconnect()
            temp.delete()
        }
    }
}

data class Volume(val notice: String, val license: String, val paragraphs: List<String>, val headings: List<Int>) {
    companion object {
        private val gaps = Regex("\\n[ \\t]*\\n(?:[ \\t]*\\n)*")
        private val heading = Regex("(?i)^(book|chapter|section|part|preface|introduction|conclusion|appendix|prologue|epilogue|contents|foreword)\\b.*")
        fun validate(raw: String, id: Int) {
            require("#$id]" in raw.take(5000))
            val start = raw.indexOf("*** START OF")
            require(start >= 0 && raw.lastIndexOf("*** END OF") > start && "1.E.1." in raw)
        }
        fun parse(raw: String, id: Int): Volume {
            validate(raw, id)
            val text = raw.replace("\r", "")
            val header = text.substringBefore("*** START OF")
            val license = text.substring(text.lastIndexOf("*** END OF"))
            val contents = text.substringAfter("*** START OF").substringAfter('\n').substringBeforeLast("*** END OF")
            val paragraphs = contents.trim().split(gaps).flatMap { block ->
                val lines = block.trim().lines()
                val verse = lines.size > 1 && lines.count { it.length < 56 || it.startsWith(' ') } * 2 >= lines.size
                val paragraph = if (verse) lines.joinToString("\n") { it.trimEnd() } else lines.joinToString(" ") { it.trim() }
                paragraph.chunked(4000)
            }
            require(paragraphs.isNotEmpty())
            val headings = paragraphs.indices.filter {
                val p = paragraphs[it]
                p.length in 3..96 && (heading.matches(p) || (p.none(Char::isLowerCase) && p.count(Char::isUpperCase) >= 4))
            }
            return Volume(header.trim(), license, paragraphs, headings)
        }
    }
}
