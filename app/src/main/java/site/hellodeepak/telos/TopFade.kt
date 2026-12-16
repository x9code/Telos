package site.hellodeepak.telos

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp

private val edgeHeight = 32.dp

// Read scroll offsets while drawing. No overlay view, extra insets or per-frame recomposition.
@Composable
private fun Modifier.softTop(distance: () -> Int): Modifier {
    val prefs = LocalPrefs.current
    if (prefs?.has("contrast") == true || prefs?.has("opaque") == true) return this
    val paper = MaterialTheme.colorScheme.surface
    return drawWithCache {
        val height = minOf(edgeHeight.toPx(), size.height / 2)
        val gradient = Brush.verticalGradient(
            colors = listOf(
                paper,
                paper.copy(alpha = .8f),
                paper.copy(alpha = .4f),
                paper.copy(alpha = .1f),
                paper.copy(alpha = 0f)
            ),
            endY = height.coerceAtLeast(1f)
        )
        onDrawWithContent {
            drawContent()
            val pixels = distance()
            if (pixels > 0 && height > 0f) {
                val strength = (pixels / height).coerceAtMost(1f)
                drawRect(gradient, size = Size(size.width, height), alpha = strength)
            }
        }
    }
}

@Composable
internal fun Modifier.pageScroll(state: ScrollState = rememberScrollState()): Modifier {
    val edge = softTop { state.value }
    return edge.verticalScroll(state)
}

@Suppress("FunctionNaming")
@Composable
internal fun PageList(
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    contentPadding: PaddingValues = pagePadding(),
    content: LazyListScope.() -> Unit
) {
    val edge = modifier.softTop {
        if (state.firstVisibleItemIndex > 0) Int.MAX_VALUE else state.firstVisibleItemScrollOffset
    }
    LazyColumn(edge, state = state, contentPadding = contentPadding, content = content)
}
