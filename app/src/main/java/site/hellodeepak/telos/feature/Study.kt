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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*

@Composable fun WithStudy(content: @Composable (StudyIndex) -> Unit) {
    val repo = LocalContext.current.repo
    var attempt by remember { mutableIntStateOf(0) }
    val result by produceState<Result<StudyIndex>?>(null, attempt) {
        value = withContext(Dispatchers.IO) { runCatching { repo.study } }
    }
    val index = result?.getOrNull()
    when {
        index != null -> content(index)
        result == null -> Meta("Opening courses…")
        else -> Link("Courses unavailable · Retry") { attempt++ }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyShelf(s: State, go: (String) -> Unit) {
    Gap(8)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(accent.copy(alpha = .085f)).clickable { go("study:home") }.padding(18.dp)) {
        Meta("PHILOSOPHY COURSES    →", accent)
        Gap(8)
        Title("From logic to the good life", 24)
        Gap(6)
        Meta("14 courses  ·  69 readings  ·  Offline")
    }
    val last = s.rows.firstOrNull { it.id.startsWith("study:") && it.value != "done" }
    if (last != null && !s.has("noResume")) {
        WithStudy { index ->
            index.units[last.id.substringAfter(":")]?.let { Item("Continue · " + it.title, "Course reading") { go(it.key) } }
        }
    }
    FlowRow {
        Link("Thinkers") { go("study:people") }
        Link("Glossary") { go("study:terms") }
        Link("Recall cards") { go("study:cards") }
    }
    Gap(10)
}

@Composable fun StudySearch(q: String, saved: Boolean, go: (String) -> Unit) {
    if (q.isBlank()) {
        Item(if (saved)"Saved course readings" else "Philosophy courses", if (saved)"" else "Browse topics, concepts and debates") {
            go(if (saved)"study:saved" else "study:home")
        }
    } else {
        WithStudy { index ->
            val results by produceState<List<Hit>>(emptyList(), q) {
                value = emptyList()
                delay(160)
                value = withContext(Dispatchers.Default) { index.search(q) }
            }
            val hits = if (saved) emptyList() else results
            val names = if (saved) emptyList() else index.thinkers.filter { q.normal() in it.name.normal() }
            if (names.isNotEmpty()) Link("Thinker index · " + names.size) { go("study:people:" + q.take(180)) }
            if (hits.isNotEmpty()) Item("Search courses · " + hits.size, hits.first().unit.title) { go("study:find:" + q.take(180)) }
            if (saved) Link("Search saved readings") { go("study:saved:" + q.take(180)) }
        }
    }
}

@Composable fun StudyPage(page: String, s: State, vm: Session, go: (String) -> Unit) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        Column(Modifier.widthIn(max = 690.dp).fillMaxSize().padding(horizontal = if (LocalReading.current) s.number("margins").dp else 22.dp)) {
            val key = page.substringAfter(":").substringBefore(":")
            val arg = page.substringAfter(":").substringAfter(":", "")
            WithStudy { index ->
                val unit = index.units[key]
                if (unit != null) {
                    StudyReader(unit, arg.toIntOrNull(), index, s, vm, go)
                } else {
                    Link("‹  Back") { go("back") }
                    when (key) {
                        "people" -> People(index, arg, go)
                        "cards" -> Recall(index, s, vm, go)
                        "credits" -> Sources(index)
                        "course" -> CourseList(index, arg.toInt(), s, go)
                        else -> StudyBrowse(index, key, arg, s, go)
                    }
                }
            }
        }
    }
}

@Composable fun Sources(index: StudyIndex) {
    LazyColumn(contentPadding = pagePadding()) {
        item {
            Title("Sources & licences")
            Prose("Adapted for Telos from three open textbooks. Text has been reformatted and abridged for offline reading. Illustrations, embedded resources and some activities are omitted. Tables appear as rows. Some diagrams are described in words. For missing illustrations and cross-references, consult the source.")
            Gap()
            Meta("Questions labelled “Telos reflection” and companion reading choices are original editorial additions. Each textbook presents its authors’ interpretations.")
        }
        items(index.data.credits) { c ->
            Section(c.title)
            Prose(c.by, 17)
            SelectionContainer { Meta(c.source) }
            Gap()
            Meta("Creative Commons Attribution 4.0 International")
            SelectionContainer { Meta("https://creativecommons.org/licenses/by/4.0/") }
            Gap(28)
        }
    }
}

@Composable fun CourseList(index: StudyIndex, course: Int, s: State, go: (String) -> Unit) {
    val lessons = index.data.units.filter { it.course == course }
    LazyColumn(contentPadding = pagePadding()) {
        item {
            Meta("COURSE " + (course + 1), accent)
            Title(index.data.courses[course].title, 28)
            Gap()
        }
        items(lessons) { u -> ReadingLink(u, s, go) }
        item { Link("Sources & licences") { go("study:credits") } }
    }
}

@Composable fun ReadingLink(u: StudyText, s: State, go: (String) -> Unit) {
    val status = when (s.value(u.key)) {
        "done" -> "Complete"
        "" -> "About " + u.minutes + " min"
        else -> "In progress"
    }
    Item(u.title, u.author + "  ·  " + status) { go(u.key) }
}

@Composable fun StudyBrowse(index: StudyIndex, mode: String, initial: String, s: State, go: (String) -> Unit) {
    val saved = mode == "saved"
    var terms by rememberSaveable { mutableStateOf(mode == "terms") }
    var q by rememberSaveable { mutableStateOf(initial) }
    val state = rememberLazyListState()
    val hits by produceState<List<Hit>>(emptyList(), q, terms) {
        value = emptyList()
        if (!terms && q.isNotBlank()) {
            delay(130)
            value = withContext(Dispatchers.Default) { index.search(q) }
        }
    }
    val concepts = remember(q, terms) {
        val word = q.normal()
        if (!terms || word.isBlank()) index.terms else index.terms.filter { word in it.name.normal() || word in it.definition.normal() }.sortedByDescending { word in it.name.normal() }
    }
    val scope = rememberCoroutineScope()
    fun top() {
        scope.launch { state.scrollToItem(0) }
    }
    LazyColumn(state = state, contentPadding = pagePadding(bottom = 38.dp)) {
        item {
            Title(
                if (saved) {
                    "Saved readings"
                } else if (terms) {
                    "Glossary"
                } else {
                    "Philosophy courses"
                },
                28
            )
            if (!saved) {
                Choices(listOf("Courses", "Glossary", "Recall"), if (terms)"Glossary" else "Courses") {
                    if (it == "Recall") {
                        go("study:cards")
                    } else {
                        terms = it == "Glossary"
                        top()
                    }
                }
            }
            if (!saved && !terms) Link("Browse thinkers") { go("study:people") }
            Field(if (terms)"Term or definition" else "Topic, thinker or phrase", q) {
                q = it
                top()
            }
            if (q.isNotEmpty()) {
                Link("Clear search") {
                    q = ""
                    top()
                }
            }
            if (terms) Meta("${concepts.size} entries  ·  OpenStax, CC BY 4.0")
            Link("Sources & licences") { go("study:credits") }
        }
        studyResults(if (terms) concepts else null, q, hits, saved, index, s, go)
    }
}

private fun LazyListScope.studyResults(concepts: List<Concept>?, q: String, hits: List<Hit>, saved: Boolean, index: StudyIndex, s: State, go: (String) -> Unit) {
    when {
        concepts != null -> items(concepts) { ConceptRow(it, go) }
        q.isNotBlank() -> {
            val matching = hits.filter { !saved || s.has(it.unit.saved) }
            item { Meta("${matching.size} readings") }
            items(matching) { hit -> Item(hit.unit.title, hit.sample) { go(hit.unit.key + ":" + hit.paragraph) } }
        }
        saved -> {
            val list = index.data.units.filter { s.has(it.saved) }
            if (list.isEmpty()) item { Meta("Save a course reading to find it here.") }
            items(list) { ReadingLink(it, s, go) }
        }
        else -> itemsIndexed(index.data.courses) { i, c ->
            val group = index.data.units.filter { it.course == i }
            val count = group.count { s.value(it.key) == "done" }
            if (i == 0 || i == 12) Meta(if (i == 0)"FOUNDATIONS" else "DEEPER STUDY", accent)
            Item(c.title, "${i + 1}   ·   $count of ${group.size} complete") { go("study:course:$i") }
            if (i == 11) Gap(24)
        }
    }
}

@Composable fun People(index: StudyIndex, initial: String, go: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf(initial) }
    val people = remember(query) {
        val q = query.normal()
        index.thinkers.filter { q in (it.name + it.question + index.units.getValue(it.lesson).title).normal() }
    }
    LazyColumn(contentPadding = pagePadding(bottom = 28.dp)) {
        item {
            Title("Thinker index", 28)
            Meta("Follow a question into a course passage. These are Telos prompts, not quotations.")
            Field("Name or idea", query) { query = it }
            Meta("${people.size} thinkers", accent)
        }
        items(people) { p ->
            Item(p.name, p.question) { go(index.locate(p)) }
        }
    }
}
