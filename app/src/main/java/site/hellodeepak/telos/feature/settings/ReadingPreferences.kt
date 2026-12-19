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

internal fun String.readingRoute() = startsWith("volume:") || startsWith("lesson-") ||
    startsWith("passage:") || matches(Regex("study:[mr][0-9]+(:[0-9]+)?"))
internal fun String.privateRoute() = this == "Journal" || this == "Archive" || startsWith("edit:") ||
    this == "Backup" ||
    this == "prefs-journal" || this == "prefs-backup"

@Composable internal fun PageEnvironment(page: String, s: State, vm: Session, content: @Composable () -> Unit) {
    val sensitive = page.privateRoute()
    val reading = page.readingRoute()
    val activity = LocalActivity.current as? MainActivity
    if (sensitive && activity != null) {
        DisposableEffect(activity) {
            activity.protect(true)
            onDispose { activity.protect(false) }
        }
    }
    val theme = when {
        reading -> s.pref("readerTheme")
        sensitive && (page.startsWith("edit:") || page in listOf("Journal", "Archive")) -> s.pref("journalTheme")
        else -> "App"
    }
    if (reading && activity != null) ReaderWindow(activity, s, vm)
    CompositionLocalProvider(LocalReading provides reading) {
        if (theme == "App") content() else Paper(theme, body = content)
    }
}

@Composable private fun ReaderWindow(activity: MainActivity, s: State, vm: Session) {
    ReadingMinutes(s, vm)
    val brightness = s.number("brightness")
    val awake = s.has("awake")
    val full = s.has("fullReader")
    DisposableEffect(activity, brightness, awake, full) {
        val window = activity.window
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        val original = window.attributes.screenBrightness
        if (brightness > 0) window.attributes = window.attributes.apply { screenBrightness = s.percent("brightness") }
        if (awake) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val oldBehavior = controller.systemBarsBehavior
        if (full) {
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        }
        onDispose {
            if (brightness > 0) window.attributes = window.attributes.apply { screenBrightness = original }
            if (awake) window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            if (full) {
                controller.show(WindowInsetsCompat.Type.systemBars())
                controller.systemBarsBehavior = oldBehavior
            }
        }
    }
}

@Composable private fun ReadingMinutes(s: State, vm: Session) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val track = s.trackMinutes()
    LaunchedEffect(lifecycle, track) {
        if (track) {
            lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
                while (true) {
                    delay(java.time.Duration.ofMinutes(1).toMillis())
                    vm.runOp {
                        val key = "minutes:" + LocalDate.now()
                        dao.put(Record(key, ((dao.read(key)?.toIntOrNull() ?: 0) + 1).toString()))
                    }
                }
            }
        }
    }
}

// Page by the visible reading area, retaining a line for orientation.
@Composable internal fun PageTurns(scroll: ScrollableState, viewport: () -> Int) {
    val s = LocalPrefs.current ?: return
    val activity = LocalActivity.current as? MainActivity
    val scope = rememberCoroutineScope()
    val reserve = with(LocalDensity.current) { (LocalTabBarInset.current + 40.dp).toPx() }
    val turn: (Int) -> Unit = { sign ->
        scope.launch { scroll.scrollBy((viewport() - reserve).coerceAtLeast(1f) * sign) }
    }
    val latest by rememberUpdatedState(turn)
    if (s.has("volumeKeys") && activity != null) {
        DisposableEffect(scroll) {
            val listener: (Int) -> Unit = { latest(it) }
            activity.pageTurn = listener
            onDispose { if (activity.pageTurn === listener) activity.pageTurn = null }
        }
    }
    if (s.pref("paging") == "Paginated") {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Link("‹ Previous") { turn(-1) }
            Link("Next ›") { turn(1) }
        }
    }
}

private fun State.trackMinutes() = !has("noTrack") && !has("noHistory") && (has("streaks") || number("goal") > 0)
