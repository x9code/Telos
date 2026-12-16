package site.hellodeepak.telos

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable fun BackupScreen(s: State, vm: Session) {
    val ctx = LocalContext.current
    val repo = vm.repo
    val scope = rememberCoroutineScope()
    var password by vm.transferPassword
    var picking by rememberSaveable { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { if (!picking) password = "" } }
    var preview by remember { mutableStateOf<Archive?>(null) }
    var warning by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun work(action: suspend () -> String) {
        if (busy)return
        busy = true
        status = "Working…"
        scope.launch {
            try {
                status = action()
            } catch (e: Exception) {
                status = "Operation failed. Check storage, file version and passphrase."
            } finally {
                busy = false
                password = ""
            }
        }
    }
    var selected by remember { mutableStateOf(backupSections) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        picking = false
        if (uri != null) {
            work {
                val pass = password
                withContext(Dispatchers.IO) {
                    val copy = repo.archive().subset(selected)
                    val bytes = Backup.encode(copy, pass).toByteArray()
                    require(bytes.size <= 24 * 1024 * 1024)
                    requireNotNull(ctx.contentResolver.openOutputStream(uri)).use { it.write(bytes) }
                    "Encrypted backup saved · ${copy.entries.size} entries."
                }
            }
        }
    }
    val load = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        picking = false
        if (uri != null) {
            work {
                val pass = password
                preview = withContext(Dispatchers.IO) {
                    val text = requireNotNull(ctx.contentResolver.openInputStream(uri)).bufferedReader().use { input ->
                        val buffer = CharArray(8192)
                        buildString {
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                require(length + n <= 24 * 1024 * 1024)
                                append(buffer, 0, n)
                            }
                        }
                    }
                    Backup.decode(text, pass)
                }
                "Integrity verified. Review before restoring."
            }
        }
    }
    fun restore(replace: Boolean) = work {
        val data = requireNotNull(preview).subset(selected)
        check(!replace || selected.size == backupSections.size)
        withContext(Dispatchers.IO) { repo.restore(data, replace) }
        preview = null
        vm.runOp { context.updateWidgets() }
        "Restored. Open Journal or Library to review."
    }
    Title("Encrypted backup")
    Prose(
        "Choose what to include when exporting or restoring. Journal includes Trash. Bookmarks include " +
            "collections and highlights."
    )
    Choices(backupSections, selected.joinToString("|")) { part ->
        val next = if (part in selected) selected - part else selected + part
        if (next.isNotEmpty() && !busy) selected = next
    }
    Meta("Use at least 12 characters. A lost passphrase cannot be recovered. Files up to 24 MiB.")
    Gap()
    OutlinedTextField(password, { password = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Passphrase") }, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password), enabled = !busy)
    if (!busy && password.length >= 12) {
        Link("Create encrypted file") {
            preview = null
            picking = true
            save.launch("Telos-" + LocalDate.now() + ".json")
        }
        Link("Open backup") {
            preview = null
            picking = true
            load.launch(arrayOf("application/json", "application/octet-stream"))
        }
    }
    Gap()
    Meta(status)
    preview?.let { data ->
        Section(data.created.date())
        val ids = s.notes.map { it.id }.toSet()
        Prose("${data.entries.size} entries · ${data.entries.count { it.id in ids }} matching IDs · ${data.bookmarks.size} bookmarks")
        if (!busy) {
            Primary("Merge and keep local duplicates") { restore(false) }
            if (selected.size == backupSections.size) Link("Replace notebook and reading data") { warning = true }
            if (warning) {
                Confirm("Permanently replace all local entries, bookmarks and reading progress?", { warning = false }) {
                    warning = false
                    restore(true)
                }
            }
        }
    }
}
