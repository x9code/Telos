package site.hellodeepak.telos

import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

@Composable fun LessonRow(c: Chapter, s: State, go: (String) -> Unit) {
    val id = "lesson-" + c.id
    val step = s.value("read:$id")
    val progress = when (step) {
        "done" -> "Complete"
        "" -> "3 min"
        else -> "Part ${step.toInt() + 1} of ${c.blocks.size} · ~${(3 - 3 * step.toInt() / c.blocks.size)} min left"
    }
    Item(c.title, c.name + "  ·  " + progress) { go(id) }
}

@Composable fun Learn(s: State, go: (String) -> Unit) {
    Title("Learn")
    LearningProgress(s, go)
    StudyShelf(s, go)
    BookShelf(s, go)
    s.resume()?.takeUnless { s.has("noResume") }?.let {
        Meta("Continue reading", accent)
        LessonRow(it.c, s, go)
        Gap(24)
    }
    Title("Learning paths", 24)
    s.book.entries.filter { it.type == "Path" }.forEach { e ->
        val all = s.book.chapters.filter { it.path == e.title }
        Item(e.title, if (s.has("noStats")) "" else "${all.count(s::done)} of ${all.size} lessons  ·  Beginner") {
            go(e.id)
        }
    }
    Section("The Thought Lab")
    s.book.entries.filter { it.lab != null }.forEach { Item(it.title, it.body) { go(it.id) } }
}

private const val MAX_SEARCH_LENGTH = 100

@Composable fun Discover(page: String, s: State, vm: Session, go: (String) -> Unit) {
    val saved = page == "Library"
    var q by remember { mutableStateOf("") }
    var type by rememberSaveable { mutableStateOf(if (saved)"All" else "Philosopher") }
    Title(page)
    Field(if (saved)"Search saved items" else "Search Telos", q) {
        q = it
        type = "All"
    }
    StudySearch(q, saved, go)
    val book = s.book
    val all = remember(book, q) { book.search(q) }.filter { !saved || s.has("save" + it.id) }
    if (!saved && q.isEmpty()) {
        if (s.has("recentQueries") && s.has("lastQuery")) {
            Link("Recent · " + s.value("lastQuery")) {
                q = s.value("lastQuery")
                type = "All"
            }
        }
        Row {
            Link("Surprise me") { go(book.entries.random().id) }
            Link("Compare views") { go("Compare") }
        }
    }
    if (saved && q.isEmpty()) {
        Item("Saved books", "Open the reading shelf") { go("SavedBooks") }
        Meta("${s.book.chapters.count(s::done) + s.rows.count { it.id.startsWith("study:") && it.value == "done" }} lessons completed   ·   ${s.notes.count { it.folder == "Journal" }} entries   ·   ${s.rows.count { it.id.startsWith("save") }} saved")
        LibraryExtras(s, vm, go)
        Gap()
    }
    Choices(listOf("All") + all.map { it.type }.distinct(), type) { type = it }
    val list = all.filter { type == "All" || type == it.type }
    Gap(8)
    if (list.isEmpty() && !(saved && q.isEmpty() && s.rows.any { it.id.startsWith("save") })) {
        Prose(if (saved && q.isEmpty())"Save a passage or a thinker to return to it here." else "No other matches here. Try the course library above or a shorter word.")
        Link("Browse thinkers") {
            if (saved) {
                go("Explore")
            } else {
                type = "Philosopher"
                q = ""
            }
        }
    }
    Results(list, q, type) {
        if (!saved && q.isNotBlank() && s.has("recentQueries")) vm.set("lastQuery", q.take(MAX_SEARCH_LENGTH))
        go(it)
    }
}

@Suppress("FunctionNaming")
@Composable
private fun Results(list: List<Entry>, q: String, type: String, go: (String) -> Unit) {
    var count by rememberSaveable(q, type) { mutableIntStateOf(15) }
    list.take(count).forEach { e ->
        Item(
            e.title,
            when (e.type) {
                "Philosopher" -> e.c.school + " · " + e.c.topic
                "Thought" -> e.c.name + " · paraphrase"
                "School", "Path", "Thought Lab" -> e.type
                else -> e.type + " · " + e.c.name
            }
        ) {
            go(e.id)
        }
    }
    if (count < list.size) Link("Show more") { count += 15 }
}

@Composable fun Compare(s: State) {
    Title("Compare views")
    var ids by rememberSaveable { mutableStateOf("Epictetus|Epicurus") }
    Choices(s.book.chapters.map { it.name }, ids) { name ->
        val current = ids.split("|").filter(String::isNotBlank)
        ids = (if (name in current) current - name else (current + name).takeLast(3)).joinToString("|")
    }
    Meta("Choose up to three thinkers.")
    val cs = s.book.chapters.filter { it.name in ids.split("|") }
    for (label in listOf("Starting points", "In practice", "Questions to test")) {
        Section(label)
        cs.forEach { c ->
            Meta(c.name + " · " + c.school, accent)
            Prose(
                when (label) {
                    "In practice" -> c.practice
                    "Starting points" -> c.bio
                    else -> c.check
                }
            )
        }
    }
}

@Composable fun Detail(e: Entry, s: State, vm: Session, go: (String) -> Unit) {
    val c = e.c
    val ctx = LocalContext.current
    val key = "save" + e.id
    val related = s.book.chapters.filter { it.path == c.path }
    Meta(if (e.type == "Thought") "Daily wisdom" else e.type, accent)
    Gap(12)
    if (e.type == "Thought") {
        ThoughtBlock(e.thought!!, s, vm, go, true)
    } else {
        Title(e.title)
        Row {
            Link(if (s.has(key))"Saved ✓" else "Save") { vm.toggle(key) }
            if (e.type == "Philosopher") {
                Link("Share") { ctx.share(c.name + "\n" + c.bio + "\n" + c.work) }
                Link("Compare") { go("Compare") }
            }
        }
    }
    Collect(s, vm, e)
    when (e.type) {
        "Path" -> {
            Meta("Beginner · ${related.count(s::done)} of ${related.size} complete")
            related.forEach { LessonRow(it, s, go) }
            var reset by remember { mutableStateOf(false) }
            Link("Reset this path") { reset = true }
            if (reset) {
                Confirm("Clear reading progress for this path?", { reset = false }) {
                    related.forEach { vm.set("read:lesson-" + it.id, null) }
                    reset = false
                }
            }
            return
        }
        "Lesson" -> {
            Reader(e, s, vm, go)
            return
        }
        "Thought Lab" -> {
            Prose(e.body)
            val note = s.notes.firstOrNull { it.prompt == e.body && it.folder != "Trash" }
            if (note == null) {
                Primary("Write my first response") { go("new:" + e.body) }
                var show by rememberSaveable { mutableStateOf(false) }
                Link("Consider another view") { show = true }
                if (show) Prose(e.lab!!.reply)
            } else {
                Item("View my private response") { go("edit:" + note.id) }
                Section("Another view")
                Prose(e.lab!!.reply)
                Primary("Reconsider my answer") { go("new:" + e.title + " · What changed?") }
            }
            Link("Study the underlying idea") { go("study:" + e.lab!!.study) }
            return
        }
        "School" -> {
            s.book.chapters.filter { it.school == e.title }.forEach {
                Item(it.name, it.work) { go(it.id) }
                Prose(it.bio)
                Meta("A practical test", accent)
                Prose(it.practice)
                LessonRow(it, s, go)
            }
            Link("Compare views") { go("Compare") }
            return
        }
        "Thought" -> {
            Link("Create an image") { go("print:" + e.id) }
            Section("One reading")
            Prose(e.body)
            Meta("In context", accent)
            Prose(c.bio)
        }
        else -> SelectionContainer { Prose(e.body) }
    }
    val prompt = e.thought?.question ?: if (e.type == "Practice") e.title else c.check
    Item("Reflect", prompt) { go("new:" + prompt) }
    if (e.type != "Philosopher") Item(c.name, c.school) { go(c.id) }
    LessonRow(c, s, go)
    Section("Ideas & passages")
    c.terms.filter { it.word != e.title }.forEach { Item(it.word, it.meaning) { go("term-" + it.word) } }
    c.thoughts.filter { it.id != e.id }.forEach { Item(it.text, c.name + " · paraphrase") { go(it.id) } }
    Sources(c)
}

@Composable fun Sources(c: Chapter) {
    Section("Source reading")
    Meta(c.work)
    SelectionContainer { Meta(c.url) }
    if (c.id == "mill") SelectionContainer { Meta("https://www.gutenberg.org/files/34901/34901-h/34901-h.htm") }
}

@Composable fun Reader(e: Entry, s: State, vm: Session, go: (String) -> Unit, start: Int? = null) {
    val c = e.c
    val key = "read:" + e.id
    var part by rememberSaveable(e.id) {
        mutableIntStateOf(
            (
                start ?: s.value(key).toIntOrNull()
                    ?.takeUnless { s.has("restart") } ?: 0
                ).coerceIn(c.blocks.indices)
        )
    }
    val finished = s.done(c)
    LaunchedEffect(part) { if (!finished) vm.set(key, part.toString()) }
    val text = c.blocks[part]
    LessonProgress(c, s, part)
    val mark = "mark:" + e.id + ":" + remember(text) { anchor(text) }
    val tint = washes[s.value(mark)]
    Box(if (tint == null) Modifier else Modifier.background(Color(tint).copy(alpha = if (ink == Color(0xff232320))0.75f else 0.16f))) {
        SelectionContainer { ReadingParagraph(text, s) }
    }
    if (part == c.blocks.lastIndex) {
        Section("Check your reasoning")
        Prose(c.check)
        Link("Answer privately") { go("new:" + c.check) }
        Meta("Try this today", accent)
        Prose(c.practice)
        if (!finished) {
            Primary("Complete lesson") { vm.set(key, "done") }
        } else {
            val path = s.book.chapters.filter { it.path == c.path }
            path.getOrNull(path.indexOf(c) + 1)?.let { Item("Next · " + it.title) { go("lesson-" + it.id) } } ?: Item("Return to path") { go(s.book.entries.first { it.title == c.path }.id) }
        }
    } else {
        Primary("Next passage →") { part++ }
    }
    if (part > 0) Link("Previous passage") { part-- }
    var highlighting by rememberSaveable { mutableStateOf(false) }
    Link(if (tint == null)"Highlight passage" else "Highlight · " + s.value(mark)) { highlighting = !highlighting }
    if (highlighting) {
        Choices(washes.keys.toList() + "Remove", s.value(mark)) {
            vm.set(mark, it.takeUnless { it == "Remove" })
            highlighting = false
        }
    }
    Link("Add a private note") { go("new:" + c.title + "\n" + text) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    Link("Reading preferences") { expanded = !expanded }
    if (expanded) ReadingControls(s, vm)
    c.terms.forEach { term ->
        var show by rememberSaveable { mutableStateOf(false) }
        Item(term.word, if (show)term.meaning else "Definition") { show = !show }
    }
    Sources(c)
}

@Suppress("FunctionNaming")
@Composable
private fun LessonProgress(c: Chapter, s: State, part: Int) {
    if (s.has("estimate")) {
        val minutes = remember(c) { c.blocks.estimatedMinutes() }
        Meta("About $minutes min")
    }
    if (!s.has("noProgress")) {
        val prefix = if (s.has("noHeadings")) "" else c.name + "   ·   "
        Meta(prefix + if (s.done(c)) "Completed" else "Part ${part + 1} of ${c.blocks.size}")
        Gap()
        LinearProgressIndicator(progress = { (part + 1f) / c.blocks.size }, modifier = Modifier.fillMaxWidth())
    }
    Gap()
}
