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
import androidx.work.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first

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
        "Transparent" -> if (light) "Charcoal" else "Ivory"
        else -> follow
    }
    return palettes.getValue(mode).map { ("#" + it).toColorInt() }
}
fun Context.widgets() = AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this, Wisdom::class.java))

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

fun Context.render(id: Int, s: Style, tile: Tile, app: String, width: Int, height: Int, source: String, thought: String): RemoteViews {
    val colors = s.colors(app, resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)
    val fit = WidgetFit(resources.displayMetrics, width, height, s, tile)
    val clay = when (colors[0]) {
        "#FAF9F5".toColorInt(), "#EBE4D6".toColorInt() -> "#A9462A".toColorInt()
        "#DDE3D8".toColorInt() -> "#30634F".toColorInt()
        "#A9462A".toColorInt() -> Color.WHITE
        else -> "#F59B7A".toColorInt()
    }
    val meta = listOfNotNull(
        if (s.brand) {
            "TELOS"
        } else if (tile.canSave) {
            "DAILY WISDOM"
        } else {
            s.filter.uppercase()
        },
        if (s.date) LocalDate.now().format(DateTimeFormatter.ofPattern("MMM d")) else null
    ).joinToString("   ·   ")
    val gravity = when (s.align) {
        "Center" -> Gravity.CENTER_HORIZONTAL
        "Right" -> Gravity.END
        else -> Gravity.START
    }
    val by = SpannableString(tile.by + if (fit.source) " · $source" else "").apply {
        val name = tile.by.substringBefore(" ·")
        setSpan(TypefaceSpan("sans-serif-medium"), 0, name.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        setSpan(ForegroundColorSpan(clay), 0, name.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    val family = when (s.font) {
        "Sans" -> "sans-serif"
        "Medium" -> "sans-serif-medium"
        else -> "serif"
    }
    val styled = SpannableString(tile.text).apply {
        setSpan(TypefaceSpan(family), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (s.font == "Italic") setSpan(StyleSpan(Typeface.ITALIC), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    val (size, lines) = fit.measure(styled)
    fun open(target: String) = PendingIntent.getActivity(
        this,
        id,
        Intent(this, MainActivity::class.java).apply {
            data = Uri.Builder().scheme("telos").authority("open").appendPath(target).build()
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        },
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )
    return RemoteViews(packageName, R.layout.wisdom).apply {
        setImageViewResource(
            R.id.paper,
            when (s.radius) {
                "Square" -> R.drawable.widget_square
                "Round" -> R.drawable.widget_round
                else -> R.drawable.paper
            }
        )
        setInt(R.id.paper, "setColorFilter", colors[0])
        setInt(R.id.paper, "setImageAlpha", s.opacity * 255 / 100)
        setViewPadding(R.id.panel, fit.px(fit.side), fit.px(fit.pad), fit.px(fit.side), fit.px(fit.pad))
        setOnClickPendingIntent(R.id.panel, open(tile.target))
        fun line(view: Int, text: CharSequence, sz: Int, color: Int, visible: Boolean = true) {
            setTextViewText(view, text)
            setTextColor(view, color)
            setTextViewTextSize(view, TypedValue.COMPLEX_UNIT_SP, sz.toFloat())
            setViewVisibility(view, if (visible) View.VISIBLE else View.GONE)
            setInt(view, "setGravity", gravity or Gravity.CENTER_VERTICAL)
        }
        setViewVisibility(R.id.widget_header, if (fit.header) View.VISIBLE else View.GONE)
        setViewPadding(R.id.widget_header, 0, 0, 0, fit.px(12))
        setInt(R.id.widget_header, "setGravity", gravity or Gravity.CENTER_VERTICAL)
        setInt(R.id.sunrise, "setColorFilter", clay)
        line(R.id.date, meta, 11, clay)
        line(R.id.quote, styled, size, colors[1])
        setInt(R.id.quote, "setMaxLines", lines)
        setContentDescription(R.id.quote, if (fit.byline) tile.text else tile.text + " · " + tile.by)
        setViewVisibility(R.id.byline, if (fit.byline) View.VISIBLE else View.GONE)
        setInt(R.id.byline, "setGravity", gravity or Gravity.CENTER_VERTICAL)
        setViewPadding(R.id.byline, 0, fit.px(fit.gap), 0, 0)
        setInt(R.id.byline, "setMinimumHeight", if (fit.profile) fit.px(48) else 0)
        setOnClickPendingIntent(R.id.byline, open(if (fit.profile) tile.profile else tile.target))
        setViewVisibility(R.id.mini_sunrise, if (fit.header || width < 190) View.GONE else View.VISIBLE)
        setInt(R.id.mini_sunrise, "setColorFilter", clay)
        line(R.id.author, by, fit.label, colors[2])
        setInt(R.id.author, "setMaxLines", if (fit.source) 2 else 1)
        setViewVisibility(R.id.actions, if (fit.actions) View.VISIBLE else View.GONE)
        line(R.id.save, if (tile.saved) "Saved ✓" else "Save", 14, clay, s.bookmark)
        line(R.id.write, "Reflect", 14, clay, s.reflect)
        setInt(R.id.save, "setGravity", Gravity.CENTER)
        setInt(R.id.write, "setGravity", Gravity.CENTER)
        setOnClickPendingIntent(R.id.write, open(tile.note))
        setOnClickPendingIntent(
            R.id.save,
            PendingIntent.getBroadcast(
                this@render,
                id,
                Intent(this@render, Refresh::class.java).apply {
                    action = "toggle"
                    data = Uri.parse("telos://save/$thought")
                },
                PendingIntent.FLAG_IMMUTABLE
            )
        )
    }
}

suspend fun Context.updateWidgets() {
    val manager = AppWidgetManager.getInstance(this)
    val times = mutableSetOf<LocalTime>()
    val settings = repo.dao.all().associate { it.id to it.value }
    val refresh = settings["refresh"] ?: "00:00"
    val theme = settings.displayTheme(repo.theme.first(), LocalTime.now())
    var interval: Long? = null
    for (id in widgets()) {
        val s = repo.style(id)
        val options = manager.getAppWidgetOptions(id)
        val t = repo.daily(s)
        val tile = repo.tile(s, t)
        val source = repo.book.await().chapter(t).work
        if (s.theme == "Application") times.addAll(settings.themeTimes())
        fun layout(w: Int, h: Int) = render(id, s, tile, theme, w.takeIf { it > 0 } ?: 260, h.takeIf { it > 0 } ?: 120, source, t.id)
        val views = if (Build.VERSION.SDK_INT >= 31) {
            @Suppress("DEPRECATION")
            val sizes = options.getParcelableArrayList<android.util.SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            sizes?.distinct()?.take(16)?.takeIf { it.isNotEmpty() }?.let { list -> RemoteViews(list.associateWith { layout(it.width.toInt(), it.height.toInt()) }) }
        } else {
            null
        }
        manager.updateAppWidget(
            id,
            views ?: RemoteViews(
                layout(options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH), options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)),
                layout(options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH), options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT))
            )
        )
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
