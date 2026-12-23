@file:Suppress("InvalidPackageDeclaration", "FunctionNaming", "MagicNumber")

package site.hellodeepak.telos

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.toColorInt
import kotlin.math.roundToInt

@Composable
internal fun PaperControls(style: Style, opaque: Boolean, change: (Style) -> Unit) {
    WidgetLabel("Paper", style.theme)
    PaperChoices(style.theme) { change(style.selectPaper(it)) }
    Gap(12)
    if (style.theme == GLASS_PAPER && !opaque) {
        Choices(listOf("Clear", "Tinted"), if (style.glassTint) "Tinted" else "Clear") {
            change(style.copy(glassTint = it == "Tinted"))
        }
    }
    if (opaque) {
        Meta("High contrast or reduced transparency keeps this widget opaque.")
    } else {
        if (style.isGlass) {
            Adjustment("Glass intensity", style.glassIntensity, 0..100, "%") { change(style.copy(glassIntensity = it)) }
        }
        Adjustment("Paper opacity", style.opacity, 0..100, "%") { change(style.copy(opacity = it)) }
    }
    if (style.translucentPaper) {
        SwitchRow("Automatic text contrast", style.autoContrast) { change(style.copy(autoContrast = it)) }
        if (!style.autoContrast) SwitchRow("Light text", style.light) { change(style.copy(light = it)) }
        if (style.autoContrast) {
            Meta("Text follows wallpaper colors. Turn this off to choose light or dark text yourself.")
        }
    }
    Gap(16)
    WidgetLabel("Corners")
    Choices(listOf("Square", "Soft", "Round"), style.radius) { change(style.copy(radius = it)) }
}

@Composable
private fun PaperChoices(selected: String, choose: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        glassPapers.forEach { name ->
            val active = name == selected
            FilterChip(
                selected = active,
                onClick = { choose(name) },
                label = { Text(name, fontFamily = sans) },
                leadingIcon = { GlassSwatch(name == SOFT_GLASS) },
                border = BorderStroke(1.dp, if (active) accent else quiet.copy(alpha = .3f)),
                shape = appShape(),
                modifier = Modifier.heightIn(min = targetHeight(48))
            )
        }
    }
    Gap(4)
    FlowRow(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.SpaceEvenly) {
        palettes.forEach { (name, colors) ->
            val active = selected == name
            val color = Color(("#" + colors.first()).toColorInt())
            Box(
                Modifier.size(targetHeight(48)).clip(CircleShape)
                    .selectable(active, role = Role.RadioButton) { choose(name) }
                    .semantics { contentDescription = name },
                contentAlignment = Alignment.Center
            ) {
                if (active) Box(Modifier.size(42.dp).border(2.dp, accent, CircleShape))
                val ring = quiet.copy(alpha = .3f)
                Box(Modifier.size(33.dp).background(color, CircleShape).border(1.dp, ring, CircleShape))
            }
        }
    }
    Choices(listOf("Transparent", "Application", "System"), selected, choose)
}

@Composable
private fun GlassSwatch(soft: Boolean) {
    val colors = if (soft) {
        listOf(Color(0xffc19c88), Color(0xfff5d5ab))
    } else {
        listOf(Color(0xff583e36), Color(0xffcf8969), Color(0xffe8b57c), Color(0xff664337))
    }
    val shape = Modifier.size(21.dp).background(Brush.linearGradient(colors), CircleShape)
    Box(shape.border(1.dp, Color.White.copy(alpha = .7f), CircleShape))
}

@Composable
private fun Adjustment(label: String, value: Int, range: IntRange, unit: String, update: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontFamily = sans, color = ink)
        Text("$value$unit", fontFamily = sans, color = accent)
    }
    Slider(
        value.toFloat(),
        { next -> if (next.roundToInt() != value) update(next.roundToInt()) },
        valueRange = range.first.toFloat()..range.last.toFloat(),
        steps = range.last - range.first - 1,
        modifier = Modifier.semantics { contentDescription = label },
        colors = SliderDefaults.colors(activeTickColor = Color.Transparent, inactiveTickColor = Color.Transparent)
    )
}

@Composable
internal fun TextControls(style: Style, change: (Style) -> Unit) {
    WidgetLabel("Typeface")
    Choices(listOf("Serif", "Sans", "Italic", "Medium"), style.font) { change(style.copy(font = it)) }
    Gap(16)
    WidgetLabel("Alignment")
    Choices(listOf("Left", "Center", "Right"), style.align) { change(style.copy(align = it)) }
    Gap(16)
    Adjustment("Type adjustment", style.size, -4..8, " sp") { change(style.copy(size = it)) }
    Adjustment("Padding adjustment", style.padding, -6..12, " dp") { change(style.copy(padding = it)) }
    Meta("Text automatically fits the space available.")
}
