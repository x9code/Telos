package site.hellodeepak.telos

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerInputScope
import kotlin.math.abs
import kotlin.math.roundToInt

private const val HALF = .5f
private const val FRONT_STIFFNESS = 560f
private const val REAR_STIFFNESS = 245f
private const val DAMPING = .77f
private const val MAX_LAG = .36f
private const val REST_WIDTH = 1.07f
private const val REST_HEIGHT = 1.04f
private const val STRETCH = .64f
private const val SQUASH = .11f

internal fun lensSpring(
    still: Boolean,
    dragging: Boolean,
    leading: Boolean,
    prefs: State?
): FiniteAnimationSpec<Float> = if (still || dragging) {
    snap()
} else {
    spring(
        dampingRatio = 1f - (1f - DAMPING) * prefs.level("bounce"),
        stiffness = (if (leading) FRONT_STIFFNESS else REAR_STIFFNESS) * prefs.speed() * prefs.speed()
    )
}

internal class TabGesture {
    var finger by mutableStateOf<Float?>(null)
        private set
    val dragging get() = finger != null

    suspend fun track(scope: PointerInputScope, rtl: Boolean, commit: (Int) -> Unit) {
        fun follow(x: Float) {
            val width = scope.size.width.coerceAtLeast(1)
            val distance = if (rtl) width - x else x
            finger = (distance * tabs.size / width - HALF).coerceIn(0f, tabs.size - 1f)
        }
        try {
            scope.detectHorizontalDragGestures(
                onDragStart = { follow(it.x) },
                onDragCancel = { finger = null },
                onDragEnd = {
                    val destination = finger?.roundToInt()
                    finger = null
                    if (destination != null) commit(destination)
                }
            ) { change, _ ->
                change.consume()
                follow(change.position.x)
            }
        } finally {
            finger = null
        }
    }
}

internal data class LensMotion(val center: Float, val stretch: Float) {
    companion object {
        fun follow(front: Float, rear: Float, finger: Float?): LensMotion {
            val position = finger ?: (front + rear) * HALF
            val tension = if (finger != null) abs(finger - finger.roundToInt()) / HALF else abs(front - rear) / MAX_LAG
            return LensMotion(position, tension.coerceIn(0f, 1f))
        }
    }

    fun bounds(width: Float, height: Float, count: Int, rtl: Boolean, scale: Float = 1f): Rect {
        val cell = width / count
        val slot = if (rtl) count - 1 - center else center
        val x = (slot + HALF) * cell
        val radius = cell * (REST_WIDTH * scale + stretch * STRETCH) * HALF
        val h = height * (REST_HEIGHT * scale - stretch * SQUASH) * HALF
        val overhang = cell * (REST_WIDTH * scale - 1f) * HALF
        return Rect(
            (x - radius).coerceAtLeast(-overhang),
            height * HALF - h,
            (x + radius).coerceAtMost(width + overhang),
            height * HALF + h
        )
    }
}
