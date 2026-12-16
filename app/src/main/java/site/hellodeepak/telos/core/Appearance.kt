// UI dimensions, motion and color tokens are expressed directly at their call sites.
@file:Suppress("InvalidPackageDeclaration", "WildcardImport", "FunctionNaming", "MagicNumber")

package site.hellodeepak.telos

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.delay

internal fun tintFor(name: String?, dark: Boolean) = when (name) {
    "Sage" -> if (dark) Color(0xffa6d7bb) else Color(0xff30634f)
    "Ocean" -> if (dark) Color(0xff90caff) else Color(0xff1b5792)
    "Plum" -> if (dark) Color(0xffe5b6ee) else Color(0xff773983)
    "Amber" -> if (dark) Color(0xffffcf72) else Color(0xff855300)
    else -> if (dark) Color(0xfff59b7a) else Color(0xffa9462a)
}

internal fun densityFactor(s: State?) = when (s?.pref("density")) {
    "Compact" -> .75f
    "Spacious" -> 1.3f
    else -> 1f
}

@Composable internal fun targetHeight(min: Int) = if (LocalPrefs.current?.has("bigTargets") == true) {
    maxOf(
        62,
        min
    ).dp
} else {
    min.dp
}

@Composable internal fun appShape() = RoundedCornerShape(
    when (LocalPrefs.current?.pref("radius")) {
        "Square" -> 2.dp
        "Round" -> 26.dp
        else -> 13.dp
    }
)

@Composable internal fun writingStyle(s: State?): TextStyle {
    val n = s?.number("writingSize") ?: 18
    val family = when (s?.pref("writingFont")) {
        "Monospace" -> FontFamily.Monospace
        "Sans serif" -> sans
        else -> serif
    }
    return TextStyle(fontFamily = family, fontSize = n.sp, lineHeight = (n + 11).sp)
}

@Composable internal fun AppPaper(s: State?, body: @Composable () -> Unit) {
    val density = LocalDensity.current
    val scale = (s?.number("scale") ?: 100) / 100f
    val text = (s?.number("globalSize") ?: 100) / 100f
    val adjusted = Density(density.density * scale, density.fontScale * text)
    CompositionLocalProvider(LocalPrefs provides s, LocalDensity provides adjusted) {
        Paper(s?.appearance() ?: "System", body)
    }
}

@Composable internal fun ThemeSample(s: State) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, appShape()).padding(18.dp)) {
        Brand()
        Gap(8)
        Text("The art of living deliberately", fontFamily = serif, fontSize = 22.sp, lineHeight = 28.sp)
        Gap(6)
        Meta(s.appearance() + " · " + s.pref("accent"), accent)
    }
    Gap()
    Meta("Theme")
}

internal class IslandVisibility(
    val scroll: NestedScrollConnection,
    val offset: androidx.compose.runtime.State<Float>,
    val show: () -> Unit
)

@Composable internal fun rememberBarVisibility(enabled: Boolean, tab: String): IslandVisibility {
    val hidden = remember(tab, enabled) { mutableStateOf(false) }
    val offset = animateFloatAsState(
        if (hidden.value) 1f else 0f,
        androidx.compose.animation.core.tween(if (LocalPrefs.current?.motionOff() == true) 0 else 220),
        label = "Hide tabs"
    )
    LaunchedEffect(hidden.value) {
        if (hidden.value) {
            delay(2400)
            hidden.value = false
        }
    }
    return remember(tab, enabled) {
        val scroll = object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (enabled && source == NestedScrollSource.UserInput && kotlin.math.abs(consumed.y) > 2f) {
                    hidden.value = consumed.y < 0f
                }
                return Offset.Zero
            }
        }
        IslandVisibility(scroll, offset) { hidden.value = false }
    }
}

internal fun State?.level(key: String): Float = when (this?.pref(key)) {
    "Off" -> 0f
    "Low" -> .5f
    "High" -> 1.45f
    else -> 1f
}
internal fun State?.speed() = when (this?.pref("speed")) {
    "Fast" -> 1.5f
    "Slow" -> .65f
    else -> 1f
}
