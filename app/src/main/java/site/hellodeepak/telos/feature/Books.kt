package site.hellodeepak.telos

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable fun WithCatalogue(content: @Composable (Catalogue, List<Edition>) -> Unit) {
    val catalogue = LocalContext.current.repo.catalogue
    var attempt by remember { mutableIntStateOf(0) }
    val items by produceState<List<Edition>?>(null, attempt) {
        value = withContext(Dispatchers.IO) { runCatching { catalogue.editions }.getOrDefault(emptyList()) }
    }
    val list = items
    when {
        list == null -> Meta("Opening the catalogue…")
        list.isEmpty() -> Link("Catalogue unavailable · Retry") { attempt++ }
        else -> content(catalogue, list)
    }
}

@Composable fun BookShelf(s: State, go: (String) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Books", fontFamily = serif, fontSize = 25.sp, modifier = Modifier.weight(1f))
        Link("Browse all →") { go("Books") }
    }
    WithCatalogue { _, all ->
        val recent = s.rows.firstOrNull { it.id.startsWith("volume:") }?.id?.substringAfter(":")?.toIntOrNull()
        val last = all.find { it.id == recent }
        if (last != null && !s.has("noResume")) {
            Item(
                "Resume · " + last.title,
                last.by
            ) { go(if (last.bundled)"volume:" + last.id else "edition:" + last.id) }
        }
        Gap(8)
        val tones = listOf(0xff384d44, 0xff8a4635, 0xff4e5365, 0xff6a523e)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            itemsIndexed(all.take(8), key = { _, e -> e.id }) { i, e ->
                Row(Modifier.width(134.dp).heightIn(min = 183.dp).background(Color(tones[i % tones.size]), RoundedCornerShape(3.dp, 9.dp, 9.dp, 3.dp)).clickable { go("edition:" + e.id) }.height(IntrinsicSize.Max)) {
                    Spacer(Modifier.width(7.dp).fillMaxHeight().background(Color.Black.copy(alpha = .14f)))
                    Column(Modifier.padding(12.dp)) {
                        SelectionContainer {
                            Text(
                                e.title.substringBefore(" · "),
                                fontFamily = serif,
                                fontSize = 18.sp,
                                lineHeight = 22.sp,
                                color = Color(0xfffff9ed)
                            )
                        }
                        Gap(10)
                        HorizontalDivider(color = Color.White.copy(alpha = .38f))
                        Gap(8)
                        SelectionContainer {
                            Text(
                                e.by,
                                fontFamily = sans,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                color = Color(0xfff6eee4)
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Icon(painterResource(R.drawable.sun), null, Modifier.size(27.dp), tint = Color(0xffe3c7a3))
                    }
                }
            }
        }
        Gap(10)
        Meta("${all.count { it.bundled }} included offline  ·  ${all.size} catalogue entries")
    }
    Gap(24)
}

@Suppress("FunctionNaming") // Compose screen
@Composable
fun Books(s: State, go: (String) -> Unit, savedOnly: Boolean, offline: Boolean = false) {
    WithCatalogue { catalogue, all ->
        var query by rememberSaveable { mutableStateOf("") }
        val initial = when {
            savedOnly -> "Saved"
            offline -> "Offline"
            else -> "All"
        }
        var mode by rememberSaveable { mutableStateOf(initial) }
        val scroll = rememberLazyListState()
        val downloads by produceState(emptySet<Int>()) { value = withContext(Dispatchers.IO) { catalogue.available() } }
        val results by produceState<List<Edition>?>(null, query, mode, downloads, s.rows) {
            val q = query.trim()
            val filter = mode
            val subset = withContext(Dispatchers.Default) {
                s.filterBooks(all, q, filter, downloads)
            }
            value = subset
        }
        PageList(state = scroll, modifier = Modifier.fillMaxSize(), contentPadding = pagePadding()) {
            item {
                Title("Books")
                Field("Title, author, subject or language", query) {
                    query = it
                    scroll.requestScrollToItem(0)
                }
                Choices(listOf("All", "Offline", "Saved", "Started"), mode) {
                    mode = it
                    scroll.requestScrollToItem(0)
                }
                Meta("Project Gutenberg · Philosophy & related works")
                Gap(8)
            }
            val list = results
            when {
                list == null -> item { Meta("Searching…") }
                list.isEmpty() -> item {
                    Prose("No books match this selection.")
                    Link("Show all books") {
                        query = ""
                        mode = "All"
                    }
                }
                else -> {
                    item { Meta(if (list.size == 1)"1 edition" else "${list.size} editions", accent) }
                    items(list, key = { it.id }) { e ->
                        val status = when {
                            e.bundled || e.id in downloads -> "Offline"
                            else -> "Download"
                        }
                        Item(e.title, e.by + " · " + e.language + " · " + status) { go("edition:" + e.id) }
                    }
                }
            }
        }
    }
}

@Composable fun EditionPage(e: Edition, catalogue: Catalogue, s: State, vm: Session, go: (String) -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf("") }
    var ready by remember { mutableStateOf<Boolean?>(null) }
    var remove by remember { mutableStateOf(false) }
    fun getText(uri: Uri?) {
        if (busy)return
        busy = true
        message = ""
        scope.launch {
            try {
                catalogue.fetch(e, uri)
                ready = true
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (error: Exception) {
                message = when (error) {
                    is IllegalStateException -> error.message ?: "Check your connection and storage."
                    is IllegalArgumentException -> "Choose the complete plain text for edition #${e.id}, up to 8 MiB."
                    is javax.net.ssl.SSLException -> "Could not verify the secure connection. Use the source link or import a text file."
                    is java.net.UnknownHostException -> "Book host unreachable. Check your connection or import a text file."
                    else -> "Text unavailable. Check your connection and storage, or import the source text."
                }
            } finally {
                busy = false
            }
        }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null)getText(uri) }
    LaunchedEffect(e.id) { ready = e.bundled || withContext(Dispatchers.IO) { e.id in catalogue.available() } }
    Meta("Project Gutenberg  ·  #${e.id}  ·  ${e.language}", accent)
    Gap(12)
    Title(e.title)
    Prose(e.author.ifBlank { "Author unlisted" })
    val saved = "savebook:" + e.id
    val started = s.has("volume:" + e.id)
    if (ready == true) {
        Primary(if (started)"Resume book" else "Read book") { go("volume:" + e.id) }
    } else if (ready == false) {
        Meta("Download the text from gutenberg.pglaf.org. The host receives your IP address and this edition number. Check local copyright rules before downloading.")
        Gap()
        if (busy) {
            LinearProgressIndicator(Modifier.fillMaxWidth())
        } else {
            Primary("Download free text") { getText(null) }
            Link("Import this edition from Files") { pick.launch(arrayOf("text/plain", "application/octet-stream")) }
            Meta("For manual import, open the source below and save the Plain Text UTF-8 file.")
        }
    }
    if (message.isNotEmpty())Meta(message)
    Link(if (s.has(saved))"Remove from saved books" else "Save book") {
        if (!s.has(saved) && s.has("autoBook") && ready == false) getText(null)
        vm.toggle(saved)
    }
    if (ready == true && !e.bundled) Link("Remove download") { remove = true }
    if (remove) {
        Confirm("Remove the local copy and keep your reading position?", { remove = false }) {
            remove = false
            scope.launch {
                if (withContext(Dispatchers.IO) { catalogue.remove(e.id) }) ready = false else message = "Could not remove the download."
            }
        }
    }
    if (e.subjects.isNotBlank()) {
        Section("Subjects")
        Prose(e.subjects)
    }
    Link("View source & other formats ↗") {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(e.source))) }.onFailure { message = "No browser available." }
    }
    Meta("Editions and translations can have different copyright terms by country. The source notice and licence are included with the text.")
}

private fun State.filterBooks(all: List<Edition>, q: String, filter: String, downloads: Set<Int>): List<Edition> {
    val words = q.split(Regex("\\s+")).filter(String::isNotBlank).map { it.normal() }
    return all.filter { e ->
        when (filter) {
            "Offline" -> e.bundled || e.id in downloads
            "Saved" -> has("savebook:" + e.id)
            "Started" -> has("volume:" + e.id)
            else -> true
        } && words.all { it in e.index }
    }
}
