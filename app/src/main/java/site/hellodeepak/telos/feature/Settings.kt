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

@Suppress("FunctionNaming")
@Composable
fun ReadingControls(s: State, vm: Session) {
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
        if (allowed) {
            vm.set("muteAlerts", null)
            vm.set("reminder", time)
        }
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

@Suppress("FunctionNaming") // Compose screen
@Composable
fun Widgets(vm: Session, go: (String) -> Unit) {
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
    ResetButton("Reset all widgets", "Reset all installed widget layouts and schedules?") {
        vm.runOp { resetPanel(panels.first { it.id == "widgets" }) }
    }
}

@Suppress("FunctionNaming")
@Composable
internal fun AlertControls(s: State, vm: Session) {
    val ctx = LocalContext.current
    var denied by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    fun send() = vm.runOp { context.notifyReminder("test", s.map) }
    fun grant() {
        denied = false
        if (testing) {
            send()
        } else {
            vm.set("muteAlerts", null)
            vm.set("alertsEnabled")
        }
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        if (it) grant() else denied = true
    }
    fun enable(test: Boolean) {
        testing = test
        when {
            ctx.alertPermission() -> grant()
            android.os.Build.VERSION.SDK_INT >= 33 -> request.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            else -> denied = true
        }
    }
    SwitchRow("Enable notifications", s.map.alertsOn()) { if (it) enable(false) else vm.set("muteAlerts") }
    if (denied) Meta("Notifications are blocked in Android settings.")
    if (s.map.alertsOn()) {
        Meta("Android may delay delivery. Reminders during quiet hours are skipped.")
        ReminderTimes(s, vm)
        Link("Send test notification") { enable(true) }
    }
}

@Suppress("FunctionNaming")
@Composable
private fun ReminderTimes(s: State, vm: Session) {
    alertTypes.forEach { (key, label) ->
        SwitchRow(label, s.has(key)) {
            val time = if (key == "eveningAlert") "20:00" else "08:00"
            vm.set(key, if (it) time else null)
        }
        if (s.has(key)) ClockPicker("Time", s.value(key)) { vm.set(key, it) }
    }
    Text("Days of the week")
    val days = s.value("weekdays", weekdays.joinToString("|")).split("|")
    Choices(weekdays, days.joinToString("|")) { day ->
        val next = if (day in days) days - day else days + day
        if (next.isNotEmpty()) vm.set("weekdays", next.joinToString("|"))
    }
}
