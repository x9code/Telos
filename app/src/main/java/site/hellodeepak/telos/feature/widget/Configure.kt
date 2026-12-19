package site.hellodeepak.telos

import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.widget.FrameLayout
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.graphics.toColorInt
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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

@Composable fun WidgetEditor(id: Int, b: Book, theme: String, back: () -> Unit) {
    val ctx = LocalContext.current
    val repo = ctx.repo
    val scope = rememberCoroutineScope()
    var encoded by rememberSaveable(id) { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    LaunchedEffect(id) { if (encoded.isEmpty()) encoded = Json.encodeToString(repo.style(id)) }
    if (encoded.isEmpty()) {
        Meta("Loading appearance…")
        return
    }
    val s = remember(encoded) { Json.decodeFromString<Style>(encoded) }
    fun change(next: Style) {
        encoded = Json.encodeToString(next)
    }
    val extras = listOf(s.reflect, s.bookmark, s.brand, s.date, s.source).any { it }
    var format by rememberSaveable(id) { mutableStateOf(if (extras) "Large" else "Medium") }
    val preview by produceState<Pair<Thought, Tile>?>(null, s) {
        val thought = repo.daily(s)
        value = thought to repo.tile(s, thought)
    }
    val tile = preview?.second
    Title("Daily Wisdom")
    Meta(if (id == 0) "Preview · Add Telos from your launcher’s widget picker." else "Home screen · Widget $id")
    Gap()
    val backdrop = Brush.linearGradient(previewColors)
    Box(
        Modifier.fillMaxWidth().background(backdrop, RoundedCornerShape(26.dp)).animateContentSize().padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        val height = when (format) {
            "Strip" -> 64
            "Compact" -> 150
            "Large" -> 285
            else -> 132
        }
        BoxWithConstraints(Modifier.width(if (format == "Compact") 150.dp else 360.dp).height(height.dp)) {
            val hostDensity = LocalResources.current.displayMetrics.density
            val w = (constraints.maxWidth / hostDensity).toInt()
            val h = (constraints.maxHeight / hostDensity).toInt()
            val t = preview?.first
            val data = tile
            if (t != null && data != null) {
                AndroidView(
                    factory = {
                        object : FrameLayout(it) {
                            override fun onInterceptTouchEvent(ev: android.view.MotionEvent?) = true
                        }
                    },
                    modifier = Modifier.fillMaxSize().clearAndSetSemantics { contentDescription = data.text + " " + data.by },
                    update = { host ->
                        host.removeAllViews()
                        host.addView(ctx.render(-1, s, data, theme, w, h, b.chapter(t).work, t.id).apply(ctx, host))
                    }
                )
            }
        }
    }
    Choices(listOf("Strip", "Compact", "Medium", "Large"), format) { format = it }
    if (s.opacity < 100) Meta("Check the contrast on your own wallpaper.")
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
    PaperChoices(s.theme) { change(s.copy(theme = it, opacity = if (it == "Transparent") 30 else 100)) }
    if (s.theme == "Transparent") SwitchRow("Light text", s.light) { change(s.copy(light = it)) }
    Meta("Opacity · ${s.opacity}%")
    Slider(s.opacity.toFloat(), { change(s.copy(opacity = it.toInt())) }, valueRange = 0f..100f)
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
        (palettes.keys + listOf("Transparent", "Application", "System")).forEach { name ->
            val paper = palettes[name]?.first()
            FilterChip(
                selected = selected == name,
                onClick = { choose(name) },
                label = { Text(name, fontFamily = sans) },
                leadingIcon = if (paper == null) {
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
