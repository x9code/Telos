package site.hellodeepak.telos

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color

fun anchor(text: String) = java.security.MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
val washes = mapOf("Sage" to 0xffdde5d8, "Sand" to 0xffefe1bd, "Lavender" to 0xffe6e0ec, "Sky" to 0xffdae9f2, "Rose" to 0xffeddbdf)
fun State.collections() = rows.filter { it.id.startsWith("group:") }.map { it.value }.distinct()

@Composable fun Collect(s: State, vm: Session, e: Entry) {
    var show by rememberSaveable { mutableStateOf(false) }
    Link(if (show)"Close collections" else "Add to collection") { show = !show }
    if (show) {
        var title by remember { mutableStateOf("") }
        Field("Collection name", title) { title = it.take(60) }
        fun add(name: String) {
            vm.set("group:" + anchor(name) + ":" + e.id, name)
            vm.set("save" + e.id)
            show = false
        }
        if (title.isNotBlank()) Link("Save in " + title.trim()) { add(title.trim()) }
        s.collections().forEach { name ->
            val key = "group:" + anchor(name) + ":" + e.id
            SwitchRow(name, s.has(key)) { if (it)add(name) else vm.set(key, null) }
        }
        Meta("Collection names are stored with reading preferences. Use Journal for private notes.")
    }
}

@Composable fun LibraryExtras(s: State, vm: Session, go: (String) -> Unit) {
    val marks = s.rows.filter { it.id.startsWith("mark:") }
    val groups = s.collections()
    var open by rememberSaveable { mutableStateOf("") }
    if (groups.isNotEmpty()) {
        Meta("Collections")
        Choices(groups, open) { open = if (open == it)"" else it }
        if (open in groups) {
            s.rows.filter { it.id.startsWith("group:") && it.value == open }.forEach { r ->
                s.book.entry(r.id.substringAfter(":").substringAfter(":"))?.let { e ->
                    Item(e.title, e.type) { go(e.id) }
                    Link("Remove from collection") { vm.set(r.id, null) }
                }
            }
        }
    }
    if (marks.isNotEmpty()) {
        Section("Highlights")
        marks.forEach { r ->
            val id = r.id.split(":")[1]
            val e = s.book.entry(id)
            val part = e?.c?.blocks?.indexOfFirst { anchor(it) == r.id.substringAfterLast(":") } ?: -1
            if (e != null && part >= 0) {
                Item(e.c.blocks[part], e.title + " · " + r.value) { go("passage:" + id + ":" + part) }
            } else {
                Link("Remove highlight from an earlier edition") { vm.set(r.id, null) }
            }
        }
    }
    val notes = s.notes.filter { n -> n.folder == "Journal" && s.book.chapters.any { n.prompt.startsWith(it.title + "\n") } }
    if (notes.isNotEmpty()) {
        Section("Reading notes")
        notes.forEach { n -> Item(n.prompt.substringBefore("\n"), n.updated.date()) { go("edit:" + n.id) } }
    }
}
