// UI dimensions, motion and color tokens are expressed directly at their call sites.
@file:Suppress("InvalidPackageDeclaration", "WildcardImport", "FunctionNaming", "MagicNumber")

package site.hellodeepak.telos

import android.app.ActivityManager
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
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val MAX_SETTINGS_CHARS = 32_768

@Composable internal fun PreferencesFiles(s: State, vm: Session) {
    val ctx = LocalContext.current
    var status by remember { mutableStateOf("") }
    var pending by remember { mutableStateOf<Map<String, String>?>(null) }
    val scope = rememberCoroutineScope()
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            scope.launch {
                status = withContext(Dispatchers.IO) {
                    runCatching {
                        val prefs = portableValues(s.map + ("theme" to s.theme))
                        requireNotNull(ctx.contentResolver.openOutputStream(uri)).bufferedWriter()
                            .use { it.write(Json.encodeToString(prefs)) }
                        "Preferences saved."
                    }.getOrDefault("Could not save this file.")
                }
            }
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                pending = withContext(Dispatchers.IO) {
                    runCatching {
                        ctx.readSettings(uri)
                    }.getOrNull()
                }
                if (pending == null) status = "Choose a valid Telos settings file."
            }
        }
    }
    Title("Portable preferences", 26)
    Prose(
        "Move appearance, reading, accessibility and tab styling between devices. This plain settings file " +
            "excludes personal information, history, security and journal data.",
        17
    )
    Link("Export preferences") { save.launch("Telos-settings.json") }
    Link("Import preferences") { load.launch(arrayOf("application/json", "application/octet-stream")) }
    pending?.let { map ->
        Confirm(
            "Replace your display, reading, navigation and accessibility preferences with this file?",
            { pending = null }
        ) {
            vm.runOp {
                importPreferences(map)
                withContext(Dispatchers.Main) { status = "Preferences applied." }
            }
            pending = null
        }
    }
    Meta(status)
}

@Composable internal fun DataControls(s: State, vm: Session, go: (String) -> Unit) {
    Item("Encrypted backup", "Export or restore journal, bookmarks and progress") { go("Backup") }
    Item("Portable preferences", "Import and export display settings") { go("Preferences") }
    Section("Local snapshots")
    Meta(
        "Keep the latest three encrypted copies on this device. They can include Trash and will be lost on " +
            "uninstall. Use a passphrase backup to move devices."
    )
    Choices(listOf("Off", "Daily", "Weekly"), s.value("localSchedule", "Off")) {
        vm.runOp { setBackupSchedule(it.takeUnless { it == "Off" }) }
    }
    var version by remember { mutableIntStateOf(0) }
    var status by remember { mutableStateOf("") }
    val files by produceState(emptyList<java.io.File>(), version, s.value("localSchedule")) {
        value = withContext(Dispatchers.IO) { vm.repo.snapshots() }
    }
    Link("Create local snapshot") {
        vm.runOp {
            takeSnapshot()
            withContext(Dispatchers.Main) {
                version++
                status = "Encrypted copy saved."
            }
        }
    }
    Meta(status)
    files.forEach { file ->
        val whenSaved = Instant.ofEpochMilli(file.nameWithoutExtension.toLong()).atZone(ZoneId.systemDefault())
        Text(whenSaved.format(DateTimeFormatter.ofPattern("dd MMM yyyy · HH:mm:ss")))
        ResetButton(
            "Merge missing records",
            "Restore missing entries, bookmarks and progress? Existing records stay intact."
        ) {
            vm.runOp {
                restore(openSnapshot(file), false)
                context.updateWidgets()
                withContext(Dispatchers.Main) { status = "Merge complete." }
            }
        }
        ResetButton("Delete local copy", "Permanently delete this encrypted snapshot?") {
            vm.runOp {
                check(file.delete())
                withContext(Dispatchers.Main) { version++ }
            }
        }
    }
    ResetActions(vm)
}

@Composable private fun ResetActions(vm: Session) {
    val ctx = LocalContext.current
    Section("Reset")
    ResetButton(
        "Reset all preferences",
        "Restore default preferences, including reminders, app lock and widgets? Saved content and journal " +
            "entries are preserved."
    ) {
        vm.runOp { resetPanel(null) }
    }
    ResetButton(
        "Delete all application data",
        "Erase all settings, books you downloaded, encrypted snapshots, saved content and journal entries from " +
            "this device? This cannot be undone. Files exported elsewhere stay there."
    ) {
        ctx.getSystemService(ActivityManager::class.java).clearApplicationUserData()
    }
}

private fun android.content.Context.readSettings(uri: android.net.Uri): Map<String, String> {
    val text = requireNotNull(contentResolver.openInputStream(uri)).bufferedReader().use { input ->
        buildString {
            val buffer = CharArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(length + count <= MAX_SETTINGS_CHARS)
                append(buffer, 0, count)
            }
        }
    }
    val map = Json.decodeFromString<Map<String, String>>(text)
    require(map.isNotEmpty() && portableValues(map) == map)
    return map
}
