package site.hellodeepak.telos

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.content.res.Configuration
import android.os.Bundle
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.RemoteViews
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class Configure : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setResult(RESULT_CANCELED)
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, -1)
        if (AppWidgetManager.getInstance(this).getAppWidgetInfo(id)?.provider?.className != Wisdom::class.java.name) {
            finish()
            return
        }
        enableEdgeToEdge()
        lifecycleScope.launch {
            val theme = repo.theme.first()
            val book = repo.book.await()
            setContent {
                Paper(theme) {
                    Column(Modifier.safeDrawingPadding().pageScroll().padding(22.dp)) {
                        WidgetEditor(id, book, theme) {
                            setResult(RESULT_OK, Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id))
                            finish()
                        }
                    }
                }
            }
        }
    }
}

@Suppress("MagicNumber") // Neutral wallpaper swatches for checking widget opacity.
private val previewColors = listOf(Color(0xffbdae9b), Color(0xff88877e), Color(0xff636c63))

@Composable
private fun rememberWidgetSize(id: Int): WidgetSize? {
    val context = LocalContext.current
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    val scope = rememberCoroutineScope()
    var home by remember(id, landscape) { mutableStateOf(if (id == 0) previewSizes["Medium"] else null) }
    LifecycleResumeEffect(id, landscape) {
        val job = scope.launch {
            if (id > 0) {
                home = withContext(Dispatchers.IO) {
                    AppWidgetManager.getInstance(context).getAppWidgetOptions(id).currentWidgetSize(landscape)
                }
            }
        }
        onPauseOrDispose { job.cancel() }
    }
    return home
}

@Composable fun WidgetEditor(id: Int, b: Book, theme: String, back: () -> Unit) {
    val ctx = LocalContext.current
    val repo = ctx.repo
    val scope = rememberCoroutineScope()
    var encoded by rememberSaveable(id) { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    LaunchedEffect(id) { if (encoded.isEmpty()) encoded = Json.encodeToString(repo.style(id)) }
    val home = rememberWidgetSize(id)
    if (encoded.isEmpty() || home == null) {
        Meta("Loading appearance…")
        return
    }
    val s = remember(encoded) { Json.decodeFromString<Style>(encoded) }
    fun change(next: Style) {
        encoded = Json.encodeToString(next)
    }
    val extras = listOf(s.reflect, s.bookmark, s.brand, s.date, s.source).any { it }
    var format by remember(id, home) { mutableStateOf(home.format) }
    val size = if (format == home.format) home else previewSizes.getValue(format)
    val previewArea = remember { BringIntoViewRequester() }
    var revealGlass by remember { mutableStateOf(false) }
    LaunchedEffect(revealGlass) {
        if (revealGlass) {
            previewArea.bringIntoView()
            revealGlass = false
        }
    }
    val preview by produceState<Pair<Thought, Tile>?>(null, s.filter, s.time, s.ownTime, s.author, s.marks, s.tap) {
        val thought = repo.daily(s)
        value = thought to repo.tile(s, thought)
    }
    val tile = preview?.second
    Title("Daily Wisdom")
    Meta(if (id == 0) "Preview · Add Telos from your launcher’s widget picker." else "Home screen · Widget $id")
    Gap()
    val prefs = LocalPrefs.current
    val external by produceState(setOf<String>(), prefs == null) {
        if (prefs == null) {
            val keys = listOf("opaque", "contrast", "still", "noDecor")
            value = keys.filter { repo.dao.read(it) != null }.toSet()
        }
    }
    val opaque = listOf("opaque", "contrast").any { prefs?.has(it) == true || it in external }
    val still = prefs?.motionOff() == true || "still" in external || "noDecor" in external
    val transparent = s.translucentPaper
    val wallpaper by produceState<WidgetWallpaper?>(null, transparent) {
        value = if (transparent) withContext(Dispatchers.IO) { ctx.homeColors() } else null
    }
    val sample = s.forWallpaper(wallpaper).accessiblePaper(opaque)
    val backdrop = Brush.linearGradient(
        wallpaper?.takeIf { transparent }?.let { listOf(Color(it.primary), Color(it.secondary)) }
            ?: previewColors
    )
    Column(Modifier.bringIntoViewRequester(previewArea)) {
        Box(
            Modifier.fillMaxWidth().background(backdrop, RoundedCornerShape(26.dp))
                .then(if (still) Modifier else Modifier.animateContentSize()).padding(14.dp),
            contentAlignment = Alignment.Center
        ) {
            val hostDensity = LocalResources.current.displayMetrics.density
            Box(Modifier.previewAt(size, hostDensity)) {
                val (w, h) = size
                val t = preview?.first
                val data = tile
                if (t != null && data != null) {
                    val appearance = sample.copy(opacity = 100, glassIntensity = 100)
                    val views by produceState<RemoteViews?>(null, appearance, data, theme, w, h, t, wallpaper) {
                        value = withContext(Dispatchers.Default) {
                            val frame = WidgetFrame(-1, appearance, data, theme, b.chapter(t).work, t.id, wallpaper)
                            ctx.render(frame, w, h)
                        }
                    }
                    views?.let { WidgetSample(it, sample, data, still || opaque, wallpaper) }
                }
            }
        }
        if (s.isGlass) GlassControls(s, opaque, ::change)
    }
    Choices(previewSizes.keys.toList(), format) { format = it }
    if (opaque && transparent) {
        Meta("Accessibility settings keep this widget opaque.")
    } else if (s.adaptive && wallpaper != null) {
        Meta("Based on your wallpaper colors. Contrast may vary by position.")
    } else if (s.opacity < 100) {
        Meta("Check the contrast on your own wallpaper.")
    }
    SwitchRow("Show current time", s.showTime) { change(s.copy(showTime = it)) }
    if (s.showTime) SwitchRow("Show seconds", s.showSeconds) { change(s.copy(showSeconds = it)) }
    if (format != "Large" && tile?.canSave == true && extras) {
        Link("Preview extras at large size") { format = "Large" }
    }
    if (id > 0) {
        Primary("Save changes") {
            scope.launch {
                runCatching {
                    repo.dao.put(Record("widget$id", encoded))
                    ctx.updateWidgets()
                }.onSuccess { back() }.onFailure { message = "Unable to update. Check the widget is still installed." }
            }
        }
    }
    if (message.isNotEmpty()) Meta(message)
    Section("Paper")
    PaperChoices(s.theme) {
        change(s.selectPaper(it))
        revealGlass = it in glassPapers
    }
    if (!s.isGlass) PaperOpacity(s, opaque, ::change)
    Choices(listOf("Serif", "Sans", "Italic", "Medium"), s.font) { change(s.copy(font = it)) }
    Choices(listOf("Left", "Center", "Right"), s.align) { change(s.copy(align = it)) }
    Meta("Type adjustment · ${s.size} sp")
    Slider(s.size.toFloat(), { change(s.copy(size = it.toInt())) }, valueRange = -4f..8f)
    Meta("Padding adjustment · ${s.padding} dp")
    Slider(s.padding.toFloat(), { change(s.copy(padding = it.toInt())) }, valueRange = -6f..12f)
    Section("Content")
    var group by rememberSaveable { mutableStateOf("Daily choices") }
    Choices(listOf("Daily choices", "Thinker", "School", "Topic"), group) { group = it }
    Choices(
        when (group) {
            "Thinker" -> b.chapters.map { it.name }
            "School" -> b.chapters.map { it.school }.distinct()
            "Topic" -> b.chapters.map { it.topic }
            else -> listOf("Daily", "Saved", "Questions", "Practice", "Evening", "Time reflection", "Concept", "Continue reading", "Quick journal")
        },
        s.filter
    ) { change(s.copy(filter = it)) }
    Meta("Selected · ${s.filter}. Saved falls back to Daily when empty.")
    if (tile?.canSave == true) {
        Section("Attribution & actions")
        SwitchRow("Quotation marks", s.marks) { change(s.copy(marks = it)) }
        SwitchRow("Author", s.author) { change(s.copy(author = it)) }
        Meta("Resize the widget to reveal details. Save and Reflect need a large widget.")
        SwitchRow("Source", s.source) { change(s.copy(source = it)) }
        SwitchRow("Date", s.date) { change(s.copy(date = it)) }
        SwitchRow("Telos wordmark", s.brand) { change(s.copy(brand = it)) }
        SwitchRow("Bookmark", s.bookmark) { change(s.copy(bookmark = it)) }
        SwitchRow("Reflect", s.reflect) { change(s.copy(reflect = it)) }
        Meta("Tap to open")
        Choices(listOf("Meaning", "Today", "Profile", "Reflect"), s.tap) { change(s.copy(tap = it)) }
    }
    Meta("Corner radius")
    Choices(listOf("Square", "Soft", "Round"), s.radius) { change(s.copy(radius = it)) }
    SwitchRow("Use Today refresh time", s.followsApp) {
        change(s.copy(ownTime = !it, time = if (it) "00:00" else s.time))
    }
    if (!s.followsApp) ClockPicker("Daily refresh", s.time) { change(s.copy(time = it, ownTime = true)) }
    Meta("Refresh widget layout and actions")
    Choices(
        listOf("Daily", "1 hour", "3 hours", "6 hours"),
        if (s.interval == 0) {
            "Daily"
        } else if (s.interval == 1) {
            "1 hour"
        } else {
            "${s.interval} hours"
        }
    ) {
        change(s.copy(interval = it.substringBefore(" ").toIntOrNull() ?: 0))
    }
    Meta("Android may delay refresh while asleep.")
    Link("Reset preview to defaults") { change(Style()) }
    if (id > 0 && ctx.widgets().size > 1) {
        Link("Apply appearance to all widgets") {
            scope.launch {
                ctx.widgets().forEach { other ->
                    val old = repo.style(other)
                    repo.dao.put(
                        Record(
                            "widget$other",
                            Json.encodeToString(
                                s.copy(
                                    filter = old.filter,
                                    tap = old.tap,
                                    time = old.time,
                                    ownTime = old.ownTime,
                                    interval = old.interval
                                )
                            )
                        )
                    )
                }
                ctx.updateWidgets()
                message = "Appearance applied"
            }
        }
    }
    Gap(32)
}

@Suppress("FunctionNaming", "MagicNumber")
@Composable
private fun PaperChoices(selected: String, choose: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        (glassPapers + "Transparent" + palettes.keys + listOf("Application", "System")).forEach { name ->
            val paper = palettes[name]?.first()
            FilterChip(
                selected = selected == name,
                onClick = { choose(name) },
                label = { Text(name, fontFamily = sans) },
                leadingIcon = if (name in glassPapers) {
                    { GlassSwatch(name == SOFT_GLASS) }
                } else if (paper == null) {
                    null
                } else {
                    {
                        val shape = androidx.compose.foundation.shape.CircleShape
                        Box(
                            Modifier.size(18.dp)
                                .background(Color(("#" + paper).toColorInt()), shape)
                                .border(1.dp, quiet.copy(alpha = .35f), shape)
                        )
                    }
                },
                shape = appShape(),
                modifier = Modifier.heightIn(min = targetHeight(48))
            )
        }
    }
}

@Suppress("MagicNumber")
private val glassBackdrop = listOf(Color(0xff583e36), Color(0xffcf8969), Color(0xffe8b57c), Color(0xff664337))

@Suppress("FunctionNaming", "MagicNumber")
@Composable
private fun GlassSwatch(soft: Boolean) {
    val colors = if (soft) listOf(Color(0xffc19c88), Color(0xfff5d5ab)) else glassBackdrop
    val shape = androidx.compose.foundation.shape.CircleShape
    Box(
        Modifier.size(18.dp)
            .background(Brush.linearGradient(colors), shape)
            .border(1.dp, Color.White.copy(alpha = .7f), shape)
    )
}

@Suppress("FunctionNaming")
@Composable
private fun WidgetSample(views: RemoteViews, style: Style, tile: Tile, still: Boolean, wallpaper: WidgetWallpaper?) {
    AndroidView(
        factory = {
            object : FrameLayout(it) {
                override fun onInterceptTouchEvent(ev: android.view.MotionEvent?) = true
            }
        },
        modifier = Modifier.fillMaxSize().lensTouch(style, still, wallpaper)
            .clearAndSetSemantics { contentDescription = tile.text + " " + tile.by },
        update = { host ->
            // Both sliders can update a mounted preview without reinflating the widget.
            if (host.tag !== views) {
                host.removeAllViews()
                host.addView(views.apply(host.context, host))
                host.tag = views
            }
            host.findViewById<ImageView>(R.id.paper).imageAlpha = widgetAlpha(style.opacity)
            host.findViewById<ImageView>(R.id.glass).imageAlpha = widgetAlpha(style.glassIntensity)
        }
    )
}

@Suppress("FunctionNaming", "MagicNumber")
@Composable
private fun GlassControls(style: Style, opaque: Boolean, change: (Style) -> Unit) {
    Gap(12)
    if (!opaque && style.theme == GLASS_PAPER) {
        Choices(listOf("Clear", "Tinted"), if (style.glassTint) "Tinted" else "Clear") {
            change(style.copy(glassTint = it == "Tinted"))
        }
    }
    Meta("${style.theme} · Intensity ${style.glassIntensity}%", accent)
    Slider(
        style.glassIntensity.toFloat(),
        { change(style.copy(glassIntensity = it.toInt())) },
        enabled = !opaque,
        modifier = Modifier.semantics { contentDescription = "Glass intensity" },
        valueRange = 0f..100f
    )
    PaperOpacity(style, opaque, change)
}

@Suppress("FunctionNaming", "MagicNumber")
@Composable
private fun PaperOpacity(style: Style, opaque: Boolean, change: (Style) -> Unit) {
    Meta("Opacity · ${if (opaque) 100 else style.opacity}%")
    Slider(
        if (opaque) 100f else style.opacity.toFloat(),
        { change(style.copy(opacity = it.toInt())) },
        enabled = !opaque,
        modifier = Modifier.semantics { contentDescription = "Paper opacity" },
        valueRange = 0f..100f
    )
    if (style.translucentPaper) {
        SwitchRow("Automatic text contrast", style.autoContrast) { change(style.copy(autoContrast = it)) }
        if (!style.autoContrast) SwitchRow("Light text", style.light) { change(style.copy(light = it)) }
    }
}
