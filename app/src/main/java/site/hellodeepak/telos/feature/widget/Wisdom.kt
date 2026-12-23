package site.hellodeepak.telos

import android.app.*
import android.appwidget.*
import android.content.*
import android.content.res.Configuration
import android.graphics.*
import android.net.Uri
import android.os.*
import android.text.*
import android.text.style.*
import android.util.TypedValue
import android.view.*
import android.widget.RemoteViews
import androidx.core.graphics.toColorInt
import androidx.core.net.toUri
import androidx.work.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

val palettes = linkedMapOf(
    "Ivory" to listOf("FAF9F5", "232320", "62625B"),
    "Charcoal" to listOf("262624", "F0EFEA", "C2C0B6"),
    "Terracotta" to listOf("A9462A", "FFFFFF", "FFF0E8"),
    "Sand" to listOf("EBE4D6", "38352F", "655F55"),
    "Sage" to listOf("DDE3D8", "28342B", "4E5E50"),
    "Midnight" to listOf("171B24", "E9E7E0", "B1B6C4"),
    "Monochrome" to listOf("121212", "F5F5F5", "BBBBBB")
)
fun Style.colors(app: String, dark: Boolean): List<Int> {
    val follow = if (theme == "Application") app else theme
    val mode = when (follow) {
        "System" -> if (dark) "Charcoal" else "Ivory"
        "OLED" -> "Monochrome"
        "Transparent", GLASS_PAPER, SOFT_GLASS -> if (light) "Charcoal" else "Ivory"
        else -> follow
    }
    return palettes.getValue(mode).map { ("#" + it).toColorInt() }
}

data class Tile(val text: String, val by: String, val target: String, val profile: String, val note: String, val saved: Boolean, val canSave: Boolean = true)
suspend fun Repository.tile(s: Style, t: Thought): Tile {
    val b = book.await()
    val c = b.chapter(t)
    val type = s.filter
    if (type == "Continue reading") {
        val lesson = dao.all().filter { it.id.startsWith("read:") && it.value != "done" }.maxByOrNull { it.stamp }
        val target = lesson?.id?.removePrefix("read:") ?: "lesson-" + c.id
        val footer = if (lesson == null) "Telos · $type" else "Part " + ((lesson.value.toIntOrNull() ?: 0) + 1)
        return Tile(b.entry(target)?.title ?: c.title, footer, target, target, target, false, false)
    }
    return b.promptTile(s, t, c) ?: thoughtTile(s, t, c)
}

private suspend fun Repository.thoughtTile(s: Style, t: Thought, c: Chapter): Tile {
    val text = t.text
    val note = "new:" + t.text + "\n" + c.name + " · paraphrase\n\n" + t.question
    val by = if (s.author) c.name + " · paraphrase" else "Telos paraphrase"
    return Tile(
        if (s.marks) "“" + text + "”" else text,
        by,
        when (s.tap) {
            "Today" -> "Today"
            "Reflect" -> note
            "Profile" -> c.id
            else -> t.id
        },
        c.id,
        note,
        dao.read("save" + t.id) != null
    )
}

private fun Book.promptTile(s: Style, t: Thought, c: Chapter): Tile? {
    val term = c.terms[c.thoughts.indexOf(t) % c.terms.size]
    val text = when (s.filter) {
        "Quick journal" -> "Write a reflection"
        "Questions" -> t.question
        "Evening" -> templates.getValue("Evening reflection")
        "Time reflection" -> {
            val temporal = chapters.firstOrNull { it.topic == "Time" }?.thoughts ?: pool
            val day = DailyQuotationProvider.day(ZonedDateTime.now(), LocalTime.parse(s.time))
            temporal[day.dayOfYear % temporal.size].question
        }
        "Practice" -> c.practice
        "Concept" -> term.word + " — " + term.meaning
        else -> return null
    }
    val target = when (s.filter) {
        "Concept" -> "term-" + term.word
        "Quick journal" -> "new:"
        else -> "new:" + text
    }
    return Tile(text, "Telos · " + s.filter, target, target, target, false, false)
}

private fun accentForPaper(paper: Int) = when (paper) {
    "#FAF9F5".toColorInt(), "#EBE4D6".toColorInt() -> "#A9462A".toColorInt()
    "#DDE3D8".toColorInt() -> "#30634F".toColorInt()
    "#A9462A".toColorInt() -> Color.WHITE
    else -> "#F59B7A".toColorInt()
}

internal data class WidgetFrame(
    val id: Int,
    val style: Style,
    val tile: Tile,
    val app: String,
    val source: String,
    val thought: String,
    val wallpaper: WidgetWallpaper? = null,
    val material: GlassMaterial? = null
)

internal fun Context.render(
    frame: WidgetFrame,
    width: Int,
    height: Int,
    variants: Int = 1
): RemoteViews = WisdomView(this, frame, width, height).render(variants)

private const val HEADER_GAP_DP = 12
private const val CLOCK_MARGIN_DP = 8
private const val HEADER_SP = 11
private const val ACTION_SP = 14
private const val ACTION_GAP_DP = 6
private const val PROFILE_TARGET_DP = 48
private const val MIN_ICON_WIDTH_DP = 190

private class ClockFields(time: Int, val colon: Int, val seconds: Int, period: Int) {
    val ids = intArrayOf(time, colon, seconds, period)
}

private val footerTime = ClockFields(R.id.strip_time, R.id.strip_colon, R.id.strip_seconds, R.id.strip_period)
private val inlineTime = ClockFields(R.id.inline_time, R.id.inline_colon, R.id.inline_seconds, R.id.inline_period)
private val headerTime = ClockFields(R.id.widget_time, R.id.widget_colon, R.id.widget_seconds, R.id.widget_period)

private class WisdomView(
    private val context: Context,
    private val frame: WidgetFrame,
    private val width: Int,
    private val height: Int
) {
    private val tile = frame.tile
    private val s = frame.style
    private val night = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK ==
        Configuration.UI_MODE_NIGHT_YES
    private val themed = s.adaptive || s.followsSystemPaper(frame.app)
    private val colors = s.colors(frame.app, night)
    private val fit = WidgetFit(context.resources.displayMetrics, width, height, s, tile)
    private val clay = accentForPaper(colors[0])
    private val meta = listOfNotNull(
        if (s.brand) {
            "TELOS"
        } else if (tile.canSave) {
            "DAILY WISDOM"
        } else {
            s.filter.uppercase()
        },
        if (s.date) LocalDate.now().format(DateTimeFormatter.ofPattern("MMM d")) else null
    ).joinToString("   ·   ")
    private val gravity = when (s.align) {
        "Center" -> Gravity.CENTER_HORIZONTAL
        "Right" -> Gravity.END
        else -> Gravity.START
    }
    private val by = SpannableString(tile.by).apply {
        val name = tile.by.substringBefore(" ·")
        setSpan(TypefaceSpan("sans-serif-medium"), 0, name.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (!themed) setSpan(ForegroundColorSpan(clay), 0, name.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    private val family = when (s.font) {
        "Sans" -> "sans-serif"
        "Medium" -> "sans-serif-medium"
        else -> "serif"
    }
    private val styled = SpannableString(tile.text).apply {
        setSpan(TypefaceSpan(family), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (s.font == "Italic") setSpan(StyleSpan(Typeface.ITALIC), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }

    private val side = fit.px(fit.side)

    private fun open(target: String) = PendingIntent.getActivity(
        context,
        frame.id,
        Intent(context, MainActivity::class.java).apply {
            data = Uri.Builder().scheme("telos").authority("open").appendPath(target).build()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun render(variants: Int) = context.widgetLayout(s, frame.app).apply {
        paper(variants)
        setViewPadding(R.id.panel, 0, fit.px(fit.pad), 0, fit.px(fit.pad))
        if (frame.id > 0) setOnClickPendingIntent(R.id.panel, open(tile.target))
        setViewVisibility(R.id.widget_top, if (fit.header || fit.topClock) View.VISIBLE else View.GONE)
        setViewVisibility(R.id.widget_header, if (fit.header || fit.badge) View.VISIBLE else View.GONE)
        setInt(R.id.widget_top, "setGravity", gravity or Gravity.CENTER_VERTICAL)
        setViewPadding(R.id.widget_top, side, 0, side, fit.px(if (fit.topClock) fit.clockGap else HEADER_GAP_DP))
        clock(R.id.widget_clock, fit.topClock)
        clock(R.id.strip_clock, fit.footerClock)
        clock(R.id.inline_clock, fit.inlineClock)
        setInt(R.id.widget_header, "setGravity", gravity or Gravity.CENTER_VERTICAL)
        if (!themed) setInt(R.id.sunrise, "setColorFilter", clay)
        line(R.id.date, meta, HEADER_SP, clay, fit.header)
        passage()
        byline()
        actions()
    }

    private fun RemoteViews.passage() {
        // Hang only the flush edge. Keep the ragged end attached to its word as the launcher wraps it.
        val marked = s.marks && tile.canSave && styled.startsWith('“') && styled.endsWith('”')
        val opening = marked && gravity == Gravity.START
        val closing = marked && gravity == Gravity.END
        val start = if (opening) 1 else 0
        val end = if (closing) styled.length - 1 else styled.length
        val before = styled.subSequence(0, start)
        val body = styled.subSequence(start, end)
        val after = styled.subSequence(end, styled.length)
        val fitText = fit.measure(body, if (opening) before else after)
        val left = if (opening) side - fitText.inset else side
        val right = if (closing) side - fitText.inset else side
        setViewPadding(R.id.quote_row, left, 0, right, 0)
        line(R.id.open_quote, before, fitText.size, colors[1], opening)
        line(R.id.close_quote, after, fitText.size, colors[1], closing && fitText.complete)
        line(R.id.quote, body, fitText.size, colors[1])
        setInt(R.id.quote, "setMaxLines", fitText.lines)
        setContentDescription(R.id.quote, if (fit.byline) tile.text else tile.text + " · " + tile.by)
    }

    // Some launchers discard styled TextClock formats. Keep the patterns in XML and
    // give just the seconds their own native clock so the host handles ticking.
    private fun RemoteViews.clock(view: Int, visible: Boolean) {
        setViewVisibility(view, if (visible) View.VISIBLE else View.GONE)
        if (!visible) return
        val fields = when (view) {
            R.id.strip_clock -> footerTime
            R.id.inline_clock -> inlineTime
            else -> headerTime
        }
        val visibility = if (s.showSeconds) View.VISIBLE else View.GONE
        setViewVisibility(fields.colon, visibility)
        setViewVisibility(fields.seconds, visibility)
        for (part in fields.ids) {
            setTextViewTextSize(part, TypedValue.COMPLEX_UNIT_SP, fit.clockSp.toFloat())
            if (!themed) setTextColor(part, if (part == fields.seconds) clay else colors[1])
        }
        val gap = view != R.id.widget_clock || fit.header || fit.badge
        setViewPadding(view, if (gap) fit.px(CLOCK_MARGIN_DP) else 0, 0, 0, 0)
    }

    private fun RemoteViews.paper(variants: Int) {
        setImageViewResource(
            R.id.paper,
            when (s.radius) {
                "Square" -> R.drawable.widget_square
                "Round" -> R.drawable.widget_round
                else -> R.drawable.paper
            }
        )
        if (!themed) setInt(R.id.paper, "setColorFilter", colors[0])
        setInt(R.id.paper, "setImageAlpha", widgetAlpha(s.opacity))
        setViewVisibility(R.id.glass, if (s.isGlass) View.VISIBLE else View.GONE)
        if (s.isGlass) {
            val lens = frame.material ?: context.glassMaterial(width, height, s, frame.wallpaper, variants)
            setImageViewBitmap(R.id.paper, lens.mask)
            setImageViewBitmap(R.id.glass, lens.reflections)
            setInt(R.id.glass, "setImageAlpha", widgetAlpha(s.glassIntensity))
        }
    }

    private fun RemoteViews.line(view: Int, text: CharSequence, sz: Int, color: Int, visible: Boolean = true) {
        setTextViewText(view, text)
        if (!themed) setTextColor(view, color)
        setTextViewTextSize(view, TypedValue.COMPLEX_UNIT_SP, sz.toFloat())
        setViewVisibility(view, if (visible) View.VISIBLE else View.GONE)
        setInt(view, "setGravity", gravity or Gravity.CENTER_VERTICAL)
    }

    private fun RemoteViews.byline() {
        setViewVisibility(R.id.byline, if (fit.byline) View.VISIBLE else View.GONE)
        val bylineGravity = if (fit.footerClock) Gravity.START else gravity
        setInt(R.id.widget_author_row, "setGravity", bylineGravity or Gravity.CENTER_VERTICAL)
        setViewPadding(R.id.byline, side, fit.px(fit.gap), side, 0)
        setInt(R.id.byline, "setMinimumHeight", if (fit.profile) fit.px(PROFILE_TARGET_DP) else 0)
        if (frame.id > 0) setOnClickPendingIntent(R.id.byline, open(if (fit.profile) tile.profile else tile.target))
        val showIcon = fit.miniIcon && width >= MIN_ICON_WIDTH_DP
        setViewVisibility(R.id.mini_sunrise, if (showIcon) View.VISIBLE else View.GONE)
        if (!themed) setInt(R.id.mini_sunrise, "setColorFilter", clay)
        // Separate themed labels let the launcher change the accent when the widget moves.
        val split = if (themed) tile.by.substringBefore(" ·").length else by.length
        val credit = by.subSequence(split, by.length)
        line(R.id.author, by.subSequence(0, split), fit.label, colors[2])
        line(R.id.widget_credit, credit, fit.label, colors[2], credit.isNotEmpty())
        line(R.id.widget_source, frame.source, fit.label, colors[2], fit.source)
    }

    private fun RemoteViews.actions() {
        setViewPadding(R.id.actions, side, fit.px(ACTION_GAP_DP), side, 0)
        setViewVisibility(R.id.actions, if (fit.actions) View.VISIBLE else View.GONE)
        line(R.id.save, if (tile.saved) "Saved ✓" else "Save", ACTION_SP, clay, s.bookmark)
        line(R.id.write, "Reflect", ACTION_SP, clay, s.reflect)
        setInt(R.id.save, "setGravity", Gravity.CENTER)
        setInt(R.id.write, "setGravity", Gravity.CENTER)
        if (frame.id <= 0) return
        setOnClickPendingIntent(R.id.write, open(tile.note))
        setOnClickPendingIntent(
            R.id.save,
            PendingIntent.getBroadcast(
                context,
                frame.id,
                Intent(context, Refresh::class.java).apply {
                    action = "toggle"
                    data = "telos://save/${frame.thought}".toUri()
                },
                PendingIntent.FLAG_IMMUTABLE
            )
        )
    }
}

// Read settings inside the lock so an earlier resize or scheduled render cannot overtake Save.
private val widgetUpdates = Mutex()

suspend fun Context.updateWidgets() = withContext(Dispatchers.IO) {
    widgetUpdates.withLock { applicationContext.publishWidgets() }
}

private suspend fun Context.publishWidgets() {
    val manager = AppWidgetManager.getInstance(this@publishWidgets)
    val times = mutableSetOf<LocalTime>()
    val settings = repo.dao.all().associate { it.id to it.value }
    val refresh = settings["refresh"] ?: "00:00"
    val theme = settings.displayTheme(repo.theme.first(), LocalTime.now())
    var interval: Long? = null
    val ids = widgets()
    repo.finishPlacement(ids)
    WidgetConfiguration.observe(this, ids.isNotEmpty())
    val opaque = settings.keys.any { it in setOf("opaque", "contrast") }
    val styles = ids.associateWith { repo.style(it).accessiblePaper(opaque) }
    val wallpaper = widgetWallpaper(styles.values.any { it.samplesWallpaper })
    for ((id, saved) in styles) {
        val s = saved.forWallpaper(wallpaper)
        val options = manager.getAppWidgetOptions(id)
        val content = repo.widgetContent(s)
        if (s.theme == "Application") times.addAll(settings.themeTimes())
        val frame = content.frame(id, s, theme, wallpaper)
        val sizes = options.widgetSizes()
        val views = if (Build.VERSION.SDK_INT >= 31 && sizes.isNotEmpty()) {
            RemoteViews(sizes.associateWith { render(frame, it.width.toInt(), it.height.toInt(), sizes.size) })
        } else {
            fun layout(size: WidgetSize) = render(frame, size.width, size.height, 2)
            RemoteViews(layout(options.legacySize(true)), layout(options.legacySize(false)))
        }
        manager.updateAppWidget(id, views)
        times.add(LocalTime.parse(if (s.followsApp) refresh else s.time))
        if (s.interval > 0) interval = minOf(interval ?: Long.MAX_VALUE, TimeUnit.HOURS.toMillis(s.interval.toLong()))
    }
    scheduleNextWidget(times, interval)
}

private fun Context.scheduleNextWidget(times: Set<LocalTime>, interval: Long?) {
    val wm = WorkManager.getInstance(this)
    val now = ZonedDateTime.now()
    times.minOfOrNull { DailyQuotationProvider.delay(now, it) }?.let {
        wm.enqueueUniqueWork(
            "daily",
            ExistingWorkPolicy.REPLACE,
            OneTimeWorkRequestBuilder<DailyWorker>().setInitialDelay(
                minOf(it, interval ?: it),
                TimeUnit.MILLISECONDS
            ).build()
        )
    } ?: wm.cancelUniqueWork("daily")
}
class DailyWorker(val ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork() = try {
        ctx.updateWidgets()
        Result.success()
    } catch (e: Exception) {
        Result.retry()
    }
}
fun BroadcastReceiver.dispatch(ctx: Context, block: suspend () -> Unit) {
    val pending = goAsync()
    ctx.repo.scope.launch {
        try {
            block()
            ctx.updateWidgets()
        } catch (e: Exception) {
            WorkManager.getInstance(ctx).enqueue(OneTimeWorkRequestBuilder<DailyWorker>().build())
        } finally {
            pending.finish()
        }
    }
}
class Wisdom : AppWidgetProvider() {
    override fun onUpdate(c: Context, m: AppWidgetManager, ids: IntArray) = dispatch(c) {}
    override fun onAppWidgetOptionsChanged(c: Context, m: AppWidgetManager, id: Int, b: Bundle) = dispatch(c) {}
    override fun onDeleted(c: Context, ids: IntArray) = dispatch(c) { ids.forEach { c.repo.dao.remove("widget$it") } }
}
class Refresh : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) = dispatch(c) {
        if (i.action == "toggle") c.repo.toggle("save" + i.data?.lastPathSegment)
        reminders(c)
    }
}
