package site.hellodeepak.telos

import android.content.Intent
import android.net.Uri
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

@Composable fun BookReader(id: Int, s: State, vm: Session, go: (String) -> Unit, focus: Boolean, setFocus: (Boolean) -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 690.dp).fillMaxSize().padding(horizontal = 22.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Link("‹  Back") { go("back") }
                Spacer(Modifier.weight(1f))
                Link(if (focus)"Show controls" else "Focus") { setFocus(!focus) }
            }
            WithCatalogue { catalogue, all ->
                val edition = all.find { it.id == id }
                if (edition == null) {
                    Meta("This edition is unavailable.")
                    return@WithCatalogue
                }
                var failed by remember { mutableStateOf(false) }
                val volume by produceState<Volume?>(null, id) {
                    value = withContext(Dispatchers.IO) { runCatching { catalogue.read(edition) }.getOrNull() }
                    failed = value == null
                }
                val data = volume
                when {
                    failed -> Item("Open book details", "Check the download or use the source edition.") { go("edition:$id") }
                    data == null -> Meta("Opening book…")
                    else -> Pages(data, edition, s, vm, focus)
                }
            }
        }
    }
}

@Composable fun ColumnScope.Pages(data: Volume, e: Edition, s: State, vm: Session, focus: Boolean) {
    val key = "volume:" + e.id
    val scope = rememberCoroutineScope()
    val blocks = data.paragraphs
    val start = remember(e.id) { s.value(key).split(",").map { it.toIntOrNull() ?: 0 } }
    val list = rememberLazyListState(start.first().coerceIn(blocks.indices), (start.getOrNull(1) ?: 0).coerceIn(0, 500000))
    val index by remember { derivedStateOf { list.firstVisibleItemIndex } }
    val percent = if (!list.canScrollForward && list.layoutInfo.totalItemsCount > 0)100 else (100L * index / blocks.size).toInt()
    var panel by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var notice by rememberSaveable { mutableStateOf(true) }
    fun jump(i: Int) {
        panel = ""
        scope.launch { list.scrollToItem(i.coerceIn(blocks.indices)) }
    }
    fun save() {
        if (notice) return
        vm.set(key, "${list.firstVisibleItemIndex},${list.firstVisibleItemScrollOffset}")
    }
    DisposableEffect(key) { onDispose { save() } }
    LaunchedEffect(key) {
        snapshotFlow { list.isScrollInProgress || notice }.collect { if (!it)save() }
    }
    if (notice) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Title(e.title, 26)
            Primary(if (start.first() > 0 || (start.getOrNull(1) ?: 0) > 0)"Continue reading" else "Start reading") { notice = false }
            Link("Full licence") { panel = if (panel == "Licence")"" else "Licence" }
            SelectionContainer { Prose(if (panel == "Licence")data.license else data.notice, 15, 23, sans) }
        }
        return
    }
    if (!focus) {
        Text(e.title, fontFamily = serif, fontSize = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            listOf("Contents", "Find", "Type", "Licence").forEach { label ->
                Link(label) { panel = if (panel == label)"" else label }
            }
        }
        when (panel) {
            "Licence" -> Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) { SelectionContainer { Prose(data.notice + "\n\n" + data.license, 15, 23, sans) } }
            "Type" -> Column(Modifier.heightIn(max = 215.dp).verticalScroll(rememberScrollState())) { ReadingControls(s, vm) }
            "Contents" -> LazyColumn(Modifier.weight(1f)) {
                item { Item("Beginning") { jump(0) } }
                items(data.headings) { i -> Item(blocks[i], "Passage " + (i + 1)) { jump(i) } }
                item { Item("End") { jump(blocks.lastIndex) } }
            }
            "Find" -> {
                Field("Find in this book", query) { query = it }
                val results by produceState(emptyList<Int>(), query) {
                    val needle = query.trim()
                    value = if (needle.isBlank())emptyList() else withContext(Dispatchers.Default) { blocks.indices.filter { blocks[it].contains(needle, true) } }
                }
                Meta("${results.size} matching passages")
                LazyColumn(Modifier.weight(1f)) {
                    items(results) { i ->
                        val at = blocks[i].indexOf(query.trim(), ignoreCase = true).coerceAtLeast(0)
                        Item(blocks[i].drop((at - 35).coerceAtLeast(0)).take(120), "Passage " + (i + 1)) { jump(i) }
                    }
                }
            }
        }
        if (panel in listOf("Licence", "Contents", "Find"))return
    }
    val size = s.value("size", "19").toInt()
    val leading = s.value("leading", "12").toInt()
    val face = if (s.has("sans"))sans else serif
    val headings = remember(data) { data.headings.toSet() }
    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = list, contentPadding = PaddingValues(vertical = 18.dp)) {
        itemsIndexed(blocks) { i, text ->
            SelectionContainer {
                if (i in headings) {
                    Title(text, size + 3)
                } else {
                    Prose(text, size, size + leading, face)
                }
            }
        }
        item {
            Section("End of text")
            Link("Read again") { jump(0) }
            Link("Source and licence") {
                notice = true
                panel = ""
            }
        }
    }
    if (focus) LinearProgressIndicator(progress = { percent / 100f }, modifier = Modifier.fillMaxWidth())
    if (!focus) {
        var scrub by remember { mutableFloatStateOf(-1f) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Meta(if (scrub < 0)"$percent%" else "${scrub.toInt()}%")
            Spacer(Modifier.width(16.dp))
            Slider(if (scrub < 0)percent.toFloat() else scrub, { scrub = it }, valueRange = 0f..100f, onValueChangeFinished = {
                if (scrub >= 0)jump((scrub * blocks.lastIndex / 100).toInt())
                scrub = -1f
            })
        }
    }
}
