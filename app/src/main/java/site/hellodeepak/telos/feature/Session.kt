package site.hellodeepak.telos

import androidx.lifecycle.*
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.*
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.*
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.*

data class State(val book: Book, val today: Thought, val rows: List<Record>, val notes: List<Note>, val theme: String, val now: ZonedDateTime) {
    val map = rows.associate { it.id to it.value }
    fun value(key: String, fallback: String = "") = map[key] ?: fallback
    fun has(key: String) = key in map
    fun done(c: Chapter) = map["read:lesson-" + c.id] == "done"
    fun resume() = rows.firstNotNullOfOrNull {
        if (it.id.startsWith("read:") && it.value != "done") book.entry(it.id.substringAfter(":")) else null
    }
}

@HiltViewModel class Session @Inject constructor(val repo: Repository) : ViewModel() {
    val error = MutableStateFlow<String?>(null)
    val clock = MutableStateFlow(ZonedDateTime.now())
    val state = MutableStateFlow<State?>(null)
    val drafts = mutableStateMap()
    val transferPassword = androidx.compose.runtime.mutableStateOf("")
    private fun mutableStateMap() = androidx.compose.runtime.mutableStateMapOf<String, Note>()
    private val writes = Channel<suspend () -> Unit>(Channel.UNLIMITED)
    init {
        repo.scope.launch {
            for (op in writes) {
                try {
                    op()
                } catch (e: Exception) {
                    error.value = "Could not save. Keep this screen open and check device storage."
                }
            }
        }
        load()
    }
    fun load() {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val book = repo.book.await()
                val diary = repo.dao.diary().map { list ->
                    list.mapNotNull {
                        runCatching { repo.vault.open(it) }.getOrElse {
                            error.value = "Some entries could not be unlocked. Their encrypted data is preserved."
                            null
                        }
                    }
                }
                combine(repo.dao.watch(), diary, repo.theme, clock) { rows, notes, theme, now ->
                    val visible = rows.map { row ->
                        if (row.id != "defaultTags") {
                            row
                        } else {
                            row.copy(
                                value = runCatching {
                                    repo.vault.open(
                                        Diary(
                                            row.id,
                                            row.value,
                                            row.stamp
                                        )
                                    ).tags
                                }.getOrDefault("")
                            )
                        }
                    }
                    State(book, repo.daily(now = now), visible, notes, theme, now)
                }.collect { loaded ->
                    withContext(Dispatchers.Main) {
                        state.value = loaded
                        // Keep the editor on its latest draft until Room has emitted exactly that version.
                        loaded.notes.forEach { saved ->
                            if (drafts[saved.id] == saved) drafts.remove(saved.id)
                        }
                    }
                }
            } catch (e: Exception) {
                if (e !is CancellationException) error.value = "Could not load the local library. Check storage and try again."
            }
        }
    }
    fun runOp(op: suspend Repository.() -> Unit) {
        writes.trySend { repo.op() }
    }
    fun set(key: String, value: String? = "yes") = runOp {
        val tracking = key.historyKey()
        if (tracking && value != null && historyPaused()) return@runOp
        when {
            value == null -> dao.remove(key)
            key == "defaultTags" -> dao.put(Record(key, vault.seal(Note(key, tags = value)).sealedText))
            else -> dao.put(Record(key, value))
        }
        if (key in panels.first { it.id == "alerts" }.resetKeys) reminders(context)
        if (key == "retention") pruneTrash()
        if (key in listOf(
                "refresh",
                "passage",
                "avoid",
                "dailyPool",
                "favorites",
                "schools",
                "interests",
                "dusk", "dawn", "schedule", "nightTheme", "opaque", "contrast"
            )
        ) {
            context.updateWidgets()
        }
        if (key.startsWith("read:")) context.updateWidgets()
    }
    fun toggle(key: String) = runOp {
        toggle(key)
        if (key.startsWith("save")) context.updateWidgets()
    }
    private val pending = mutableMapOf<String, Job>()
    fun scheduleEdit(n: Note) {
        val mode = state.value?.pref("autosave") ?: "Immediate"
        pending.remove(n.id)?.cancel()
        drafts[n.id] = n
        if (mode == "Manual") return
        val seconds = mode.substringBefore(" ").toLongOrNull()
        if (seconds == null) {
            edit(n)
        } else {
            pending[n.id] = viewModelScope.launch {
                delay(Duration.ofSeconds(seconds).toMillis())
                flush(n.id)
            }
        }
    }
    fun flush(id: String) {
        if (pending.remove(id) != null) drafts[id]?.let(::edit)
    }
    fun edit(n: Note) {
        pending.remove(n.id)?.cancel()
        val latest = n.copy(updated = System.currentTimeMillis())
        drafts[n.id] = latest
        runOp {
            if (withContext(Dispatchers.Main) { drafts[n.id] == latest }) {
                dao.save(vault.seal(latest))
            }
        }
    }
    fun fresh(prompt: String): String {
        val prefs = state.value
        val template = prefs?.book?.templates?.get(prefs.value("template")).orEmpty()
        val n = Note(
            UUID.randomUUID().toString(),
            prompt = prompt.ifEmpty { template },
            tags = prefs?.value("defaultTags").orEmpty()
        )
        drafts[n.id] = n
        return n.id
    }
    override fun onCleared() {
        writes.close()
    }
}

private suspend fun Repository.historyPaused() = dao.read("noTrack") != null || dao.read("noHistory") != null
