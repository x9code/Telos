// UI dimensions, motion and color tokens are expressed directly at their call sites.
@file:Suppress("InvalidPackageDeclaration", "WildcardImport", "FunctionNaming", "MagicNumber")

package site.hellodeepak.telos

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*

private val symbols = listOf(
    R.drawable.pref_person, R.drawable.pref_moon, R.drawable.pref_island, R.drawable.today,
    R.drawable.learn, R.drawable.pref_cap, R.drawable.journal, R.drawable.pref_bell,
    R.drawable.pref_grid, R.drawable.library, R.drawable.pref_lock, R.drawable.pref_backup,
    R.drawable.pref_access, R.drawable.pref_update, R.drawable.pref_info
)

// One short status per destination.
@Suppress("CyclomaticComplexMethod")
private fun State.summary(group: String) = when (group) {
    "profile" -> value("experience", "Interests, goals and daily intention")
    "appearance" -> appearance() + " · " + pref("accent")
    "nav" -> pref("barStyle")
    "daily" -> "Refresh at " + pref("refresh")
    "reader" -> (if (has("sans")) "Sans serif" else "Serif") + " · " + pref("size") + " sp"
    "learning" -> pref("difficulty") + " · " + pref("quiz") + " cards per round"
    "journal" -> "Autosave · " + pref("autosave")
    "alerts" -> if (map.alertsOn()) "Schedules and quiet hours" else "Off"
    "widgets" -> "Daily Wisdom · Layout and schedule"
    "storage" -> "Downloads, bookmarks and highlights"
    "privacy" -> if (has("lock")) "App lock on" else "App lock, history and permissions"
    "backup" -> "Encrypted copies and restore"
    "access" -> "Text, contrast and movement"
    "updates" -> offeredUpdate()?.let { "Telos " + it.tag + " available" }
        ?: if (has("autoUpdate")) "Automatic · Unmetered only" else "Installed · " + BuildConfig.VERSION_NAME
    else -> "Credits and feedback"
}

@Composable
fun Settings(s: State, vm: Session, go: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query) { panels.filter { it.matches(query) } }
    Title("Settings", 36)
    OutlinedTextField(
        query,
        { query = it },
        Modifier.fillMaxWidth(),
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        shape = RoundedCornerShape(20.dp),
        placeholder = { Text("Search settings") },
        leadingIcon = { Icon(painterResource(R.drawable.pref_find), null) },
        trailingIcon = if (query.isEmpty()) {
            null
        } else {
            { Link("Clear") { query = "" } }
        }
    )
    Gap(12)
    if (results.isEmpty()) Prose("No matching settings. Try a category or a shorter search.")
    results.forEach { panel ->
        val index = panels.indexOf(panel)
        val matching = panel.options.filter { query.isNotBlank() && query.normal() in (it.label + it.hint).normal() }
        if (query.isBlank()) {
            when (panel.id) {
                "appearance" -> GroupHeading("Display & controls")
                "daily" -> GroupHeading("Daily life")
                "widgets" -> GroupHeading("Device & data")
                "access" -> GroupHeading("More")
            }
        }
        SettingsRow(panel, s, matching, index == 0 && query.isBlank(), go)
    }
    if (query.isBlank()) {
        Gap()
        ResetButton(
            "Reset all preferences",
            "Restore all preferences, including widget appearance, reminders and app lock? Your books, progress " +
                "and journal will stay intact."
        ) {
            vm.runOp { resetPanel(null) }
        }
    }
}

@Composable
private fun GroupHeading(title: String) {
    Gap(24)
    Text(
        title,
        Modifier.semantics { heading() },
        color = accent,
        fontFamily = sans,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold
    )
    Gap(4)
}

@Composable
internal fun ResetButton(label: String, warning: String, action: () -> Unit) {
    var ask by remember { mutableStateOf(false) }
    Link(label) { ask = true }
    if (ask) {
        Confirm(warning, { ask = false }) {
            ask = false
            action()
        }
    }
}

@Composable
private fun SettingOption(o: Option, s: State, vm: Session) {
    var confirm by remember { mutableStateOf<String?>(null) }
    if (o.flag) {
        SwitchRow(o.label, s.has(o.id)) { vm.set(o.id, if (it) "yes" else null) }
    } else if (o.clock) {
        ClockPicker(o.label, s.pref(o.id)) { vm.set(o.id, it) }
    } else {
        Gap(12)
        Text(o.label, fontFamily = sans, fontWeight = FontWeight.Medium)
        Choices(o.values, s.pref(o.id)) {
            if (o.id == "retention" && it != "Never") confirm = it else vm.set(o.id, it)
        }
    }
    if (o.hint.isNotEmpty()) {
        Meta(o.hint)
        Gap(12)
    }
    if (confirm != null) {
        Confirm(
            "Permanently erase entries that have been in Trash for " + confirm +
                " or longer, including existing entries?",
            { confirm = null }
        ) {
            vm.set(o.id, confirm)
            confirm = null
        }
    }
    HorizontalDivider(color = quiet.copy(alpha = .12f))
}

@Composable
internal fun OrderList(key: String, labels: List<String>, s: State, vm: Session, hide: Boolean = false) {
    val order = s.order(key, labels)
    val hidden = s.value("hidden", "Morning|Challenge").split("|").filter(String::isNotBlank)
    order.forEachIndexed { index, label ->
        fun move(step: Int) {
            val copy = order.toMutableList()
            copy.add(index + step, copy.removeAt(index))
            vm.set(key, copy.joinToString("|"))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            if (hide) {
                Checkbox(
                    label !in hidden,
                    { vm.set("hidden", (if (it) hidden - label else hidden + label).joinToString("|")) },
                    Modifier.semantics { contentDescription = "Show $label" }
                )
            }
            Text(label, Modifier.weight(1f))
            IconButton({ move(-1) }, enabled = index > 0) {
                Text(
                    "↑",
                    Modifier.semantics {
                        contentDescription = "Move $label up"
                    }
                )
            }
            IconButton({ move(1) }, enabled = index < order.lastIndex) {
                Text(
                    "↓",
                    Modifier.semantics { contentDescription = "Move $label down" }
                )
            }
        }
    }
}

@Composable
internal fun SettingsDetail(route: String, s: State, vm: Session, go: (String) -> Unit) {
    val panel = panels.firstOrNull { it.id == route.substringBefore("-") } ?: return
    val single = route.substringAfter("-", "")
    Title(panel.title, 29)
    if (panel.id == "nav") {
        var tab by remember { mutableStateOf("Today") }
        Meta("Preview · Tap or drag to try the bar")
        Island(tab, s.motionOff(), preview = true) { tab = it }
    }
    if (panel.id == "reader") ReadingSample(s)
    if (panel.id == "appearance") {
        ThemeSample(s)
        Choices(listOf("System", "Ivory", "Charcoal", "OLED"), s.theme) {
            vm.runOp {
                appearance(it)
                dao.remove("schedule")
                context.updateWidgets()
            }
        }
    }
    if (single.isBlank()) CategoryTools(panel, s, vm, go)
    panel.options.filter { single.isEmpty() || it.id == single }.forEach { SettingOption(it, s, vm) }
    if (single.isNotEmpty()) {
        Item("All " + panel.title.lowercase() + " settings") { go("prefs-" + panel.id) }
        return
    }
    if (panel.id == "daily") {
        Section("Today sections")
        OrderList("sections", topics, s, vm, true)
    }
    if (panel.id == "nav") {
        Section("Tab order")
        OrderList("tabOrder", tabs.keys.toList(), s, vm)
    }
    if (panel.id == "privacy") {
        SettingOption(options.getValue("privateAlert"), s, vm)
        HistoryControls(s, vm)
    }
    if (panel.id == "journal") Item("Writing reminders") { go("prefs-alerts") }
    if (panel.id !in listOf("backup", "about")) {
        Gap(22)
        ResetButton("Reset " + panel.title.lowercase(), "Restore defaults for " + panel.title.lowercase() + "?") {
            vm.runOp { resetPanel(panel) }
        }
    }
}

@Composable
private fun CategoryTools(panel: Panel, s: State, vm: Session, go: (String) -> Unit) {
    when (panel.id) {
        "profile" -> ProfileControls(s, vm)
        "alerts" -> AlertControls(s, vm)
        "privacy" -> PrivacyControls(s, vm)
        "backup" -> DataControls(s, vm, go)
        "storage" -> StorageControls(s, vm, go)
        "updates" -> AppUpdateControls(s, vm, go)
        "about" -> AboutTelos(go)
        "learning" -> CourseControls(s, vm)
        "journal" -> JournalControls(s, vm, go)
        "daily" -> Item("Philosophers & traditions", "Choose favorites and schools") { go("prefs-profile") }
        "access" -> {
            options["still"]?.let { SettingOption(it, s, vm) }
            options["globalSize"]?.let { SettingOption(it, s, vm) }
            Item("Android accessibility", "TalkBack, captions and system display settings") { vm.openSystemAccess() }
        }
    }
}

@Composable
private fun SettingsRow(
    panel: Panel,
    s: State,
    matching: List<Option>,
    personal: Boolean,
    go: (String) -> Unit
) {
    val index = panels.indexOf(panel)
    val shape = RoundedCornerShape(20.dp)
    val base = if (personal) Modifier.clip(shape).background(accent.copy(alpha = .085f)) else Modifier
    Row(
        base.fillMaxWidth().clickable {
            val match = matching.singleOrNull()?.id
            go(
                when {
                    panel.id == "widgets" -> "Widgets"
                    match != null -> "prefs-" + panel.id + "-" + match
                    else -> "prefs-" + panel.id
                }
            )
        }.padding(horizontal = if (personal) 14.dp else 2.dp, vertical = if (personal) 20.dp else 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        val name = s.value("name").trim()
        PanelIcon(personal, name, index)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            val title = if (personal) name.ifBlank { "Your profile" } else panel.title
            Text(
                title,
                fontFamily = if (personal) serif else sans,
                fontWeight = FontWeight.Medium,
                fontSize = if (personal) 22.sp else 16.sp,
                lineHeight = if (personal) 28.sp else 22.sp
            )
            Gap(3)
            Meta(if (matching.isEmpty()) s.summary(panel.id) else matching.joinToString { it.label })
        }
        Text("›", Modifier.padding(start = 8.dp), fontSize = 22.sp, color = quiet)
    }
    if (!personal) HorizontalDivider(Modifier.padding(start = 52.dp), color = quiet.copy(alpha = .14f))
}

@Composable private fun PanelIcon(personal: Boolean, name: String, index: Int) {
    Box(
        Modifier.size(if (personal) 50.dp else 36.dp).background(
            if (personal) accent else MaterialTheme.colorScheme.surfaceContainer,
            if (personal) CircleShape else RoundedCornerShape(12.dp)
        ),
        contentAlignment = Alignment.Center
    ) {
        val tint = if (personal) MaterialTheme.colorScheme.surface else ink
        if (personal && name.isNotBlank()) {
            Text(name.take(1).uppercase(), color = tint, fontFamily = serif, fontSize = 20.sp)
        } else {
            Icon(painterResource(symbols[index]), null, Modifier.size(21.dp), tint = tint)
        }
    }
}
