package site.hellodeepak.telos

import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

private val margin = 10.dp
private const val PREVIEW_DENSITY = 3f

// The shader samples only the magnified tab artwork. A small margin lets the
// curved rim and its shadow extend beyond the track without being cropped.
@Composable
internal fun Modifier.glassLens(
    shell: Color,
    dark: Boolean,
    width: Dp,
    height: Dp,
    motion: () -> LensMotion
): Modifier {
    val prefs = LocalPrefs.current
    val style = prefs?.pref("barStyle") ?: "Clear Liquid Glass"
    val scale = prefs.percent("bubble")
    return if (style == "Clear Liquid Glass" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        LocalView.current.isHardwareAccelerated
    ) {
        requiredSize(width + margin * 2, height + margin * 2)
            .refract(dark, motion, prefs, scale)
            .background(MaterialTheme.colorScheme.surface)
            .padding(margin)
            .background(shell, CircleShape)
    } else {
        neutralLens(shell, dark, motion, scale, prefs)
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Modifier.refract(dark: Boolean, motion: () -> LensMotion, prefs: State?, scale: Float): Modifier {
    val shader = remember { RuntimeShader(CLEAR_GLASS) }
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    return graphicsLayer {
        val pad = margin.roundToPx().toFloat()
        val state = motion()
        val lens = state.bounds(size.width - pad * 2, size.height - pad * 2, tabs.size, rtl, scale)
        shader.setFloatUniform("bounds", lens.left + pad, lens.top + pad, lens.right + pad, lens.bottom + pad)
        shader.setFloatUniform("unitPx", density / PREVIEW_DENSITY)
        shader.setFloatUniform("position", state.center)
        shader.setFloatUniform("power", prefs.level("shine"), prefs.level("bend"))
        shader.setFloatUniform("night", if (dark) 1f else 0f)
        renderEffect = RenderEffect.createRuntimeShaderEffect(shader, "strip").asComposeRenderEffect()
    }
}

// Distance to the rounded edge controls both the bend and the reflections.
// All three channels sample exactly the same point to keep the glass clear.
private const val CLEAR_GLASS = """
uniform shader strip;
uniform float4 bounds;
uniform float unitPx;
uniform float position;
uniform float night;
uniform float2 power;

half4 main(float2 xy) {
    float2 extent = (bounds.zw - bounds.xy) * 0.5;
    float radius = min(extent.x, extent.y);
    float2 center = bounds.xy + extent;
    float2 delta = xy - center;
    float2 segment = max(extent - radius, float2(0.0));
    float2 v = delta - clamp(delta, -segment, segment);
    float dist = length(v);
    float d = (radius - dist) / unitPx;
    if (d < -16.0) return half4(0.0);
    float2 n = v / max(dist, 0.001);
    if (d < -0.5) {
        float a = (0.065 + 0.049 * n.y) * exp(d / 6.0);
        return half4(0.0, 0.0, 0.0, a);
    }

    float edge = exp(-max(0.0, d) / 8.0);
    float bend = (14.0 + 5.0 * abs(n.y)) * edge
        - 1.3 * exp(-(d - 12.0) * (d - 12.0) / 70.0);
    float3 rgb = strip.eval(xy + n * (bend * unitPx * power.y)).rgb;
    float side = dot(n, float2(0.87, 0.54));
    float shine = 0.5 + 0.5 * cos(5.6 * side + 1.5 * position);
    float hot = pow(abs(dot(n, float2(0.53, 0.85))), 12.0);
    float slope = abs(n.y) * smoothstep(0.0, 0.5 * radius, dist);
    float gloss = mix(0.048, 0.069, night) * (0.62 + 0.38 * slope)
        + 0.18 * hot * exp(-d / 11.0);
    float depth = mix(0.11, 0.52, night) * exp(-(d - 5.0) * (d - 5.0) / 22.0)
        * (0.22 + 0.78 * abs(n.y));
    float rim = (0.4 + 0.39 * shine + 0.23 * hot) * exp(-(d - 0.9) * (d - 0.9) / 1.65)
        + 0.24 * exp(-(d - 2.3) * (d - 2.3) / 4.2);
    rgb = mix(rgb, float3(1.0), gloss * power.x) * (1.0 - depth * power.x);
    rgb = mix(rgb, float3(1.0), min(rim * power.x, 0.98));
    return half4(rgb, 1.0) * clamp(d * unitPx + 0.5, 0.0, 1.0);
}
"""

// Older Android versions keep the same motion, highlight and touch targets.
private fun Modifier.neutralLens(
    shell: Color,
    dark: Boolean,
    motion: () -> LensMotion,
    scale: Float,
    prefs: State?
) = drawWithCache {
    val style = prefs?.pref("barStyle") ?: "Clear Liquid Glass"
    val shineLevel = prefs.level("shine")
    val lens = motion().bounds(size.width, size.height, tabs.size, layoutDirection == LayoutDirection.Rtl, scale)
    val radius = CornerRadius(lens.size.minDimension / 2)
    val path = Path().apply { addRoundRect(RoundRect(lens, radius)) }
    val shine = Color.White.copy(alpha = .88f)
    val shade = Color.White.copy(alpha = .35f)
    val rim = Brush.linearGradient(listOf(shine, shade, shine, shade, shine), lens.topLeft, lens.bottomRight)
    val bevel = Stroke(4.dp.toPx())
    val border = Stroke(1.dp.toPx())
    val shadow = Color.Black.copy(alpha = if (dark) .2f else .07f)
    onDrawWithContent {
        if (style != "Minimal") drawRoundRect(shadow, lens.topLeft + Offset(0f, 2.dp.toPx()), lens.size, radius)
        drawPath(path, shell.copy(alpha = 1f))
        if (style == "Solid") drawPath(path, if (dark) Color.White else Color.Black, alpha = .12f)
        clipPath(path) {
            this@onDrawWithContent.drawContent()
            if (style.endsWith("Glass")) {
                drawPath(path, Color.White, alpha = if (style == "Frosted Glass") .16f else .06f)
                drawPath(path, shadow, style = bevel)
            }
        }
        if (style.endsWith("Glass")) drawPath(path, rim, alpha = shineLevel.coerceAtMost(1f), style = border)
    }
}
