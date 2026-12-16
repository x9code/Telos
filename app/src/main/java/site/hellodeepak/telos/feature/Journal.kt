package site.hellodeepak.telos

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

fun Long.date() = Instant.ofEpochMilli(this).atZone(ZoneId.systemDefault()).toLocalDate().toString()

@Composable fun Confirm(title: String, cancel: () -> Unit, yes: () -> Unit) {
    AlertDialog(onDismissRequest = cancel, title = { Text(title, fontFamily = serif) }, confirmButton = { Link("Confirm", yes) }, dismissButton = { Link("Cancel", cancel) })
}

@Suppress("FunctionNaming") // Compose screen
@Composable
fun Journal(s: State, vm: Session, go: (String) -> Unit, initial: String = "Journal") {
    Title("Journal")
    Meta("Private on this device", accent)
    Gap()
    Primary("New entry") { go("new:") }
    Item("Today’s reflection", s.today.question) { go("new:" + s.today.question) }
    JournalTools(s, go)
    Gap(16)
    var folder by rememberSaveable { mutableStateOf(initial) }
    var query by remember { mutableStateOf("") }
    Choices(listOf("Journal", "Archive", "Trash"), folder) { folder = it }
    Field("Find words, tags or YYYY-MM-DD", query) { query = it }
    val notes = s.notes.filter { it.folder == folder && listOf(it.title, it.text, it.prompt, it.tags, it.created.date()).any { v -> v.contains(query, true) } }.sortedByDescending { it.pinned }
    if (notes.isEmpty()) {
        Gap()
        Meta(if (query.isBlank())"No entries here yet." else "No matching entries.")
    }
    notes.forEach { note ->
        Item(
            note.title.ifBlank { note.text.take(68).ifBlank { note.prompt.take(68) } },
            (if (note.pinned)"Pinned · " else "") + note.dateLabel(s) + "  " + note.tags + "  " +
                note.mood
        ) { go("edit:" + note.id) }
    }
    if (notes.isNotEmpty()) Link("Encrypted backup") { go("Backup") }
}

@Composable fun Editor(id: String, s: State, vm: Session, go: (String) -> Unit) {
    val draft = vm.drafts[id]
    val entry = s.notes.find { it.id == id }
    val n = draft ?: entry
    if (n == null) {
        Meta("This entry is no longer available.")
        return
    }
    DisposableEffect(id) { onDispose { vm.flush(id) } }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_PAUSE) { vm.flush(id) }
    fun update(v: Note) {
        vm.scheduleEdit(v)
    }
    Meta(
        n.dateLabel(s) + "   ·   " + when {
            draft != null && draft == entry -> "Saved"
            draft != null && entry == null && n.text.isEmpty() && n.title.isEmpty() -> "New"
            draft != null -> if (s.pref("autosave") == "Manual") "Unsaved" else "Saving…"
            else -> "Saved on device"
        }
    )
    Gap(16)
    if (n.prompt.isNotBlank()) Prose(n.prompt, 21)
    if (n.folder != "Trash") {
        Field("Title (optional)", n.title) { update(n.copy(title = it)) }
        Field("Your thoughts", n.text, 8) { update(n.copy(text = it)) }
        Meta("${n.text.split(Regex("\\s+")).count { it.isNotBlank() }} words")
        Field("Tags", n.tags) { update(n.copy(tags = it)) }
        if (s.has("mood")) {
            Choices(listOf("Calm", "Happy", "Uneasy", "Sad", "Angry"), n.mood) {
                update(n.copy(mood = if (it == n.mood) "" else it))
            }
        }
        if (draft != null && s.pref("autosave") == "Manual") Primary("Save entry") { vm.edit(n) }
        Gap()
    } else {
        Title(n.title)
        Prose(n.text)
    }
    if (entry != null && draft == null) NoteActions(n, vm, go)
}

@Suppress("FunctionNaming")
@Composable
private fun NoteActions(n: Note, vm: Session, go: (String) -> Unit) {
    var confirm by remember { mutableStateOf(false) }
    Primary("Done") { go("back") }
    if (n.folder != "Trash") {
        Link(if (n.pinned)"Unpin" else "Pin entry") { vm.edit(n.copy(pinned = !n.pinned)) }
        Link(if (n.folder == "Journal")"Archive" else "Move to journal") {
            vm.edit(n.copy(folder = if (n.folder == "Journal")"Archive" else "Journal"))
            go("back")
        }
        Link("Encrypted backup") { go("Backup") }
    } else {
        Link("Restore") {
            vm.edit(n.copy(folder = "Journal"))
            go("back")
        }
    }
    Link(if (n.folder == "Trash")"Delete permanently" else "Move to trash") { confirm = true }
    if (confirm) {
        Confirm(if (n.folder == "Trash")"Delete forever? This cannot be undone." else "Move entry to trash?", { confirm = false }) {
            if (n.folder == "Trash")vm.runOp { dao.erase(n.id) } else vm.edit(n.copy(folder = "Trash"))
            confirm = false
            go("back")
        }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun JournalTools(s: State, go: (String) -> Unit) {
    var tools by rememberSaveable { mutableStateOf("") }
    Choices(listOf("Templates", "Question myself", "My philosophy"), tools) { tools = if (tools == it)"" else it }
    when (tools) {
        "Templates" -> s.book.templates.forEach { (key, prompt) -> Item(key, prompt) { go("new:" + prompt) } }
        "Question myself" -> {
            Prose("What sort of belief would you like to examine?")
            listOf("A prediction" to "What evidence would make the opposite outcome likely?", "A judgment" to "Would you judge a friend by the same standard?", "An obligation" to "Who would be harmed if you said no?").forEach { (label, q) ->
                Item(label) { go("new:What do I believe?\n\n$q\n\nHow would I restate my belief now?") }
            }
        }
        "My philosophy" -> {
            Meta("Each revision stays in your journal.")
            listOf("What I value", "What I believe", "What I am uncertain about", "What gives my life meaning", "How I want to treat others", "How I respond to difficulties", "What success means to me", "What I want to remember", "Principles I want to live by", "Beliefs I have changed").forEach { title ->
                val prefix = "My philosophy · $title"
                val past = s.notes.filter { it.prompt == prefix && it.folder != "Trash" }
                Item(title, "${past.size} revisions · Write a new version") { go("new:" + prefix) }
                past.forEach { Item(it.updated.date(), it.text.take(65)) { go("edit:" + it.id) } }
            }
        }
    }
}
