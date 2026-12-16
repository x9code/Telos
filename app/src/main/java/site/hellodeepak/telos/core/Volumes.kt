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
    internal val folder get() = File(ctx.filesDir, "editions")
    internal val external get() = ctx.getExternalFilesDir(null)?.let { File(it, "editions") }
    internal val folders get() = listOfNotNull(folder, external)
    private fun file(id: Int) = folders.map { File(it, "$id.txt") }.firstOrNull { it.exists() } ?: File(
        folder,
        "$id.txt"
    )
    val editions by lazy {
        ctx.assets.open("editions.json").bufferedReader().use { Json.decodeFromString<List<Edition>>(it.readText()) }
    }
    fun available() = folders.flatMap { it.listFiles().orEmpty().toList() }.filter { it.extension == "txt" }.mapNotNull { it.nameWithoutExtension.toIntOrNull() }.toSet()
    fun remove(id: Int) = file(id).delete()
    fun read(e: Edition): Volume {
        val input = if (e.bundled)ctx.assets.open("books/${e.id}.txt") else file(e.id).inputStream()
        return input.use { Volume.parse(it.bufferedReader().readText(), e.id) }
    }

    // Only a deliberate download action can cross the network boundary.
    suspend fun fetch(e: Edition, local: android.net.Uri? = null) = withContext(Dispatchers.IO) {
        require(!e.bundled && e.id > 0)
        if (local == null && ctx.repo.dao.read("wifi") != null) {
            val manager = ctx.getSystemService(android.net.ConnectivityManager::class.java)
            check(
                manager.getNetworkCapabilities(manager.activeNetwork)
                    ?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
            ) { "Wi-Fi required" }
        }
        val destination = if (ctx.repo.dao.read("externalBooks") != null) external ?: folder else folder
        val url = URL("https://gutenberg.pglaf.org/cache/epub/${e.id}/pg${e.id}.txt")
        val connection = if (local == null)url.openConnection() as HttpsURLConnection else null
        destination.mkdirs()
        val temp = File.createTempFile("book", ".part", destination)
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
            check(temp.renameTo(File(destination, "${e.id}.txt")))
        } finally {
            connection?.disconnect()
            temp.delete()
        }
    }
}

data class Volume(
    val notice: String,
    val license: String,
    val paragraphs: List<String>,
    val headings: List<Int>,
    private val legacy: List<Int>
) {
    fun position(saved: String): Pair<Int, Int> {
        val parts = saved.split(",")
        val old = parts.firstOrNull()?.toIntOrNull() ?: 0
        val index = if (parts.getOrNull(2) == "v2")old else legacy.getOrNull(old) ?: 0
        val offset = parts.getOrNull(1)?.toIntOrNull() ?: 0
        return index.coerceIn(paragraphs.indices) to offset.coerceIn(0, MAX_SCROLL_OFFSET)
    }
    companion object {
        private const val MAX_SCROLL_OFFSET = 500000
        private val gaps = Regex("\\n[ \\t]*\\n(?:[ \\t]*\\n)*")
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
            val paragraphs = mutableListOf<String>()
            val legacy = mutableListOf<Int>()
            contents.trim().split(gaps).forEach { block ->
                val formatted = BookLayout.layout(block)
                // Map checkpoints saved by the 0.3 reader to their original source block.
                val lines = block.trim().lines()
                val verse = lines.size > 1 && lines.count { it.length < 56 || it.startsWith(' ') } * 2 >= lines.size
                val paragraph = if (verse) lines.joinToString("\n") { it.trimEnd() } else lines.joinToString(" ") { it.trim() }
                var cursor = 0
                var consumed = 0
                for (offset in paragraph.indices step 4000) {
                    while (cursor < formatted.lastIndex && consumed + formatted[cursor].length < offset) {
                        consumed += formatted[cursor].length + 1
                        cursor++
                    }
                    legacy.add(paragraphs.size + cursor)
                }
                paragraphs.addAll(formatted)
            }
            require(paragraphs.isNotEmpty())
            val headings = paragraphs.indices.filter {
                val p = paragraphs[it]
                BookLayout.isHeading(p)
            }
            return Volume(header.trim(), license, paragraphs, headings, legacy)
        }
    }
}
