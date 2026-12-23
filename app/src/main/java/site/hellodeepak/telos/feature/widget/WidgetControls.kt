@file:Suppress("InvalidPackageDeclaration", "FunctionNaming", "MagicNumber")

package site.hellodeepak.telos

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val sections = listOf("Style", "Text", "Content", "Time", "More")

@Composable
internal fun WidgetControls(
    sample: WidgetCopy,
    home: WidgetHome,
    draft: WidgetDraft,
    content: WidgetContent?,
    copyToAll: () -> Unit
) {
    var section by rememberSaveable { mutableStateOf(sections.first()) }
    SectionStrip(section) { section = it }
    val style = draft.style
    val fit = content?.let {
        WidgetFit(LocalResources.current.displayMetrics, sample.size.width, sample.size.height, style, it.tile)
    }
    key(section) {
        Column(Modifier.fillMaxWidth().pageScroll().padding(horizontal = 20.dp, vertical = 14.dp)) {
            when (section) {
                "Style" -> PaperControls(style, home.opaque, draft::change)
                "Text" -> TextControls(style, draft::change)
                "Content" -> ContentControls(home, style, fit?.takeIf { content?.tile?.canSave == true }, draft::change)
                "Time" -> TimeControls(style, fit, draft::change)
                "More" -> OtherControls(sample, home, draft, copyToAll)
            }
            Gap(28)
        }
    }
}

@Composable
private fun SectionStrip(current: String, select: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val wrap = maxWidth.value / LocalDensity.current.fontScale < 300
        FlowRow(
            Modifier.fillMaxWidth().selectableGroup().padding(horizontal = 6.dp),
            maxItemsInEachRow = if (wrap) 3 else sections.size
        ) {
            sections.forEach { section ->
                val active = current == section
                Column(
                    Modifier.weight(if (section == "Content") 1.35f else 1f)
                        .selectable(active, role = Role.Tab) { select(section) },
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Box(Modifier.heightIn(min = targetHeight(48)), contentAlignment = Alignment.Center) {
                        Text(
                            section,
                            fontFamily = sans,
                            color = if (active) accent else quiet,
                            fontSize = 15.sp,
                            fontWeight = FontWeight.Medium
                        )
                    }
                    val color = if (active) accent else Color.Transparent
                    Box(Modifier.width(28.dp).height(3.dp).background(color, CircleShape))
                }
            }
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

@Composable
internal fun WidgetLabel(title: String, detail: String = "") {
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            title,
            Modifier.padding(end = 8.dp).semantics { heading() }.align(Alignment.CenterVertically),
            color = ink,
            fontFamily = serif,
            fontSize = 21.sp,
            lineHeight = 27.sp
        )
        if (detail.isNotEmpty()) {
            Text(
                detail,
                Modifier.align(Alignment.CenterVertically),
                fontFamily = sans,
                color = accent,
                fontSize = 14.sp
            )
        }
    }
    Gap(6)
}

@Composable
private fun ContentControls(home: WidgetHome, style: Style, fit: WidgetFit?, change: (Style) -> Unit) {
    val groups = home.filters
    var group by rememberSaveable {
        mutableStateOf(groups.keys.firstOrNull { style.filter in groups.getValue(it) } ?: "Daily choices")
    }
    WidgetLabel("Show", style.filter)
    Choices(groups.keys.toList(), group) { group = it }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Choices(groups.getValue(group), style.filter) { change(style.copy(filter = it)) }
    if (style.filter == "Saved") Meta("Shows Daily when no thoughts are saved.")
    if (fit != null) {
        Gap(16)
        Attribution(style, fit, change)
        Gap(16)
        WidgetLabel("Tap to open")
        Choices(listOf("Meaning", "Today", "Profile", "Reflect"), style.tap) { change(style.copy(tap = it)) }
    }
}

@Composable
private fun Attribution(style: Style, fit: WidgetFit, change: (Style) -> Unit) {
    WidgetLabel("Quote details")
    SwitchRow("Quotation marks", style.marks) { change(style.copy(marks = it)) }
    SwitchRow("Author", style.author) { change(style.copy(author = it)) }
    SwitchRow("Source", style.source) { change(style.copy(source = it)) }
    SwitchRow("Date", style.date) { change(style.copy(date = it)) }
    SwitchRow("Telos wordmark", style.brand) { change(style.copy(brand = it)) }
    val hidden = buildList {
        if (!fit.byline && style.author) add("Author")
        if (!fit.source && style.source) add("Source")
        if (!fit.header && style.date) add("Date")
        if (!fit.header && style.brand) add("Telos wordmark")
    }
    if (hidden.isNotEmpty()) Meta("Needs more room · " + hidden.joinToString())
    Gap(16)
    WidgetLabel("Quick actions")
    SwitchRow("Bookmark", style.bookmark) { change(style.copy(bookmark = it)) }
    SwitchRow("Reflect", style.reflect) { change(style.copy(reflect = it)) }
    if ((style.bookmark || style.reflect) && !fit.actions) Meta("Enlarge the widget to show action buttons.")
}

@Composable
private fun TimeControls(style: Style, fit: WidgetFit?, change: (Style) -> Unit) {
    WidgetLabel("Clock")
    SwitchRow("Show current time", style.showTime) { change(style.copy(showTime = it)) }
    if (style.showTime) {
        SwitchRow("Show seconds", style.showSeconds) { change(style.copy(showSeconds = it)) }
        if (fit?.clockFits == false) {
            Meta("Widen the widget to fit the clock beside the text.")
        }
    }
    Gap(16)
    WidgetLabel("New daily thought")
    SwitchRow("Use Today refresh time", style.followsApp) {
        change(style.copy(ownTime = !it, time = if (it) "00:00" else style.time))
    }
    if (!style.followsApp) ClockPicker("Daily refresh", style.time) { change(style.copy(time = it, ownTime = true)) }
    Gap(16)
    WidgetLabel("Refresh layout and actions")
    val intervals = mapOf(0 to "Daily", 1 to "1 hour", 3 to "3 hours", 6 to "6 hours")
    Choices(intervals.values.toList(), intervals[style.interval] ?: "Daily") { choice ->
        change(style.copy(interval = intervals.entries.first { it.value == choice }.key))
    }
    Meta("Android may delay refresh while asleep.")
}

@Composable
private fun OtherControls(copy: WidgetCopy, home: WidgetHome, draft: WidgetDraft, copyToAll: () -> Unit) {
    if (copy.id > 0 && home.copies.size > 1) {
        WidgetLabel("Other widgets")
        val question = "Save this widget and copy its paper and typography to all other widgets?"
        ResetButton("Apply appearance to all widgets", question) {
            copyToAll()
        }
        Meta("Each other widget keeps its content, clock, actions and schedule.")
        Gap(18)
    }
    WidgetLabel("Start again")
    if (draft.dirty) Link("Undo all changes") { draft.change(draft.initial) }
    Link("Reset preview to defaults") { draft.change(Style()) }
    if (copy.id > 0) {
        Meta("Tap Save to update this widget. Resize it on your home screen.")
    } else {
        Meta("The launcher sets the final size when you add a widget.")
    }
}
