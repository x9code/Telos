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
                    State(book, repo.daily(now = now), rows, notes, theme, now)
                }.collect { state.value = it }
            } catch (e: Exception) {
                if (e !is CancellationException) error.value = "Could not load the local library. Check storage and try again."
            }
        }
    }
    fun runOp(op: suspend Repository.() -> Unit) {
        writes.trySend { repo.op() }
    }
    fun set(key: String, value: String? = "yes") = runOp {
        if (value == null) dao.remove(key) else dao.put(Record(key, value))
        if (key == "reminder") reminders(context)
        if (key.startsWith("read:")) context.updateWidgets()
    }
    fun toggle(key: String) = runOp {
        toggle(key)
        if (key.startsWith("save")) context.updateWidgets()
    }
    fun edit(n: Note) {
        val latest = n.copy(updated = System.currentTimeMillis())
        drafts[n.id] = latest
        runOp {
            if (withContext(Dispatchers.Main) { drafts[n.id] == latest }) {
                dao.save(vault.seal(latest))
                withContext(Dispatchers.Main) { if (drafts[n.id] == latest) drafts.remove(n.id) }
            }
        }
    }
    fun fresh(prompt: String): String {
        val n = Note(UUID.randomUUID().toString(), prompt = prompt)
        drafts[n.id] = n
        return n.id
    }
    override fun onCleared() {
        writes.close()
    }
}
