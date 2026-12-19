@file:Suppress("InvalidPackageDeclaration", "MagicNumber")

package site.hellodeepak.telos

import android.graphics.Paint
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
    private val strip = height < 90
    private val compact = width < 210
    private val large = height >= 185 && !compact
    private val basePadding = when {
        strip -> 4
        compact -> 12
        large -> 20
        else -> 15
    }
    val pad = (basePadding + style.padding).coerceIn(2, maxOf(2, height / 7))
    val side = maxOf(if (strip) 14 else pad, (width - 490) / 2)
    val label = when {
        strip -> 11
        large -> 14
        else -> 12
    }
    val gap = when {
        strip -> 2
        compact -> 6
        else -> 10
    }
    private val content = px(height - 2 * pad)
    private val oneLine = sp(14) * 1.45f
    private val bylineHeight = maxOf(px(16).toFloat(), sp(label) * 1.35f) + px(gap)
    val byline = content >= bylineHeight + oneLine
    val actions = large && height >= 235 && tile.canSave && (style.reflect || style.bookmark) &&
        content >= px(54 + 48) + oneLine * 2
    val profile = large && height >= 235 && tile.canSave
    private val remaining = content - (if (actions) px(54) else 0) - when {
        profile -> maxOf(bylineHeight, px(48).toFloat())
        byline -> bylineHeight
        else -> 0f
    }
    private val headerHeight = maxOf(px(20).toFloat(), sp(11) * 1.4f) + px(12)
    val header = large && remaining >= headerHeight + 3 * oneLine
    val source = large && tile.canSave && style.source && remaining >= headerHeight + 4 * oneLine
    private val available = remaining - (if (header) headerHeight else 0f) - (if (source) sp(label) * 1.35f else 0f)
    private val textWidth = px(width - 2 * side).coerceAtLeast(1)
    private val desired = when {
        strip -> 16
        compact -> 18
        height >= 285 -> 30
        large -> 25
        else -> 22
    } + style.size

    fun measure(text: CharSequence): Pair<Int, Int> {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
        for (size in desired.coerceIn(14, 34) downTo 14) {
            paint.textSize = sp(size)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, textWidth)
                .setIncludePad(false).build()
            val lines = (0 until layout.lineCount).count { layout.getLineBottom(it) <= available }.coerceAtLeast(1)
            if (lines >= layout.lineCount || size == 14) return size to lines
        }
        return 14 to 1
    }
}
