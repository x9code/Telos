@file:Suppress("InvalidPackageDeclaration", "MagicNumber")

package site.hellodeepak.telos

import android.graphics.LinearGradient
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

// Only the palette-backed preview is a live surface. Keep all text above the shader.
@Composable
internal fun Modifier.lensTouch(style: Style, still: Boolean, wallpaper: WidgetWallpaper?): Modifier {
    if (!style.isGlass || still) return this
    var down by remember { mutableStateOf(false) }
    var touch by remember { mutableStateOf(Offset.Zero) }
    val pressure by animateFloatAsState(if (down) 1f else 0f, spring(.87f, 440f), label = "Lens press")
    val lens = remember(wallpaper) { previewShader(wallpaper) }
    return pointerInput(Unit) {
        awaitEachGesture {
            touch = awaitFirstDown(false, PointerEventPass.Initial).position
            down = true
            try {
                do {
                    val pointer = awaitPointerEvent(PointerEventPass.Initial).changes.first()
                    touch = pointer.position
                } while (pointer.pressed)
            } finally {
                down = false
            }
        }
    }.graphicsLayer {
        scaleX = 1f - .012f * pressure
        scaleY = 1f - .026f * pressure
    }.drawWithCache {
        val outline = lensPath(size.width, size.height, style.radius, 2f * density, density).asComposePath()
        val radius = when (style.radius) {
            "Square" -> 0f
            "Round" -> 56f
            else -> 34f
        }
        if (Build.VERSION.SDK_INT >= 33) lens?.resize(size.width, size.height, density, radius)
        onDrawBehind {
            val power = style.glassIntensity / 100f
            clipPath(outline) {
                val hardware = pressure > 0f && drawContext.canvas.nativeCanvas.isHardwareAccelerated
                if (Build.VERSION.SDK_INT >= 33 && lens != null && hardware) {
                    drawRect(lens.material(power, pressure, touch))
                } else if (pressure > 0f) {
                    val color = Color.White.copy(alpha = .18f * power * pressure)
                    drawRect(Brush.radialGradient(listOf(color, Color.Transparent), touch, size.minDimension))
                }
            }
        }
    }
}

private fun previewShader(wallpaper: WidgetWallpaper?): PreviewLens? {
    if (Build.VERSION.SDK_INT < 33 || wallpaper == null) return null
    return runCatching { PreviewLens(wallpaper) }.getOrNull()
}

@RequiresApi(33)
internal class PreviewLens(private val colors: WidgetWallpaper) {
    private val shader = RuntimeShader(OPTICS)
    private val brush = ShaderBrush(shader)

    fun resize(width: Float, height: Float, density: Float, corner: Float) {
        val pad = 14f * density
        val clamp = Shader.TileMode.CLAMP
        val field = LinearGradient(-pad, -pad, width + pad, height + pad, colors.primary, colors.secondary, clamp)
        shader.setInputShader("backdrop", field)
        shader.setFloatUniform("bounds", width / 2f, height / 2f)
        shader.setFloatUniform("unit", density)
        shader.setFloatUniform("corner", corner * density)
    }

    fun material(strength: Float, press: Float, point: Offset): Brush {
        shader.setFloatUniform("finger", point.x, point.y)
        shader.setFloatUniform("amount", strength, press)
        return brush
    }
}

private const val OPTICS = """
uniform shader backdrop;
uniform float2 bounds;
uniform float2 finger;
uniform float2 amount;
uniform float unit;
uniform float corner;
half4 main(float2 p) {
    float2 d = p - bounds;
    float r = min(corner, min(bounds.x, bounds.y));
    float2 q = abs(d) - bounds + r;
    float2 v = max(q, 0.0);
    float dist = r - length(v) - min(0.0, max(q.x, q.y)) - 2.0*unit;
    float2 n = sign(d) * (length(v) > 0.01 ? normalize(v) :
        (q.x > q.y ? float2(1,0) : float2(0,1)));
    float edge = 1.0 - smoothstep(0.0, 10.0*unit, dist);
    float hit = amount.y * exp(-length(p - finger) / (55.0*unit));
    float bend = edge * edge * unit * amount.x * (9.0 + 5.0*hit);
    float2 uv = p - n*bend;
    half4 surface = (backdrop.eval(uv - n*bend*.15) + backdrop.eval(uv + n*bend*.15))*.5;
    float glint = amount.x * hit * (0.24 + edge*.5);
    return mix(surface, half4(1.0), glint);
}
"""
