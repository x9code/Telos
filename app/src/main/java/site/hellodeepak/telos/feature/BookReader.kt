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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextIndent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

private const val FULL_PERCENT = 100f
private const val MIN_INDENT_LENGTH = 90

@Composable fun BookReader(id: Int, s: State, vm: Session, go: (String) -> Unit, focus: Boolean, setFocus: (Boolean) -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 690.dp).fillMaxSize().padding(horizontal = s.number("margins").dp)) {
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
    val start = remember(e.id) { data.position(if (s.has("restart")) "" else s.value(key)) }
    val list = rememberLazyListState(start.first, start.second)
    val percent by remember(list, blocks.size) {
        derivedStateOf {
            if (!list.canScrollForward && list.layoutInfo.totalItemsCount > 0) {
                100
            } else {
                (100L * list.firstVisibleItemIndex / blocks.size).toInt()
            }
        }
    }
    var panel by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    var notice by rememberSaveable { mutableStateOf(true) }
    fun jump(i: Int) {
        panel = ""
        scope.launch { list.scrollToItem(i.coerceIn(blocks.indices)) }
    }
    fun save() {
        if (notice) return
        vm.set(key, "${list.firstVisibleItemIndex},${list.firstVisibleItemScrollOffset},v2")
    }
    DisposableEffect(key) { onDispose { save() } }
    LaunchedEffect(key) {
        snapshotFlow { list.isScrollInProgress || notice }.collect { if (!it)save() }
    }
    if (notice) {
        Column(Modifier.pageScroll().padding(pagePadding())) {
            Title(e.title, 26)
            Primary(if (start.first > 0 || start.second > 0)"Continue reading" else "Start reading") { notice = false }
            Link("Full licence") { panel = if (panel == "Licence")"" else "Licence" }
            Prose(if (panel == "Licence")data.license else data.notice, 15, 23, sans)
        }
        return
    }
    if (!focus) {
        if (s.has("estimate")) {
            val mins = remember(data) { blocks.estimatedMinutes() }
            Meta("About $mins min")
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            SelectionContainer(Modifier.weight(1f)) {
                Text(e.title, fontFamily = serif, fontSize = 21.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (!s.has("noProgress")) {
                BookPosition(percent) { jump((it * blocks.lastIndex / FULL_PERCENT).toInt()) }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            listOf("Contents", "Find", "Type", "Licence").forEach { label ->
                Link(label) { panel = if (panel == label)"" else label }
            }
        }
        when (panel) {
            "Licence" -> Column(Modifier.weight(1f).pageScroll().padding(pagePadding())) {
                Prose(data.notice + "\n\n" + data.license, 15, 23, sans)
            }
            "Type" -> Column(Modifier.heightIn(max = 215.dp).pageScroll()) { ReadingControls(s, vm) }
            "Contents" -> PageList(Modifier.weight(1f), contentPadding = pagePadding()) {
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
                PageList(Modifier.weight(1f), contentPadding = pagePadding()) {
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
    val leading = s.lineSize() - size
    val face = readingFont(s)
    val headings = remember(data) { data.headings.toSet() }
    PageTurns(list) { list.layoutInfo.viewportSize.height }
    Box(Modifier.weight(1f).fillMaxWidth()) {
        val padding = pagePadding(top = 18.dp, bottom = 18.dp)
        PageList(Modifier.fillMaxSize(), state = list, contentPadding = padding) {
            itemsIndexed(blocks) { i, text ->
                SelectionContainer {
                    if (i in headings) {
                        if (!s.has("noHeadings")) {
                            Text(
                                text,
                                Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 20.dp).semantics { heading() },
                                color = ink,
                                fontFamily = serif,
                                fontSize = (size + 4).sp,
                                lineHeight = (size + 13).sp,
                                textAlign = TextAlign.Center,
                                letterSpacing = 0.6.sp
                            )
                        }
                    } else {
                        val verse = '\n' in text
                        val marker = remember(text) { BookLayout.label(text) }
                        val opening = i == 0 || i - 1 in headings
                        val plain = marker == 0 && text.length >= MIN_INDENT_LENGTH
                        val indent = plain && !opening
                        val paragraph = buildAnnotatedString {
                            append(text)
                            if (marker > 0) {
                                addStyle(SpanStyle(color = accent, fontWeight = FontWeight.SemiBold), 0, marker)
                            }
                        }
                        Text(
                            paragraph,
                            Modifier.fillMaxWidth().padding(bottom = s.number("paragraph").dp),
                            color = ink,
                            fontFamily = face,
                            fontSize = size.sp,
                            lineHeight = (size + leading).sp,
                            style = s.readingStyle(indent, verse)
                        )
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
    }
}

@Suppress("FunctionNaming")
@Composable
private fun BookPosition(percent: Int, jump: (Float) -> Unit) {
    var target by remember { mutableStateOf<Float?>(null) }
    TextButton(
        onClick = { target = percent.toFloat() },
        modifier = Modifier.semantics { contentDescription = "Jump to reading position" }
    ) { Text("$percent%", fontFamily = sans) }
    val value = target ?: return
    AlertDialog(
        onDismissRequest = { target = null },
        title = { Text("Jump to ${value.toInt()}%", fontFamily = serif) },
        text = {
            Slider(
                value,
                { target = it },
                valueRange = 0f..FULL_PERCENT,
                modifier = Modifier.semantics { contentDescription = "Book position" }
            )
        },
        confirmButton = {
            Link("Go") {
                target = null
                jump(value)
            }
        },
        dismissButton = { Link("Cancel") { target = null } }
    )
}
