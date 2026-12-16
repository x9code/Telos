// UI dimensions, motion and color tokens are expressed directly at their call sites.
@file:Suppress("MagicNumber")

package site.hellodeepak.telos

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt

private const val CHARCOAL_BAR = 0xff393939L
private const val IVORY_BAR = 0xffeeebe6L
private const val IVORY_OUTLINE = 0xffded8ceL
private const val GOLD_INK = 0xffffd44bL
private const val MAX_LABEL_SIZE = 11.5f
private const val LABEL_EMS = 4.5f
private val glide = CubicBezierEasing(.2f, .75f, .2f, 1f)

// The viewport extends under the island. Only the end of each scrollable
// page needs clearance for the measured bar and the system navigation inset.
internal val LocalTabBarInset = compositionLocalOf { 0.dp }

@Composable
internal fun pagePadding(top: Dp = 0.dp, bottom: Dp = 0.dp) = PaddingValues(
    top = top,
    bottom = bottom + LocalTabBarInset.current
)

@OptIn(ExperimentalFoundationApi::class)
@Suppress("FunctionNaming")
@Composable
internal fun FloatingTabLayout(bottomBar: @Composable () -> Unit, content: @Composable () -> Unit) {
    Scaffold(
        modifier = Modifier.imePadding(),
        containerColor = MaterialTheme.colorScheme.surface,
        bottomBar = bottomBar
    ) { insets ->
        val direction = LocalLayoutDirection.current
        val clearance = insets.calculateBottomPadding()
        val covered = with(LocalDensity.current) { clearance.toPx() }
        val defaultScroll = LocalBringIntoViewSpec.current
        // Keep keyboard focus above the island without clipping manual scrolling.
        val focusScroll = remember(defaultScroll, covered) {
            object : BringIntoViewSpec {
                override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
                    val visible = (containerSize - covered).coerceAtLeast(1f)
                    return defaultScroll.calculateScrollDistance(offset, size, visible)
                }
            }
        }
        Box(
            Modifier.fillMaxSize().padding(
                start = insets.calculateStartPadding(direction),
                top = insets.calculateTopPadding(),
                end = insets.calculateEndPadding(direction)
            )
        ) {
            CompositionLocalProvider(
                LocalTabBarInset provides clearance,
                LocalBringIntoViewSpec provides focusScroll,
                content = content
            )
        }
    }
}

@Suppress("FunctionNaming")
@Composable
fun Island(current: String, still: Boolean, preview: Boolean = false, select: (String) -> Unit) {
    val paper = MaterialTheme.colorScheme.surface
    val dark = paper.luminance() < .4f
    val prefs = LocalPrefs.current
    val order = prefs.tabOrder()
    val shell = barColor(paper, dark, prefs)
    val activate = tabSelection(current, prefs, select)
    val outline = if (dark) Color.White.copy(alpha = .12f) else Color(IVORY_OUTLINE)
    val fontScale = LocalDensity.current.fontScale
    val height = maxOf((prefs?.number("barHeight") ?: 62).dp, if (fontScale > 1.3f) 76.dp else 54.dp)
    val state = remember { TabGesture() }
    val position = order.indexOf(current).toFloat()
    val target = state.finger ?: position
    // Separate springs let the front edge move ahead of the trailing edge.
    val front by animateFloatAsState(target, lensSpring(still, state.dragging, true, prefs), label = "Leading edge")
    val rear by animateFloatAsState(target, lensSpring(still, state.dragging, false, prefs), label = "Trailing edge")
    val latest by rememberUpdatedState(activate)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Box(
        Modifier.fillMaxWidth().then(if (preview) Modifier else Modifier.navigationBarsPadding())
            .padding(horizontal = if (preview) 0.dp else 16.dp, vertical = (prefs?.number("barGap") ?: 15).dp),
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(
            Modifier.widthIn(min = 240.dp, max = 500.dp).fillMaxWidth(prefs.percent("barWidth")).height(height)
                .shadow(8.dp * prefs.level("shadow"), CircleShape, clip = false)
                .background(shell, CircleShape)
                .selectableGroup().pointerInput(rtl, order, prefs?.has("noDrag")) {
                    if (prefs?.has("noDrag") != true) state.track(this, rtl) { latest(order[it]) }
                }
        ) {
            Box(Modifier.matchParentSize().border(1.dp, outline, CircleShape))
            val cell = maxWidth / tabs.size
            val cap = prefs.labelCap()
            val label = minOf(cap, cell.value / (fontScale * LABEL_EMS)).sp
            val touch = Modifier.fillMaxSize()
            TabStrip(touch, label, quiet, current, activate)
            val glass = touch.clearAndSetSemantics {}.glassLens(shell, dark, maxWidth, height) {
                if (still) {
                    LensMotion(target.roundToInt().toFloat(), 0f)
                } else {
                    LensMotion.follow(front, rear, state.finger)
                }
            }
            val selected = prefs?.pref("selected") ?: "Automatic"
            val automatic = if (dark) Color(GOLD_INK) else accent
            TabStrip(glass, label, if (selected == "Automatic") automatic else tintFor(selected, dark), null, activate)
        }
    }
}

@Suppress("FunctionNaming") // Compose UI components use PascalCase.
@Composable
private fun TabStrip(
    modifier: Modifier,
    label: TextUnit,
    color: Color,
    current: String?,
    select: (String) -> Unit
) {
    val enlarged = current == null
    val prefs = LocalPrefs.current
    val iconsOnly = prefs?.has("noLabels") == true
    val icons = prefs?.number("iconSize") ?: 23
    val order = prefs.tabOrder()
    Row(modifier) {
        order.forEach { name ->
            val icon = tabs.getValue(name)
            val item = Modifier.weight(1f).fillMaxHeight()
            val target = if (enlarged) {
                item
            } else {
                item.selectable(
                    selected = name == current,
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    role = Role.Tab,
                    onClick = { select(name) }
                )
            }
            Column(target, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                val frame = if (prefs?.pref("iconStyle") == "Framed") {
                    Modifier.background(
                        color.copy(alpha = .13f),
                        appShape()
                    ).padding(2.dp)
                } else {
                    Modifier
                }
                Icon(
                    painterResource(icon),
                    if (iconsOnly) name else null,
                    Modifier.size((icons + if (enlarged) 3 else 0).dp).then(frame),
                    tint = color
                )
                if (iconsOnly) return@Column
                Gap(3)
                Text(
                    name,
                    fontFamily = sans,
                    fontSize = if (enlarged) label * 1.1f else label,
                    fontWeight = if (enlarged) FontWeight.SemiBold else FontWeight.Normal,
                    lineHeight = 15.sp,
                    color = color,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )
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
    val speed = LocalPrefs.current.speed()
    val progress = remember(key) { Animatable(if (still)1f else 0f) }
    LaunchedEffect(key, still) {
        progress.animateTo(
            1f,
            tween(
                if (still)0 else (280 / speed).roundToInt(),
                easing = glide
            )
        )
    }
    Box(
        Modifier.graphicsLayer {
            alpha = .28f + .72f * progress.value
            translationY = (1 - progress.value) * 12.dp.toPx()
        }
    ) { content() }
}

private fun barColor(paper: Color, dark: Boolean, prefs: State?): Color {
    val style = prefs?.pref("barStyle") ?: "Clear Liquid Glass"
    val base = if (dark) Color(CHARCOAL_BAR) else Color(IVORY_BAR)
    val opacity = if (prefs?.has("opaque") == true) 1f else prefs.percent("opacity")
    return (if (style == "Minimal") paper else base).copy(alpha = opacity)
}

@Composable
private fun tabSelection(current: String, prefs: State?, select: (String) -> Unit): (String) -> Unit {
    val view = LocalView.current
    val activate: (String) -> Unit = { tab ->
        val haptic = when (prefs?.pref("haptic")) {
            "Low" -> android.view.HapticFeedbackConstants.CLOCK_TICK
            "Medium" -> android.view.HapticFeedbackConstants.KEYBOARD_TAP
            "High" -> android.view.HapticFeedbackConstants.LONG_PRESS
            else -> null
        }
        if (haptic != null && current != tab) view.performHapticFeedback(haptic)
        select(tab)
    }
    return activate
}

private fun State?.labelCap() = when (this?.pref("labelSize")) {
    "Small" -> 10f
    "Large" -> 14f
    else -> MAX_LABEL_SIZE
}

private fun State?.tabOrder() = this?.order("tabOrder", tabs.keys.toList()) ?: tabs.keys.toList()
