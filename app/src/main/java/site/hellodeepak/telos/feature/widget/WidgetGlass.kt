@file:Suppress("InvalidPackageDeclaration", "MagicNumber")

package site.hellodeepak.telos

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.os.Build
import android.view.WindowManager
import androidx.core.graphics.ColorUtils
import androidx.core.graphics.createBitmap
import kotlin.math.sqrt

internal const val GLASS_PAPER = "Liquid Glass"
internal const val SOFT_GLASS = "Soft Glass"
internal val glassPapers = listOf(GLASS_PAPER, SOFT_GLASS)
internal val Style.isGlass get() = theme in glassPapers
internal val Style.translucentPaper get() = isGlass || theme == "Transparent"
internal const val MAX_WIDGET_SIZES = 16

internal fun widgetAlpha(percent: Int) = (percent.coerceIn(0, 100) * 255 / 100)

internal fun Style.selectPaper(name: String): Style = when {
    theme == name -> this
    name in glassPapers && translucentPaper -> copy(theme = name)
    name == SOFT_GLASS -> copy(theme = name, opacity = 18, light = true)
    name == GLASS_PAPER -> copy(theme = name, opacity = 38, light = true)
    name == "Transparent" -> copy(theme = name, opacity = 30)
    else -> copy(theme = name, opacity = 100)
}

// Both the mask and the optical rim use the same continuous corner contour.
internal fun lensPath(w: Float, h: Float, radius: String, inset: Float, unit: Float = 1f): Path {
    val extent = when (radius) {
        "Square" -> 0f
        "Round" -> 56f
        else -> 34f
    }
    val r = (minOf(extent * unit, w / 2, h / 2) - inset).coerceAtLeast(0f)
    val k = r * .29f
    val right = w - inset
    val bottom = h - inset
    return Path().apply {
        moveTo(inset + r, inset)
        lineTo(right - r, inset)
        cubicTo(right - k, inset, right, inset + k, right, inset + r)
        lineTo(right, bottom - r)
        cubicTo(right, bottom - k, right - k, bottom, right - r, bottom)
        lineTo(inset + r, bottom)
        cubicTo(inset + k, bottom, inset, bottom - k, inset, bottom - r)
        lineTo(inset, inset + r)
        cubicTo(inset, inset + k, inset + k, inset, inset + r, inset)
        close()
    }
}

internal data class GlassMaterial(val mask: Bitmap, val reflections: Bitmap)

internal fun Context.glassMaterial(
    width: Int,
    height: Int,
    style: Style,
    wallpaper: WidgetWallpaper?,
    variants: Int
): GlassMaterial {
    val metrics = resources.displayMetrics
    val pixels = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && isUiContext) {
        val bounds = (getSystemService(Context.WINDOW_SERVICE) as WindowManager).currentWindowMetrics.bounds
        bounds.width().toFloat() * bounds.height()
    } else {
        metrics.widthPixels.toFloat() * metrics.heightPixels
    }
    val w = width.coerceAtLeast(1).toFloat()
    val h = height.coerceAtLeast(1).toFloat()
    // Reserve a third of the host bitmap budget for other resources and rounding.
    val scale = minOf(3f, sqrt(pixels / (2 * variants.coerceIn(1, MAX_WIDGET_SIZES)) / (w * h)))
    fun layer(draw: Canvas.() -> Unit): Bitmap {
        val bitmap = createBitmap((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
        Canvas(bitmap).apply {
            scale(bitmap.width / w, bitmap.height / h)
            draw()
        }
        return bitmap
    }
    val shape = lensPath(w, h, style.radius, 2f)
    val mask = layer { drawPath(shape, Paint(Paint.ANTI_ALIAS_FLAG)) }
    val reflections = layer { drawLens(w, h, style, shape, wallpaper) }
    return GlassMaterial(mask, reflections)
}

private fun Canvas.drawLens(w: Float, h: Float, style: Style, shape: Path, colors: WidgetWallpaper?) {
    val soft = style.theme == SOFT_GLASS
    val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    val primary = colors?.primary ?: if (style.light) 0xff262624.toInt() else 0xfffaf9f5.toInt()
    val secondary = colors?.secondary ?: primary
    // The launcher exposes wallpaper colors, not the pixels behind each letter. Keep
    // some separation over local highlights even when the paper itself is transparent.
    if (!soft && style.adaptive) {
        paint.color = if (style.light) 0x38000000 else 0x30ffffff
        drawPath(shape, paint)
        paint.color = Color.WHITE
    }
    paint.shader = if (soft) {
        diffusePaper(primary, secondary, w, h, style.light)
    } else {
        clearPaper(w, h)
    }
    drawPath(shape, paint)
    if (!soft && style.glassTint) {
        paint.shader = null
        paint.color = ColorUtils.setAlphaComponent(ColorUtils.blendARGB(primary, 0xffa9462a.toInt(), .48f), 72)
        drawPath(shape, paint)
    }

    // A single specular edge follows the mask. Inset strokes read as additional borders.
    val gleam = ColorUtils.blendARGB(secondary, -1, .78f)
    paint.color = -1
    paint.style = Paint.Style.STROKE
    // With many size variants, the host bitmap budget can shrink the rim below
    // the rasterizer's coverage threshold. Keep a single subpixel highlight.
    val pixelsPerDp = minOf(width / w, height / h)
    paint.strokeWidth = maxOf(if (soft) .65f else .9f, .55f / pixelsPerDp)
    paint.shader = LinearGradient(
        w * .06f,
        0f,
        w * .94f,
        h,
        intArrayOf(
            ColorUtils.setAlphaComponent(gleam, if (soft) 155 else 220),
            0x22ffffff,
            if (soft) 0x100d0906 else 0x320d0906,
            0x08ffffff,
            ColorUtils.setAlphaComponent(gleam, if (soft) 80 else 132)
        ),
        floatArrayOf(0f, .32f, .65f, .82f, 1f),
        Shader.TileMode.CLAMP
    )
    drawPath(shape, paint)
}

private fun clearPaper(w: Float, h: Float) = LinearGradient(
    0f,
    0f,
    w * .18f,
    h,
    intArrayOf(0x29ffffff, 0x06ffffff, 0x00ffffff, 0x0e101014),
    floatArrayOf(0f, .21f, .6f, 1f),
    Shader.TileMode.CLAMP
)

// RemoteViews has a palette, not the wallpaper pixels. Diffuse the two dominant colors
// across the whole surface so fine detail behind the quote recedes as intensity rises.
private fun diffusePaper(primary: Int, secondary: Int, w: Float, h: Float, light: Boolean): LinearGradient {
    val base = ColorUtils.blendARGB(primary, secondary, .25f)
    val neutral = if (light) 0xff262624.toInt() else 0xfffaf9f5.toInt()
    val wash = ColorUtils.blendARGB(base, neutral, .16f)
    val top = ColorUtils.blendARGB(wash, -1, .08f)
    val bottom = ColorUtils.blendARGB(wash, secondary, .16f)
    return LinearGradient(
        0f,
        0f,
        w * .60f,
        h,
        intArrayOf(
            ColorUtils.setAlphaComponent(top, 176),
            ColorUtils.setAlphaComponent(wash, 150),
            ColorUtils.setAlphaComponent(bottom, 165)
        ),
        floatArrayOf(0f, .55f, 1f),
        Shader.TileMode.CLAMP
    )
}
