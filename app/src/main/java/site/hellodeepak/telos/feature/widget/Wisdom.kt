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
    return palettes.getValue(mode).map { Color.parseColor("#" + it) }
}
fun Context.widgets() = AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this, Wisdom::class.java))

data class Tile(val text: String, val by: String, val target: String, val profile: String, val note: String, val saved: Boolean, val canSave: Boolean = true)
suspend fun Repository.tile(s: Style): Tile {
    val b = book.await()
    val t = daily(s)
    val c = b.chapter(t)
    val type = s.filter
    val term = c.terms[c.thoughts.indexOf(t) % c.terms.size]
    val lesson = if (type == "Continue reading") dao.all().filter { it.id.startsWith("read:") && it.value != "done" }.maxByOrNull { it.stamp } else null
    val temporal = b.chapters.firstOrNull { it.topic == "Time" }?.thoughts ?: b.pool
    val text = when (type) {
        "Quick journal" -> "Write a reflection"
        "Questions" -> t.question
        "Evening" -> b.templates.getValue("Evening reflection")
        "Time reflection" -> temporal[DailyQuotationProvider.day(ZonedDateTime.now(), LocalTime.parse(s.time)).dayOfYear % temporal.size].question
        "Practice" -> c.practice
        "Concept" -> term.word + " — " + term.meaning
        "Continue reading" -> lesson?.let { b.entry(it.id.removePrefix("read:"))?.title } ?: c.title
        else -> t.text
    }
    if (text != t.text) {
        val target = when (type) {
            "Concept" -> "term-" + term.word
            "Continue reading" -> lesson?.id?.removePrefix("read:") ?: "lesson-" + c.id
            "Quick journal" -> "new:"
            else -> "new:" + text
        }
        val footer = if (type == "Continue reading" && lesson != null) "Part " + ((lesson.value.toIntOrNull() ?: 0) + 1) else "Telos · " + type
        return Tile(text, footer, target, target, target, false, false)
    }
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

fun Context.render(id: Int, s: Style, tile: Tile, app: String, width: Int, height: Int, source: String, thought: String): RemoteViews {
    val colors = s.colors(app, resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES)
    val density = resources.displayMetrics.density
    fun px(dp: Int) = (dp * density).toInt()
    fun sp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, v.toFloat(), resources.displayMetrics)
    val strip = height < 90
    val compact = width < 210
    val large = height >= 190 && !compact
    val extra = large && height >= 235
    val pad = (
        (
            if (strip) {
                4
            } else if (compact) {
                12
            } else if (large) {
                24
            } else {
                16
            }
            ) + s.padding
        ).coerceIn(2, (height / 6).coerceAtLeast(2))
    val side = if (strip) 12 else maxOf(pad, (width - 490) / 2)
    val actions = extra && tile.canSave && (s.reflect || s.bookmark)
    val meta = if (large && (s.date || s.brand)) listOfNotNull(if (s.date) LocalDate.now().format(DateTimeFormatter.ofPattern("MMM d")) else null, if (s.brand) "Telos" else null).joinToString("   ·   ") else ""
    val gravity = when (s.align) {
        "Center" -> Gravity.CENTER_HORIZONTAL
        "Right" -> Gravity.END
        else -> Gravity.START
    }
    val by = tile.by + if (s.source && large && tile.canSave) " · $source" else ""
    val label = if (large) {
        14
    } else if (strip) {
        11
    } else {
        12
    }
    val authorHeight = if (extra) 48 else 0
    val gap = if (!strip && !extra) 6 else 0
    val available = px(height - pad * 2 - gap - (if (actions) 48 else 0) - authorHeight) -
        sp(label) * ((if (meta.isEmpty()) 0f else 1.6f) + (if (extra) 0f else 1.6f))
    val family = when (s.font) {
        "Sans" -> "sans-serif"
        "Medium" -> "sans-serif-medium"
        else -> "serif"
    }
    val styled = SpannableString(tile.text).apply {
        setSpan(TypefaceSpan(family), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        if (s.font == "Italic") setSpan(StyleSpan(Typeface.ITALIC), 0, length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
    }
    val paint = TextPaint(Paint.ANTI_ALIAS_FLAG)
    var size = (
        (
            when {
                strip -> 16
                compact -> 18
                height >= 285 -> 30
                large -> 25
                else -> 22
            }
            ) + s.size
        ).coerceIn(14, 34)
    var lines: Int
    while (true) {
        paint.textSize = sp(size)
        val layout = StaticLayout.Builder.obtain(styled, 0, styled.length, paint, px(width - 2 * side).coerceAtLeast(1)).setIncludePad(false).build()
        lines = (available / (paint.fontSpacing + 1)).toInt().coerceAtLeast(1)
        if (layout.lineCount <= lines || size <= 14) break
        size--
    }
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
        setViewPadding(R.id.panel, px(side), px(pad), px(side), px(pad))
        setOnClickPendingIntent(R.id.panel, open(tile.target))
        fun line(view: Int, text: CharSequence, sz: Int, color: Int, visible: Boolean = true) {
            setTextViewText(view, text)
            setTextColor(view, color)
            setTextViewTextSize(view, TypedValue.COMPLEX_UNIT_SP, sz.toFloat())
            setViewVisibility(view, if (visible) View.VISIBLE else View.GONE)
            setInt(view, "setGravity", gravity or Gravity.CENTER_VERTICAL)
        }
        line(R.id.date, meta, label, colors[2], meta.isNotEmpty())
        line(R.id.quote, styled, size, colors[1])
        setInt(R.id.quote, "setMaxLines", lines)
        setContentDescription(R.id.quote, tile.text + " · " + tile.by)
        line(R.id.author, by, label, colors[2])
        setViewPadding(R.id.author, 0, px(gap), 0, 0)
        setInt(R.id.author, "setMinimumHeight", px(authorHeight))
        if (extra) setOnClickPendingIntent(R.id.author, open(tile.profile))
        setViewVisibility(R.id.actions, if (actions) View.VISIBLE else View.GONE)
        line(R.id.save, if (tile.saved) "Saved ✓" else "Save", 14, colors[1], s.bookmark)
        line(R.id.write, "Reflect", 14, colors[1], s.reflect)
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
        val tile = repo.tile(s)
        val t = repo.daily(s)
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
