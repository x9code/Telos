// Compose uses PascalCase and the shared Telos package across feature directories.
@file:Suppress("InvalidPackageDeclaration", "WildcardImport", "FunctionNaming")

package site.hellodeepak.telos

import android.view.WindowManager
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

internal fun State.readingStyle(indent: Boolean = true, verse: Boolean = false): TextStyle {
    val assist = has("assist")
    val indented = indent && !verse && !has("noIndent")
    return TextStyle(
        fontWeight = readingWeight(),
        letterSpacing = readingSpacing(assist),
        textAlign = when {
            assist || verse -> TextAlign.Start
            pref("align") == "Justified" -> TextAlign.Justify
            pref("align") == "Center" -> TextAlign.Center
            else -> TextAlign.Start
        },
        textIndent = TextIndent(if (indented && pref("align") != "Center") number("size").sp else 0.sp),
        lineBreak = LineBreak.Paragraph,
        hyphens = if (verse || has("noHyphen") || assist) Hyphens.None else Hyphens.Auto
    )
}

private const val ASSIST_LEADING = 5
internal fun State.lineSize() = number("size") + number("leading") + if (has("assist")) ASSIST_LEADING else 0

@Composable internal fun readingFont(s: State): FontFamily {
    val font = if (s.has("sans")) R.font.inter else R.font.sourceserif4
    return FontFamily(Font(font))
}

@Composable internal fun ReadingParagraph(text: String, s: State, size: Int = s.number("size")) {
    Text(
        text,
        Modifier.fillMaxWidth().padding(bottom = s.number("paragraph").dp),
        color = ink,
        fontFamily = readingFont(s),
        fontSize = size.sp,
        lineHeight = (s.lineSize() + size - s.number("size")).sp,
        style = s.readingStyle()
    )
}

@Composable internal fun ReadingSample(s: State) {
    val theme = s.pref("readerTheme").takeUnless { it == "App" } ?: s.appearance()
    Box(Modifier.fillMaxWidth().height(212.dp).clip(appShape())) {
        Paper(theme) {
            Column(
                Modifier.verticalScroll(rememberScrollState()).padding(
                    horizontal = s.number("margins").dp,
                    vertical = 16.dp
                )
            ) {
                Meta("Preview · " + s.book.chapter(s.today).name + " · paraphrase", accent)
                Gap()
                ReadingParagraph(s.today.text, s)
                ReadingParagraph(s.today.question, s)
            }
        }
    }
    Gap()
}

private fun State.readingWeight() = when {
    has("bold") || pref("weight") == "Bold" -> FontWeight.Bold
    pref("weight") == "Medium" -> FontWeight.Medium
    else -> FontWeight.Normal
}

private fun State.readingSpacing(assist: Boolean) = when {
    assist || pref("tracking") == "Wider" -> 1.sp
    pref("tracking") == "Wide" -> .5.sp
    else -> 0.sp
}

private const val WORDS_PER_MINUTE = 210
internal fun List<String>.estimatedMinutes(): Int {
    val words = sumOf { it.count { ch -> ch.isWhitespace() } + 1 }
    return ((words + WORDS_PER_MINUTE - 1) / WORDS_PER_MINUTE).coerceAtLeast(1)
}
