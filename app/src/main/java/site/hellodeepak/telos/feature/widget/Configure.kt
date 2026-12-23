@file:Suppress("FunctionNaming", "MagicNumber")

package site.hellodeepak.telos

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import java.time.LocalTime
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Configure : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        if (AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider?.className != Wisdom::class.java.name) {
            finish()
            return
        }
        enableEdgeToEdge()
        lifecycleScope.launch {
            val theme = repo.dao.all().associate { it.id to it.value }.displayTheme(repo.theme.first(), LocalTime.now())
            setContent {
                Paper(theme) {
                    Box(Modifier.safeDrawingPadding()) {
                        WidgetEditor(id, { finish() }) {
                            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                            finish()
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun Widgets(vm: Session, go: (String) -> Unit) {
    Title("Home screen widgets")
    WithWidgetHome { home ->
        val pending = home.next
        if (home.copies.isEmpty()) {
            val example = WidgetCopy(0, pending?.style ?: Style(), previewSizes.getValue("Medium"), 1)
            WidgetPreview(example, home, rememberContent(example.style), Modifier.fillMaxWidth(), false)
            Gap()
            Primary("Design a new widget") { go("widget:0") }
        } else {
            Meta("Tap your widget to edit it. Save updates that copy on your home screen.")
            home.copies.forEach { copy ->
                key(copy.id) { WidgetEntry(copy, home) { go("widget:${copy.id}") } }
            }
            Link("Design a new widget") { go("widget:0") }
        }
        if (pending != null) {
            Gap(12)
            Meta("Design ready for $PLACEMENT_MINUTES minutes. Add Telos from your home screen’s Widgets menu.")
            Link("Cancel pending design") { vm.runOp { cancelPlacement(pending.token) } }
        } else if (!home.canPin) {
            Meta("To add a widget, long press your home screen and choose Widgets → Telos.")
        }
        if (home.copies.isNotEmpty()) {
            Gap()
            ResetButton("Reset all widgets", "Reset all installed widget layouts and schedules?") {
                vm.runOp { resetPanel(panels.first { it.id == "widgets" }) }
            }
        }
    }
}

@Composable
private fun WidgetEntry(copy: WidgetCopy, home: WidgetHome, edit: () -> Unit) {
    val style = copy.style
    val size = copy.size
    Column(Modifier.fillMaxWidth().clickable(onClickLabel = "Edit widget", onClick = edit).padding(vertical = 14.dp)) {
        WidgetPreview(copy, home, rememberContent(style), Modifier.fillMaxWidth().heightIn(max = 184.dp), false)
        Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${style.filter} · ${style.theme}", color = ink, fontFamily = serif, fontSize = 19.sp)
                Text(
                    "${size.format} · ${size.width} × ${size.height} dp",
                    fontSize = 13.sp,
                    color = quiet,
                    fontFamily = sans
                )
            }
            Text("Edit widget  ›", fontFamily = sans, color = accent, modifier = Modifier.padding(start = 10.dp))
        }
    }
}

// JSON is only used at the saved-state boundary, never on the slider's hot path.
@Stable
internal class WidgetDraft(val initial: Style, current: Style = initial) {
    var style by mutableStateOf(current)
        private set
    var busy by mutableStateOf(false)
    var message by mutableStateOf("")
    val dirty get() = style != initial

    fun change(next: Style) {
        if (!busy) {
            style = next
            message = ""
        }
    }

    companion object {
        val saver = listSaver<WidgetDraft, String>(
            save = { listOf(Json.encodeToString(it.initial), Json.encodeToString(it.style)) },
            restore = { WidgetDraft(Json.decodeFromString(it[0]), Json.decodeFromString(it[1])) }
        )
    }
}

@Composable
fun WidgetEditor(id: Int, cancel: (() -> Unit)? = null, back: () -> Unit) {
    val exit = cancel ?: back
    WithWidgetHome { home ->
        val installed = home.copies.find { it.id == id }
        if (id > 0 && installed == null) {
            Column(Modifier.padding(22.dp)) {
                Link("‹  Back", exit)
                Title("Widget removed")
                Meta("Choose another widget or add a new one from your home screen.")
            }
            return@WithWidgetHome
        }
        val copy = installed ?: WidgetCopy(0, home.next?.style ?: Style(), previewSizes.getValue("Medium"), 1)
        EditorSession(copy, home, exit, back)
    }
}

@Composable
private fun EditorSession(copy: WidgetCopy, home: WidgetHome, exit: () -> Unit, back: () -> Unit) {
    val id = copy.id
    val draft = rememberSaveable(id, saver = WidgetDraft.saver) { WidgetDraft(copy.style) }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    var discard by rememberSaveable { mutableStateOf(false) }
    var chooseTarget by rememberSaveable { mutableStateOf(false) }
    var token by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(token) {
        if (token.isNotEmpty()) {
            pinnedDesigns.first { it == token }
            back()
        }
    }
    fun leave() {
        if (draft.busy) return
        if (draft.dirty && id > 0) discard = true else exit()
    }
    BackHandler { leave() }
    if (discard) {
        AlertDialog(
            onDismissRequest = { discard = false },
            title = { Text("Discard changes?", fontFamily = serif) },
            text = { Text("Your home screen will keep the last saved design.") },
            confirmButton = { Link("Discard", exit) },
            dismissButton = { Link("Keep editing") { discard = false } }
        )
    }
    fun save(target: Int, all: Boolean) {
        if (draft.busy) return
        token = if (target == 0) newPinToken() else ""
        scope.launch { if (draft.submit(ctx, target, home, token, all)) back() }
    }
    if (chooseTarget) {
        DesignDestination(home, { chooseTarget = false }) { target ->
            chooseTarget = false
            save(target, false)
        }
    }
    EditorLayout(copy, home, draft, ::leave) { all ->
        if (id == 0 && home.copies.isNotEmpty()) chooseTarget = true else save(id, all)
    }
}

@Composable
internal fun DesignDestination(home: WidgetHome, dismiss: () -> Unit, select: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = dismiss,
        title = { Text("Where should this design go?", fontFamily = serif) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Meta("Update one widget with this design and its settings, or add a separate copy.")
                home.copies.forEachIndexed { index, copy ->
                    val style = copy.style
                    val label = if (home.copies.size == 1) "Update home widget" else "Update widget ${index + 1}"
                    val detail = "${style.filter} · ${style.theme} · ${copy.size.format}"
                    Item(label, detail) { select(copy.id) }
                }
                Link("Add another widget") { select(0) }
            }
        },
        confirmButton = { Link("Cancel", dismiss) }
    )
}

private suspend fun WidgetDraft.submit(
    ctx: android.content.Context,
    id: Int,
    home: WidgetHome,
    token: String,
    all: Boolean
): Boolean {
    busy = true
    try {
        if (id > 0) {
            ctx.repo.saveWidget(id, style, all)
            return true
        }
        ctx.repo.prepareWidget(style, token)
        message = "Saved for $PLACEMENT_MINUTES minutes. Add Telos from your home screen if no prompt appears."
        if (home.canPin) ctx.pinWidget(style, home, token)
    } catch (e: CancellationException) {
        throw e
    } catch (_: WidgetRemoved) {
        message = "This widget has been removed from your home screen."
    } catch (_: Exception) {
        message = "Couldn’t update the home screen. Please try again."
    } finally {
        busy = false
    }
    return false
}

@Composable
private fun EditorLayout(
    copy: WidgetCopy,
    home: WidgetHome,
    draft: WidgetDraft,
    leave: () -> Unit,
    submit: (Boolean) -> Unit
) {
    var format by rememberSaveable(copy.id) { mutableStateOf<String?>(null) }
    val size = format?.let { previewSizes[it] } ?: copy.size
    val sample = copy.copy(style = draft.style, size = size)
    val content = rememberContent(draft.style)
    val preview: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
            WidgetPreview(sample, home, content, Modifier.fillMaxWidth().weight(1f, fill = false))
            SizeMenu(copy, size) { format = it }
        }
    }
    val controls: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            WidgetControls(sample, home, draft, content) { submit(true) }
        }
    }
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        EditorBar(copy.id, home, draft.busy, leave) { submit(false) }
        if (draft.message.isNotEmpty()) {
            Text(draft.message, Modifier.padding(horizontal = 18.dp), fontFamily = sans, color = accent)
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            if (maxWidth > 570.dp && maxWidth > maxHeight) {
                Row(Modifier.fillMaxSize()) {
                    preview(Modifier.weight(.46f).padding(horizontal = 16.dp))
                    controls(Modifier.weight(.54f))
                }
            } else {
                val previewHeight = maxHeight * .43f
                Column(Modifier.widthIn(max = 620.dp).fillMaxSize()) {
                    preview(Modifier.heightIn(max = previewHeight).padding(horizontal = 18.dp))
                    controls(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun EditorBar(id: Int, home: WidgetHome, busy: Boolean, back: () -> Unit, save: () -> Unit) {
    val density = LocalDensity.current
    val large = density.fontScale > 1.15f || LocalWindowInfo.current.containerSize.width < 360 * density.density
    Row(
        Modifier.widthIn(max = 850.dp).fillMaxWidth().padding(horizontal = 14.dp, vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Link("‹  Back", back)
        if (!large) {
            val title = if (id == 0) "New widget" else "Edit widget"
            Text(title, Modifier.semantics { heading() }, fontFamily = serif, fontSize = 20.sp)
        }
        Button(
            onClick = save,
            enabled = !busy,
            modifier = Modifier.heightIn(min = targetHeight(48)),
            shape = CircleShape,
            colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = MaterialTheme.colorScheme.surface)
        ) {
            val label = when {
                busy -> "…"
                id == 0 && home.copies.isEmpty() && home.canPin -> "Add"
                else -> "Save"
            }
            Text(label, fontFamily = sans, fontSize = 15.sp)
        }
    }
}

@Composable
private fun SizeMenu(copy: WidgetCopy, size: WidgetSize, choose: (String?) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    val onHome = copy.id > 0 && copy.size == size
    val hint = if (onHome) "Home size" else "Preview"
    Box {
        Link("$hint · ${size.format}  ▾") { expanded = true }
        DropdownMenu(expanded, { expanded = false }) {
            if (copy.id > 0) {
                DropdownMenuItem(
                    text = { Text("Home size · ${copy.size.width} × ${copy.size.height} dp", color = accent) },
                    onClick = {
                        expanded = false
                        choose(null)
                    }
                )
            }
            previewSizes.forEach { (name, dimensions) ->
                DropdownMenuItem(
                    text = { Text(name, color = if (size == dimensions) accent else ink, fontFamily = sans) },
                    onClick = {
                        expanded = false
                        choose(name)
                    }
                )
            }
            Text("Resize on your home screen.", Modifier.padding(16.dp), color = quiet, fontSize = 13.sp)
        }
    }
}
