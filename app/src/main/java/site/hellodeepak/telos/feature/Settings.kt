package site.hellodeepak.telos

import android.app.*
import android.appwidget.AppWidgetManager
import android.content.ComponentName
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
import kotlinx.coroutines.launch

@Composable fun Multi(key: String, items: List<String>, s: State, vm: Session) {
    PreferenceGrid(items, s.value(key), s.has("still")) { item ->
        val set = s.value(key).split("|").filter(String::isNotEmpty)
        vm.set(key, (if (item in set)set - item else set + item).joinToString("|"))
    }
}

@Composable fun Experience(s: State, vm: Session) = PreferenceGrid(listOf("Completely new", "I know a few ideas", "I read philosophy occasionally", "I study philosophy regularly"), s.value("experience"), s.has("still")) { vm.set("experience", it) }

@Composable fun Commitment(s: State, vm: Session) = PreferenceGrid(listOf("2 minutes", "5 minutes", "10 minutes", "15 minutes", "20+ minutes", "No fixed routine"), s.value("routine"), s.has("still")) { vm.set("routine", it) }

@Composable fun Interests(s: State, vm: Session) = Multi("interests", s.book.chapters.map { it.topic }, s, vm)

@Composable fun ReadingControls(s: State, vm: Session) {
    Meta("Text size (sp)")
    Choices(listOf("16", "18", "19", "21", "24", "28"), s.value("size", "19")) { vm.set("size", it) }
    Meta("Extra line spacing (sp)")
    Choices(listOf("8", "10", "12", "16"), s.value("leading", "12")) { vm.set("leading", it) }
    SwitchRow("Read in sans serif", s.has("sans")) { vm.toggle("sans") }
}

@Composable fun ReminderControl(s: State, vm: Session) {
    var time by rememberSaveable { mutableStateOf(s.value("reminder", "08:00")) }
    var denied by rememberSaveable { mutableStateOf(false) }
    val ctx = LocalContext.current
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        denied = !allowed
        if (allowed)vm.set("reminder", time)
    }
    fun enable(t: String) {
        time = t
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            request.launch("android.permission.POST_NOTIFICATIONS")
        } else if (ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()) {
            vm.set("reminder", time)
        } else {
            denied = true
        }
    }
    Choices(listOf("Off", "08:00", "14:00", "20:00"), s.value("reminder", "Off")) {
        if (it == "Off") {
            vm.set("reminder", null)
            denied = false
        } else {
            enable(it)
        }
    }
    ClockPicker("Custom time", time) { enable(it) }
    if (denied) {
        Meta("Notifications are blocked. Allow them in Android Settings to receive reminders.")
    } else {
        Meta(if (s.has("reminder"))"Daily question around " + s.value("reminder") else "No reminders")
    }
}

@Composable fun Settings(s: State, vm: Session, go: (String) -> Unit) {
    val ctx = LocalContext.current
    Title("Settings")
    Item("Home screen widgets", "Daily Wisdom · Appearance and schedule") { go("Widgets") }
    Gap()
    Meta("Appearance")
    Choices(listOf("System", "Ivory", "Charcoal", "OLED"), s.theme) {
        vm.runOp {
            appearance(it)
            context.updateWidgets()
        }
    }
    SwitchRow("Reduce motion", s.has("still")) { vm.toggle("still") }
    Section("Reading")
    ReadingControls(s, vm)
    Section("Daily reminder")
    ReminderControl(s, vm)
    Section("Personalization")
    var name by rememberSaveable { mutableStateOf(s.value("name")) }
    Field("Display name", name) {
        name = it
        vm.set("name", it)
    }
    Gap(14)
    Text("Interests", fontFamily = serif, fontSize = 20.sp, color = ink)
    Interests(s, vm)
    Gap(14)
    Text("Experience", fontFamily = serif, fontSize = 20.sp, color = ink)
    Experience(s, vm)
    Gap(14)
    Text("Daily intention", fontFamily = serif, fontSize = 20.sp, color = ink)
    Commitment(s, vm)
    Section("Privacy")
    Item("Encrypted backup", "Create, merge or restore a file") { go("Backup") }
    if (ctx.getSystemService(KeyguardManager::class.java).isDeviceSecure) {
        SwitchRow("Require device unlock on return", s.has("lock")) { vm.toggle("lock") }
    } else {
        Meta("Set a device screen lock to enable app locking.")
    }
    if (!s.has("lock"))SwitchRow("Allow screenshots and recent previews", s.has("screenshots")) { vm.toggle("screenshots") }
    Prose("Journal text and tags are encrypted on this device. Your settings, bookmarks and progress stay in local storage. Telos has no account or ads. Optional book downloads contact gutenberg.pglaf.org with the selected book ID. No journal text is sent. Launcher widgets are visible outside the app.")
    Prose("Delete individual entries in Trash. Clearing app storage or uninstalling removes your notebook and its key. Export before changing phones. Markdown files are unencrypted.")
    Section("About Telos")
    Prose("The art of living deliberately.\nEdition 0.3 · English")
    Meta("All thoughts are original paraphrases. Source readings appear beside each interpretation. Independent editorial review is pending.")
    Gap()
    Meta("Source Serif 4 and Inter · SIL Open Font License 1.1")
}

@Composable fun Widgets(go: (String) -> Unit) {
    val ctx = LocalContext.current
    val wm = AppWidgetManager.getInstance(ctx)
    var ids by remember { mutableStateOf(ctx.widgets().toList()) }
    androidx.lifecycle.compose.LifecycleResumeEffect(Unit) {
        ids = ctx.widgets().toList()
        onPauseOrDispose {}
    }
    Title("Home screen widgets")
    Prose("Daily Wisdom shares today’s thought. Resize it on your home screen. Each copy has its own settings.")
    ids.forEach { Item("Daily Wisdom · $it", "Customize") { go("widget:$it") } }
    Item("Preview sizes & themes") { go("widget:0") }
    if (wm.isRequestPinAppWidgetSupported) {
        Link("Add to home screen") { wm.requestPinAppWidget(ComponentName(ctx, Wisdom::class.java), null, null) }
    } else {
        Meta("Long press your home screen, open Widgets and select Telos.")
    }
}
