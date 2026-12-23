@file:Suppress("InvalidPackageDeclaration", "FunctionNaming", "MagicNumber")

package site.hellodeepak.telos

import android.content.res.Configuration
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
internal fun WithWidgetHome(content: @Composable (WidgetHome) -> Unit) {
    val ctx = LocalContext.current.applicationContext
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scope = rememberCoroutineScope()
    var home by remember { mutableStateOf<WidgetHome?>(null) }
    var failed by remember { mutableStateOf(false) }
    var retry by remember { mutableIntStateOf(0) }
    val prefs = LocalPrefs.current
    val records = remember(prefs?.rows) { prefs?.rows?.filter { it.id.startsWith("widget") } }
    LifecycleResumeEffect(landscape, records, retry) {
        val job = scope.launch {
            try {
                home = ctx.readWidgetHome(landscape)
                failed = false
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            }
        }
        onPauseOrDispose { job.cancel() }
    }
    val ready = home
    when {
        failed -> Column(Modifier.padding(20.dp)) {
            Meta("Couldn’t load home screen widgets.")
            Link("Try again") { retry++ }
        }
        ready == null -> Box(Modifier.padding(20.dp)) { Meta("Loading widgets…") }
        else -> content(ready)
    }
}

@Composable
internal fun rememberContent(style: Style): WidgetContent? {
    val repo = LocalContext.current.repo
    val request = Style(
        filter = style.filter,
        time = style.time,
        ownTime = style.ownTime,
        author = style.author,
        marks = style.marks,
        tap = style.tap
    )
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val current by produceState<WidgetContent?>(null, request, lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            value = withContext(Dispatchers.IO) { repo.widgetContent(request) }
        }
    }
    return current
}

private data class GlassKey(
    val size: WidgetSize,
    val variants: Int,
    val paper: String,
    val radius: String,
    val light: Boolean,
    val tinted: Boolean,
    val adaptive: Boolean,
    val wallpaper: WidgetWallpaper?
)

@Composable
internal fun WidgetPreview(
    copy: WidgetCopy,
    home: WidgetHome,
    content: WidgetContent?,
    modifier: Modifier,
    interactive: Boolean = true
) {
    val palette = home.wallpaper
    val fallback = MaterialTheme.colorScheme.surfaceVariant
    val colors = palette?.let { listOf(Color(it.primary), Color(it.secondary)) }
        ?: listOf(fallback, quiet.copy(alpha = .6f))
    val shape = RoundedCornerShape(22.dp)
    Box(
        modifier.clip(shape).background(Brush.linearGradient(colors)).padding(12.dp),
        contentAlignment = Alignment.Center
    ) {
        val density = LocalResources.current.displayMetrics.density
        Box(Modifier.previewAt(copy.size, density)) {
            if (content != null) {
                val frame = content.frame(0, home.sample(copy.style), home.theme, palette)
                PreviewSurface(copy, frame, !interactive || home.still || home.opaque)
            }
        }
    }
}

@Composable
private fun PreviewSurface(copy: WidgetCopy, frame: WidgetFrame, still: Boolean) {
    val ctx = LocalContext.current
    val size = copy.size
    val style = frame.style
    // Alpha is applied directly to the two mounted ImageViews. Type and spacing
    // adjustments reuse the lens bitmaps, which are the expensive part of a render.
    val base = frame.copy(style = style.copy(opacity = 100, glassIntensity = 100, interval = 0))
    val key = GlassKey(
        size,
        copy.variants,
        style.theme,
        style.radius,
        style.light,
        style.glassTint,
        style.adaptive,
        frame.wallpaper
    )
    val lens = remember(key) {
        lazy {
            if (style.isGlass) {
                ctx.glassMaterial(size.width, size.height, style, frame.wallpaper, copy.variants)
            } else {
                null
            }
        }
    }
    val views by produceState<RemoteViews?>(null, base, key) {
        value = withContext(Dispatchers.Default) {
            ctx.render(base.copy(material = lens.value), size.width, size.height, copy.variants)
        }
    }
    val rendered = views ?: return
    AndroidView(
        factory = { FrameLayout(it) },
        modifier = Modifier.fillMaxSize().lensTouch(style, still, frame.wallpaper)
            .clearAndSetSemantics { contentDescription = frame.tile.text + " " + frame.tile.by },
        update = { host ->
            val prior = host.tag as? RemoteViews
            if (prior !== rendered) {
                if (prior?.layoutId == rendered.layoutId && host.childCount == 1) {
                    rendered.reapply(host.context, host.getChildAt(0))
                } else {
                    val next = rendered.apply(host.context, host)
                    host.removeAllViews()
                    host.addView(next)
                }
                host.tag = rendered
            }
            host.findViewById<ImageView>(R.id.paper).imageAlpha = widgetAlpha(style.opacity)
            host.findViewById<ImageView>(R.id.glass).imageAlpha = widgetAlpha(style.glassIntensity)
        }
    )
}
