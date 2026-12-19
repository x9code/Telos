// UI dimensions, motion and color tokens are expressed directly at their call sites.
@file:Suppress("MagicNumber")

package site.hellodeepak.telos

import android.content.Intent
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.launch

private val source = FontFamily(Font(R.font.sourceserif4))
private val inter = FontFamily(Font(R.font.inter))
internal val LocalPrefs = compositionLocalOf<State?> { null }
internal val LocalReading = compositionLocalOf { false }
val serif @Composable get() = if (LocalPrefs.current?.pref("typeface") == "Sans serif") inter else source
val sans @Composable get() = if (LocalPrefs.current?.pref("typeface") == "Serif") source else inter
val ink @Composable get() = MaterialTheme.colorScheme.onSurface
val quiet @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val accent @Composable get() = MaterialTheme.colorScheme.primary

@Suppress("FunctionNaming")
@Composable
fun Paper(mode: String, body: @Composable () -> Unit) = Paper(mode, Modifier.fillMaxSize(), body)

@Suppress("FunctionNaming")
@Composable
internal fun Paper(mode: String, modifier: Modifier, body: @Composable () -> Unit) {
    val prefs = LocalPrefs.current
    val dark = mode == "OLED" || mode == "Charcoal" || mode == "System" && isSystemInDarkTheme()
    val bg = paperColor(mode, dark, prefs?.pref("tone"))
    val fg = if (prefs?.has("contrast") == true) {
        if (dark) Color.White else Color.Black
    } else if (dark) {
        Color(0xfff0efea)
    } else {
        Color(0xff232320)
    }
    val muted = if (prefs?.has("contrast") == true) {
        fg
    } else if (dark) {
        Color(0xffc2c0b6)
    } else {
        Color(0xff62625b)
    }
    val clay = tintFor(if (prefs?.has("vision") == true) "Ocean" else prefs?.pref("accent"), dark)
    val soft = if (dark) Color(0xff393937) else Color(0xfff0eee6)
    val colors = (if (dark) darkColorScheme() else lightColorScheme()).copy(primary = clay, onPrimary = bg, surface = bg, background = bg, onSurface = fg, onBackground = fg, onSurfaceVariant = muted, surfaceVariant = soft, secondaryContainer = soft, onSecondaryContainer = fg, surfaceContainer = soft, surfaceContainerHigh = soft, outlineVariant = if (dark) Color(0xff484845) else Color(0xffe5e3da))
    MaterialTheme(colorScheme = colors, typography = Typography(bodyLarge = TextStyle(fontFamily = sans, fontSize = 16.sp, lineHeight = 24.sp))) {
        Surface(modifier, color = bg) {
            ProvideTextStyle(
                LocalTextStyle.current.copy(
                    fontWeight = if (prefs
                            ?.has("bold") == true
                    ) {
                        FontWeight.Bold
                    } else {
                        FontWeight.Normal
                    }
                ),
                body
            )
        }
    }
}

@Composable fun Gap(n: Int = 16) = Spacer(Modifier.height(n.dp * densityFactor(LocalPrefs.current)))

@Composable fun Title(text: String, n: Int = 32) {
    SelectionContainer {
        Text(text, Modifier.semantics { heading() }, color = ink, fontFamily = serif, fontSize = n.sp, lineHeight = (n + 8).sp)
    }
    Gap(12)
}

@Composable fun Prose(text: String, n: Int = 19, line: Int = n + 11, family: FontFamily = serif) {
    val prefs = LocalPrefs.current
    if (LocalReading.current && prefs != null) {
        SelectionContainer { ReadingParagraph(text, prefs) }
    } else {
        SelectionContainer { Text(text, color = ink, fontFamily = family, fontSize = n.sp, lineHeight = line.sp) }
        Gap(12)
    }
}

@Composable fun Meta(text: String, color: Color = quiet) {
    SelectionContainer { Text(text, fontFamily = sans, color = color, fontSize = 13.sp, lineHeight = 20.sp) }
}

@Composable fun Section(text: String) {
    Gap(32)
    Title(text, 23)
}

@Composable fun Link(label: String, action: () -> Unit) {
    TextButton(action, contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.sizeIn(minHeight = 48.dp, minWidth = 48.dp)) {
        Text(label, fontFamily = sans, fontSize = 15.sp)
    }
}

@Composable fun Primary(label: String, action: () -> Unit) {
    Button(
        action,
        Modifier.fillMaxWidth().heightIn(min = targetHeight(52)),
        shape = appShape(),
        colors = ButtonDefaults.buttonColors(
            containerColor = ink,
            contentColor = MaterialTheme.colorScheme.surface
        )
    ) { Text(label, fontFamily = sans, fontSize = 16.sp) }
}

@Composable fun Item(label: String, detail: String = "", action: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = action).heightIn(min = targetHeight(56)).padding(vertical = 12.dp * densityFactor(LocalPrefs.current)), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            SelectionContainer { Text(label, fontFamily = serif, fontSize = 20.sp, lineHeight = 27.sp) }
            if (detail.isNotBlank()) Meta(detail)
        }
        Text("›", color = quiet, fontSize = 23.sp)
    }
    HorizontalDivider()
}

@Composable fun Field(label: String, value: String, lines: Int = 1, change: (String) -> Unit) {
    val prefs = LocalPrefs.current
    OutlinedTextField(
        value, change, Modifier.fillMaxWidth().padding(vertical = 6.dp),
        label = { Text(label, fontFamily = sans) }, shape = appShape(), singleLine = lines == 1,
        keyboardOptions = KeyboardOptions(imeAction = if (lines == 1) ImeAction.Done else ImeAction.Default),
        minLines = lines,
        textStyle = if (lines > 1) writingStyle(prefs) else LocalTextStyle.current
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Choices(items: List<String>, current: String, choose: (String) -> Unit) {
    FlowRow(
        modifier = Modifier.padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { label ->
            FilterChip(
                label in current.split("|"),
                { choose(label) },
                { Text(label, fontFamily = sans) },
                Modifier.heightIn(min = targetHeight(48)),
                shape = appShape()
            )
        }
    }
}

@Composable fun SwitchRow(text: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = targetHeight(52))
            .toggleable(value = on, role = Role.Switch, onValueChange = change),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text, Modifier.weight(1f), fontFamily = sans)
        Switch(on, onCheckedChange = null)
    }
}

@Composable fun ClockPicker(label: String, time: String, change: (String) -> Unit) {
    val ctx = LocalContext.current
    Link("$label · $time") {
        val t = LocalTime.parse(time)
        android.app.TimePickerDialog(ctx, { _, h, m -> change(LocalTime.of(h, m).toString()) }, t.hour, t.minute, true).show()
    }
}

private fun paperColor(mode: String, dark: Boolean, tone: String?) = when {
    mode == "OLED" -> Color.Black
    mode == "Sepia" -> Color(0xfff6e8cb)
    dark && tone == "Cool" -> Color(0xff202630)
    dark && tone == "Warm" -> Color(0xff302620)
    dark && tone == "Neutral" -> Color(0xff242424)
    dark -> Color(0xff262624)
    tone == "Cool" -> Color(0xfff1f6fa)
    tone == "Warm" -> Color(0xfffff4df)
    tone == "Neutral" -> Color.White
    else -> Color(0xfffaf9f5)
}
