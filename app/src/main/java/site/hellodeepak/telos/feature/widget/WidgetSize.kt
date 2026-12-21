@file:Suppress("InvalidPackageDeclaration", "MagicNumber")

package site.hellodeepak.telos

import android.appwidget.AppWidgetManager
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.abs
import kotlin.math.roundToInt

internal data class WidgetSize(val width: Int, val height: Int) {
    val format get() = when {
        height < 90 -> "Strip"
        width < 210 -> "Compact"
        height >= 185 -> "Large"
        else -> "Medium"
    }
}

internal val previewSizes = listOf(
    WidgetSize(360, 64),
    WidgetSize(150, 150),
    WidgetSize(360, 132),
    WidgetSize(360, 285)
).associateBy { it.format }

@Suppress("DEPRECATION")
internal fun Bundle.widgetSizes(): List<SizeF> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return emptyList()
    return getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES).orEmpty()
        .filter { it.width >= 1 && it.height >= 1 }.distinct().take(MAX_WIDGET_SIZES)
}

internal fun Bundle.legacySize(landscape: Boolean): WidgetSize {
    val w = getInt(
        if (landscape) AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH else AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH
    )
    val h = getInt(
        if (landscape) AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT else AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT
    )
    return WidgetSize(w.takeIf { it > 0 } ?: 260, h.takeIf { it > 0 } ?: 120)
}

internal fun Bundle.currentWidgetSize(landscape: Boolean): WidgetSize {
    val options = widgetSizes().map { WidgetSize(it.width.toInt(), it.height.toInt()) }
    val fallback = legacySize(landscape)
    if (options.isEmpty()) return fallback
    // The host supplies a set of layouts, not an ordered portrait/landscape pair.
    val target = if (getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH) > 0) {
        fallback
    } else {
        options.minBy { if (landscape) -it.width else it.width }
    }
    return options.minBy { abs(it.width - target.width) + abs(it.height - target.height) }
}

// Measure the RemoteViews at launcher size first. Shrink the completed view to fit the editor,
// preserving the same line wrapping and visible controls even with custom in-app text scaling.
internal fun Modifier.previewAt(size: WidgetSize, density: Float) = layout { measurable, constraints ->
    val width = (size.width * density).roundToInt().coerceAtLeast(1)
    val height = (size.height * density).roundToInt().coerceAtLeast(1)
    val child = measurable.measure(Constraints.fixed(width, height))
    val scale = minOf(1f, constraints.maxWidth.toFloat() / width, constraints.maxHeight.toFloat() / height)
    layout((width * scale).roundToInt(), (height * scale).roundToInt()) {
        child.placeWithLayer(0, 0) {
            transformOrigin = TransformOrigin(0f, 0f)
            scaleX = scale
            scaleY = scale
        }
    }
}
