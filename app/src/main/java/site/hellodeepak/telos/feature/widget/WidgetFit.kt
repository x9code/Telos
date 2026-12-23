@file:Suppress("InvalidPackageDeclaration", "MagicNumber")

package site.hellodeepak.telos

import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.DisplayMetrics
import android.util.TypedValue

/** Reserve real text and tap-target heights before fitting the passage to the launcher. */
internal class WidgetFit(
    private val metrics: DisplayMetrics,
    width: Int,
    height: Int,
    style: Style,
    tile: Tile
) {
    fun px(dp: Int) = (dp * metrics.density).toInt()
    private fun sp(size: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, size.toFloat(), metrics)
    private val format = WidgetSize(width, height).format
    private val strip = format == "Strip"
    private val compact = format == "Compact"
    private val large = format == "Large"
    private val basePadding = when {
        strip -> 5
        compact -> 12
        large -> 20
        else -> 15
    }
    val pad = (basePadding + style.padding).coerceIn(2, maxOf(2, height / 7))
    private val rim = if (style.isGlass) {
        if (compact || strip) 3 else 6
    } else {
        0
    }
    val side = maxOf((if (strip) 14 else pad) + rim, (width - 490) / 2)
    val label = when {
        strip || compact -> 11
        large -> 14
        else -> 12
    }
    val gap = when {
        strip -> if (height >= 72) 7 else 4
        compact -> 6
        else -> 10
    }
    private val oneLine = sp(14) * 1.45f
    private val inner = px(height - 2 * pad)
    val clockGap = if (large) 12 else 6
    private val innerWidth = px(width - 2 * side)
    private val normalClock = if (strip || compact) 12 else 15
    private fun rowHeight(size: Int) = maxOf(px(20).toFloat(), sp(size) * 1.4f) + px(clockGap)
    private val inline = strip || inner < rowHeight(normalClock) + oneLine

    // Budget for a two-digit hour and the AM/PM suffix. Never give the clock
    // the entire quote row, even in an unusually narrow launcher cell.
    private val clockUnits = if (style.showSeconds) 6.25f else 4.8f
    private val clockSpace = innerWidth - if (inline) sp(14) * 3 + px(8) else 0f
    private val fittingClock = (normalClock downTo 9).firstOrNull { sp(it) * clockUnits <= clockSpace }
    val clockFits = fittingClock != null
    val clockSp = fittingClock ?: normalClock
    private val clockRow = rowHeight(clockSp)
    private val shortClock = style.showTime && clockFits && inline
    val topClock = style.showTime && clockFits && !inline
    private val clockWidth = sp(clockSp) * clockUnits + px(8)
    private val content = inner - if (topClock) clockRow else 0f
    private val metadataHeight = if (shortClock) sp(maxOf(label, clockSp)) else sp(label)
    private val bylineHeight = maxOf(px(16).toFloat(), metadataHeight * 1.35f) + px(gap)
    val byline = content >= bylineHeight + oneLine
    val footerClock = shortClock && byline
    val inlineClock = shortClock && !byline
    val actions = large && height >= 235 && tile.canSave && (style.reflect || style.bookmark) &&
        content >= px(54 + 48) + oneLine * 2
    val profile = large && height >= 235 && tile.canSave
    private val remaining = content - (if (actions) px(54) else 0) - when {
        profile -> maxOf(bylineHeight, px(48).toFloat())
        byline -> bylineHeight
        else -> 0f
    }
    private val headerHeight = maxOf(px(20).toFloat(), sp(11) * 1.4f) + px(12)
    val header = if (topClock) {
        innerWidth >= clockWidth + px(28) + sp(11) * 8
    } else {
        val requested = (style.date || style.brand) && !compact && remaining >= headerHeight + 2 * oneLine
        !shortClock && (requested || (large && remaining >= headerHeight + 3 * oneLine))
    }
    val badge = compact && topClock && !header && innerWidth >= clockWidth + px(28)
    val miniIcon = !header && !badge && innerWidth - (if (footerClock) clockWidth else 0f) >= sp(label) * 14
    private val room = remaining - if (header && !topClock) headerHeight else 0f
    val source = byline && tile.canSave && style.source && room >= 2 * oneLine + sp(label) * 1.35f
    private val available = room - if (source) sp(label) * 1.35f else 0f
    private val textWidth = (innerWidth - if (inlineClock) clockWidth.toInt() else 0).coerceAtLeast(1)
    private val desired = when {
        strip -> if (height >= 72) 17 else 16
        compact -> 18
        height >= 285 -> 30
        large -> 25
        else -> 22
    } + style.size

    data class Passage(val size: Int, val lines: Int, val inset: Int, val complete: Boolean)

    fun measure(text: CharSequence, mark: CharSequence): Passage {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        for (size in desired.coerceIn(14, 34) downTo 14) {
            paint.textSize = sp(size)
            // Spend the existing gutter first. Only large type or tight padding costs body width.
            val advance = kotlin.math.ceil(Layout.getDesiredWidth(mark, paint)).toInt()
            val gutter = (px(side) - px(4)).coerceAtLeast(0)
            val inset = minOf(advance, gutter)
            val bodyWidth = (textWidth + inset - advance).coerceAtLeast(1)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, bodyWidth)
                .setIncludePad(false).build()
            val lines = (0 until layout.lineCount).count { layout.getLineBottom(it) <= available }.coerceAtLeast(1)
            if (lines >= layout.lineCount || size == 14) return Passage(size, lines, inset, lines >= layout.lineCount)
        }
        error("Minimum text size was not measured")
    }
}
