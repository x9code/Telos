// UI dimensions, motion and color tokens are expressed directly at their call sites.
@file:Suppress("InvalidPackageDeclaration", "WildcardImport", "FunctionNaming", "MagicNumber")

package site.hellodeepak.telos

import android.app.KeyguardManager
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
import kotlinx.coroutines.flow.first

private const val MAX_TAGS = 240

@Composable internal fun JournalControls(s: State, vm: Session, go: (String) -> Unit) {
    Text("Default template")
    Choices(listOf("Blank") + s.book.templates.keys, s.value("template", "Blank")) { vm.set("template", it) }
    var tags by remember { mutableStateOf(s.value("defaultTags")) }
    Field("Default tags", tags) {
        tags = it.take(MAX_TAGS)
        vm.set("defaultTags", tags)
    }
    Item("Private entry protection", if (s.has("lock")) "App lock on" else "Encryption and device lock") {
        go("prefs-privacy")
    }
    Item("Manage archive & trash") { go("Archive") }
    Item("Encrypted backup") { go("Backup") }
}

internal fun Note.dateLabel(s: State): String {
    val day = when (s.pref("dates")) {
        "Day first" -> "dd MMM yyyy"
        "Month first" -> "MMM d, yyyy"
        else -> "yyyy-MM-dd"
    }
    val clock = when (s.pref("times")) {
        "12 hour" -> " · h:mm a"
        "24 hour" -> " · HH:mm"
        else -> ""
    }
    return Instant.ofEpochMilli(created).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern(day + clock))
}

internal suspend fun Repository.pruneTrash() {
    val days = dao.read("retention")?.takeIf { options.getValue("retention").accepts(it) }
        ?.substringBefore(' ')?.toLongOrNull() ?: return
    val oldest = System.currentTimeMillis() - Duration.ofDays(days).toMillis()
    dao.diary().first().filter { it.stamp < oldest }.forEach { row ->
        val note = runCatching { vault.open(row) }.getOrNull()
        if (note?.folder == "Trash") dao.eraseIfUnchanged(row.id, row.stamp)
    }
}

internal fun Session.openSystemAccess() {
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    runCatching { repo.context.startActivity(intent) }.onFailure {
        error.value = "Open Accessibility in Android Settings."
    }
}

@Composable internal fun PrivacyControls(s: State, vm: Session) {
    val ctx = LocalContext.current
    val secure = remember(ctx) { ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure }
    Prose(
        "Journal entries and tags are encrypted with a key held by Android. Telos blocks screenshots on " +
            "journal and backup screens. Widget text is visible on the launcher.",
        17
    )
    if (secure || s.has("lock")) {
        SwitchRow("Require device unlock", s.has("lock")) { vm.toggle("lock") }
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R &&
            s.has("lock")
        ) {
            Meta("Use an enrolled biometric or your device credential.")
        }
    } else {
        Meta("Set a device screen lock in Android Settings to enable app lock.")
    }
    if (!s.has("lock")) {
        SwitchRow(
            "Allow screenshots outside private screens",
            s.has("screenshots")
        ) { vm.toggle("screenshots") }
    }
    Item("Android permissions", "Review notification and network access") {
        ctx.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + ctx.packageName)))
    }
    Section("Privacy dashboard")
    Meta("${s.notes.size} encrypted entries · ${s.rows.count { it.id.startsWith("save") }} bookmarks")
    Prose(
        "Preferences, reading positions, saved items and optional recent searches stay in app storage. No " +
            "account or advertising. Optional book downloads send the edition number to gutenberg.pglaf.org. " +
            "Optional update checks and downloads contact GitHub. Links open outside Telos.",
        16
    )
}

internal fun String.historyKey() = startsWith("volume:") || startsWith("study:") || startsWith("read:") ||
    startsWith("minutes:") || startsWith("due:") || this == "lastRecall"

@Composable internal fun HistoryControls(s: State, vm: Session) {
    if (s.has("lastQuery")) {
        ResetButton("Clear search history", "Remove the last Explore search?") {
            vm.set("lastQuery", null)
        }
    }
    ResetButton(
        "Clear reading history",
        "Erase reading positions, streaks, course progress and recall due dates? Bookmarks and highlights stay " +
            "in Library."
    ) {
        vm.runOp {
            dao.all().filter { it.id.historyKey() }.forEach { dao.remove(it.id) }
            context.updateWidgets()
        }
    }
}
