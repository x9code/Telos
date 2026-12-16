package site.hellodeepak.telos

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*

private val darkSelection = Color(0xff503a32)
private val glide = CubicBezierEasing(.2f, .75f, .2f, 1f)

@Composable fun Island(current: String, still: Boolean, select: (String) -> Unit) {
    val paper = MaterialTheme.colorScheme.surface
    val dark = paper.luminance() < .4f
    val shell = if (dark)Color(0xff373735) else Color(0xfffffefa)
    val tint = if (dark) darkSelection else Color(0xfff7e5da)
    val outline = if (dark)Color.White.copy(alpha = .14f) else Color(0xffe7e3db)
    val fontScale = LocalDensity.current.fontScale
    val motion = if (still)0 else 320
    val position by animateFloatAsState(tabs.keys.indexOf(current).toFloat(), tween(motion, easing = glide), label = "Destination")
    Box(Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, paper.copy(alpha = .94f), paper))).navigationBarsPadding().padding(start = 14.dp, end = 14.dp, bottom = 12.dp, top = 12.dp), contentAlignment = Alignment.Center) {
        BoxWithConstraints(
            Modifier.widthIn(max = 500.dp).fillMaxWidth()
                .shadow(10.dp, CircleShape, ambientColor = Color.Black.copy(alpha = .20f), spotColor = Color.Black.copy(alpha = .22f))
                .background(shell, CircleShape).border(1.dp, outline, CircleShape).padding(5.dp).selectableGroup()
        ) {
            val cell = maxWidth / tabs.size
            val height = if (fontScale > 1.3f) 76.dp else 60.dp
            Box(Modifier.offset { IntOffset((cell.toPx() * position).toInt(), 0) }.width(cell).height(height).background(tint, CircleShape))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                tabs.forEach { (name, icon) ->
                    val active = name == current
                    val color by animateColorAsState(if (active)accent else quiet, tween(if (still)0 else 200), label = "Tab ink")
                    val size by animateFloatAsState(if (active)1.08f else .94f, tween(motion, easing = glide), label = "Tab icon")
                    Column(Modifier.weight(1f).height(height).clip(CircleShape).selectable(active, role = Role.Tab) { select(name) }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        Icon(painterResource(icon), null, Modifier.size(23.dp).scale(size), tint = color)
                        Gap(3)
                        Text(name, fontFamily = sans, fontSize = minOf(11f, cell.value / (fontScale * 4f)).sp, lineHeight = 14.sp, color = color, textAlign = TextAlign.Center, maxLines = 2)
                    }
                }
            }
        }
    }
}

@Composable fun PreferenceGrid(items: List<String>, current: String, still: Boolean, choose: (String) -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        val scale = LocalDensity.current.fontScale
        val columns = when {
            maxWidth < 318.dp || scale > 1.2f -> 1
            else -> 2
        }
        val long = items.any { it.length > 20 }
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { option ->
                        val active = option in current.split("|")
                        val fill by animateColorAsState(if (active)accent.copy(alpha = .11f) else Color.Transparent, tween(if (still)0 else 180), label = "Choice background")
                        val border by animateColorAsState(if (active)accent else quiet.copy(alpha = .38f), tween(if (still)0 else 180), label = "Choice outline")
                        val shape = RoundedCornerShape(14.dp)
                        Box(
                            Modifier.weight(1f).fillMaxHeight().heightIn(min = if (long && columns == 2)68.dp else 50.dp)
                                .clip(shape).background(fill).border(if (active)1.6.dp else 1.dp, border, shape)
                                .selectable(active, role = Role.Button) { choose(option) }.padding(10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(option, fontFamily = sans, fontSize = 14.sp, lineHeight = 20.sp, color = if (active)accent else ink, textAlign = TextAlign.Center)
                        }
                    }
                    if (row.size < columns) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable fun Arrival(key: Any, still: Boolean, content: @Composable () -> Unit) {
    val progress = remember(key) { Animatable(if (still)1f else 0f) }
    LaunchedEffect(key, still) { progress.animateTo(1f, tween(if (still)0 else 280, easing = glide)) }
    Box(
        Modifier.graphicsLayer {
            alpha = .28f + .72f * progress.value
            translationY = (1 - progress.value) * 12.dp.toPx()
        }
    ) { content() }
}
