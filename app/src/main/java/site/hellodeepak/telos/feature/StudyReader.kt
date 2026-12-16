package site.hellodeepak.telos

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyReader(u: StudyText, anchor: Int?, index: StudyIndex, s: State, vm: Session, go: (String) -> Unit) {
    val completed = s.value(u.key) == "done"
    val start = (anchor ?: s.value(u.key).toIntOrNull()?.takeUnless { s.has("restart") } ?: 0).coerceIn(
        0,
        u.blocks.size + 1
    )
    val state = rememberLazyListState(start)
    var menu by rememberSaveable { mutableStateOf(false) }
    var size by rememberSaveable(s.number("size")) { mutableIntStateOf(s.number("size")) }
    val scope = rememberCoroutineScope()
    val inquiry = index.questions.getValue(u.id)
    val progress by remember { derivedStateOf { state.firstVisibleItemIndex * 100 / (u.blocks.size + 1) } }
    var done by rememberSaveable { mutableStateOf(completed) }
    fun jump(i: Int) {
        menu = false
        scope.launch { state.scrollToItem(i) }
    }
    LaunchedEffect(state, done) {
        if (!done) {
            snapshotFlow { state.firstVisibleItemIndex }.collectLatest { at ->
                delay(550)
                vm.set(u.key, at.toString())
            }
        }
    }
    DisposableEffect(state) {
        onDispose { if (!done) vm.set(u.key, state.firstVisibleItemIndex.toString()) }
    }
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Link("‹ Back") { if (menu) menu = false else go("back") }
        Link(if (menu)"Read" else "Outline") { menu = !menu }
        Link(if (s.has(u.saved))"Saved ✓" else "Save") { vm.toggle(u.saved) }
    }
    if (menu) {
        androidx.activity.compose.BackHandler { menu = false }
        LazyColumn(contentPadding = pagePadding()) {
            item {
                Title("Reading size", 22)
                Choices(listOf("17", "19", "22", "25"), size.toString()) { size = it.toInt() }
                Item("Beginning", u.title) { jump(0) }
                Item("Telos reflection", inquiry.prompt) { jump(u.blocks.size + 1) }
                Link("Sources & licences") { go("study:credits") }
            }
            u.blocks.forEachIndexed { i, b ->
                if (b.kind == "heading") item { Item(b.body) { jump(i + 1) } }
            }
        }
        return
    }
    StudyBody(u, index, go, state, anchor, size, progress, done, { jump(0) }) {
        done = !done
        vm.set(u.key, if (done)"done" else "0")
        if (!done)jump(0)
    }
}

@Composable private fun StudyBody(u: StudyText, index: StudyIndex, go: (String) -> Unit, state: LazyListState, anchor: Int?, size: Int, progress: Int, done: Boolean, begin: () -> Unit, changeDone: () -> Unit) {
    val course = index.data.courses[u.course]
    val inquiry = index.questions.getValue(u.id)
    PageTurns(state) { state.layoutInfo.viewportSize.height }
    if (LocalPrefs.current?.has("noProgress") != true) {
        LinearProgressIndicator(
            progress = { progress / 100f },
            modifier = Modifier.fillMaxWidth(),
            color = accent
        )
    }
    LazyColumn(state = state, contentPadding = pagePadding(top = 18.dp, bottom = 18.dp)) {
        item {
            Meta(course.title, accent)
            Gap(10)
            Title(u.title, 28)
            Gap()
            val duration = if (LocalPrefs.current?.has("estimate") == true) "  ·  ${u.minutes} min" else ""
            Meta(u.author + duration + "  ·  CC BY 4.0")
            Link("Adaptation & sources") { go("study:credits") }
            Gap()
            Prose(inquiry.prompt, 18)
            Meta("Telos reflection", accent)
            Gap(24)
        }
        itemsIndexed(u.blocks) { i, b ->
            StudyPassage(b, anchor == i + 1, size)
        }
        item {
            Section("Telos reflection")
            Prose(inquiry.prompt)
            Link("Write in journal") { go("new:" + inquiry.prompt) }
            Gap()
            Primary(if (done)"Completed ✓ · Mark unread" else "Mark complete") {
                changeDone()
            }
            StudyLinks(u, index, inquiry, course, go)
        }
        items(u.terms.toList()) { (word, meaning) ->
            Title(word, 21)
            Prose(meaning, 17)
            Gap()
        }
        item { Link("Return to beginning") { begin() } }
    }
}

@Composable private fun StudyPassage(b: Passage, highlight: Boolean, size: Int) {
    Column(if (highlight)Modifier.background(accent.copy(alpha = .10f), RoundedCornerShape(8.dp)).padding(8.dp) else Modifier) {
        if (b.kind == "heading") {
            if (LocalPrefs.current?.has("noHeadings") != true) Title(b.body, 23)
        } else {
            val prefs = LocalPrefs.current
            SelectionContainer {
                if (prefs != null) {
                    ReadingParagraph(b.body, prefs, size)
                } else {
                    when (b.kind) {
                        "row" -> Prose(b.body, 16)
                        "quote" -> Column(Modifier.padding(start = 18.dp)) { Prose(b.body, size) }
                        else -> Prose(b.body, size)
                    }
                }
            }
        }
        if (b.kind == "heading") Gap(18)
    }
}

@Composable private fun StudyLinks(u: StudyText, index: StudyIndex, inquiry: Inquiry, course: Course, go: (String) -> Unit) {
    val next = index.data.units.dropWhile { it.id != u.id }.getOrNull(1)
    if (next != null && next.course == u.course) Item("Next · " + next.title) { go(next.key) }
    Item("Related reading", index.units.getValue(inquiry.related).title) { go("study:" + inquiry.related) }
    WithCatalogue { _, all ->
        all.find { it.id == inquiry.book }?.let { e ->
            Item("Companion book · " + e.title, e.by + "  ·  Offline") { go("edition:" + e.id) }
        }
    }
    Item("Course contents", course.title) { go("study:course:" + u.course) }
    Link("Sources & licences") { go("study:credits") }
    if (u.terms.isNotEmpty()) Section("Key concepts")
}
