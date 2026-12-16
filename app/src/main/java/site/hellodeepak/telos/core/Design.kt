package site.hellodeepak.telos

import android.content.Intent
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

val serif = FontFamily(Font(R.font.sourceserif4))
val sans = FontFamily(Font(R.font.inter))
val ink @Composable get() = MaterialTheme.colorScheme.onSurface
val quiet @Composable get() = MaterialTheme.colorScheme.onSurfaceVariant
val accent @Composable get() = MaterialTheme.colorScheme.primary

@Composable fun Paper(mode: String, body: @Composable () -> Unit) {
    val dark = mode == "OLED" || mode == "Charcoal" || mode == "System" && isSystemInDarkTheme()
    val bg = when {
        mode == "OLED" -> Color.Black
        dark -> Color(0xff262624)
        else -> Color(0xfffaf9f5)
    }
    val fg = if (dark) Color(0xfff0efea) else Color(0xff232320)
    val muted = if (dark) Color(0xffc2c0b6) else Color(0xff62625b)
    val clay = if (dark) Color(0xfff59b7a) else Color(0xffa9462a)
    val soft = if (dark) Color(0xff393937) else Color(0xfff0eee6)
    val colors = (if (dark) darkColorScheme() else lightColorScheme()).copy(primary = clay, onPrimary = bg, surface = bg, background = bg, onSurface = fg, onBackground = fg, onSurfaceVariant = muted, surfaceVariant = soft, secondaryContainer = soft, onSecondaryContainer = fg, surfaceContainer = soft, surfaceContainerHigh = soft, outlineVariant = if (dark) Color(0xff484845) else Color(0xffe5e3da))
    MaterialTheme(colorScheme = colors, typography = Typography(bodyLarge = TextStyle(fontFamily = sans, fontSize = 16.sp, lineHeight = 24.sp))) {
        Surface(Modifier.fillMaxSize(), color = bg, content = body)
    }
}

@Composable fun Gap(n: Int = 16) = Spacer(Modifier.height(n.dp))

@Composable fun Title(text: String, n: Int = 32) {
    Text(text, Modifier.semantics { heading() }, color = ink, fontFamily = serif, fontSize = n.sp, lineHeight = (n + 8).sp)
    Gap(12)
}

@Composable fun Prose(text: String, n: Int = 19, line: Int = n + 11, family: FontFamily = serif) {
    Text(text, color = ink, fontFamily = family, fontSize = n.sp, lineHeight = line.sp)
    Gap(12)
}

@Composable fun Meta(text: String, color: Color = quiet) {
    Text(text, fontFamily = sans, color = color, fontSize = 13.sp, lineHeight = 20.sp)
}

@Composable fun Section(text: String) {
    Gap(20)
    HorizontalDivider()
    Gap(24)
    Title(text, 23)
}

@Composable fun Link(label: String, action: () -> Unit) {
    TextButton(action, contentPadding = PaddingValues(horizontal = 6.dp), modifier = Modifier.sizeIn(minHeight = 48.dp, minWidth = 48.dp)) {
        Text(label, fontFamily = sans, fontSize = 15.sp)
    }
}

@Composable fun Primary(label: String, action: () -> Unit) {
    Button(action, Modifier.fillMaxWidth().heightIn(min = 52.dp), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.buttonColors(containerColor = ink, contentColor = MaterialTheme.colorScheme.surface)) { Text(label, fontFamily = sans, fontSize = 16.sp) }
}

@Composable fun Item(label: String, detail: String = "", action: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickable(onClick = action).heightIn(min = 56.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, fontFamily = serif, fontSize = 20.sp, lineHeight = 27.sp)
            if (detail.isNotBlank()) Meta(detail)
        }
        Text("›", color = quiet, fontSize = 23.sp)
    }
    HorizontalDivider()
}

@Composable fun Field(label: String, value: String, lines: Int = 1, change: (String) -> Unit) {
    OutlinedTextField(value, change, Modifier.fillMaxWidth().padding(vertical = 6.dp), label = { Text(label, fontFamily = sans) }, shape = RoundedCornerShape(12.dp), singleLine = lines == 1, keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = if (lines == 1) androidx.compose.ui.text.input.ImeAction.Done else androidx.compose.ui.text.input.ImeAction.Default), minLines = lines, textStyle = if (lines > 1) TextStyle(fontFamily = serif, fontSize = 18.sp, lineHeight = 29.sp) else LocalTextStyle.current)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Choices(items: List<String>, current: String, choose: (String) -> Unit) {
    FlowRow(
        modifier = Modifier.padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { label -> FilterChip(label in current.split("|"), { choose(label) }, { Text(label, fontFamily = sans) }, Modifier.heightIn(min = 48.dp), shape = RoundedCornerShape(12.dp)) }
    }
}

@Composable fun SwitchRow(text: String, on: Boolean, change: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), fontFamily = sans)
        Switch(on, change)
    }
}

@Composable fun ClockPicker(label: String, time: String, change: (String) -> Unit) {
    val ctx = LocalContext.current
    Link("$label · $time") {
        val t = LocalTime.parse(time)
        android.app.TimePickerDialog(ctx, { _, h, m -> change(LocalTime.of(h, m).toString()) }, t.hour, t.minute, true).show()
    }
}
