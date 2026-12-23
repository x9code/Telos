@file:Suppress("InvalidPackageDeclaration")

package site.hellodeepak.telos

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.room.withTransaction
import java.time.LocalTime
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

fun Context.widgets() = AppWidgetManager.getInstance(this).getAppWidgetIds(ComponentName(this, Wisdom::class.java))

private val dailyChoices = listOf(
    "Daily", "Saved", "Questions", "Practice", "Evening", "Time reflection",
    "Concept", "Continue reading", "Quick journal"
)

internal fun Book.widgetFilters() = linkedMapOf(
    "Daily choices" to dailyChoices,
    "Thinker" to chapters.map { it.name },
    "School" to chapters.map { it.school }.distinct(),
    "Topic" to chapters.map { it.topic }.distinct()
)

internal data class WidgetContent(val thought: Thought, val tile: Tile, val source: String) {
    fun frame(
        id: Int,
        style: Style,
        theme: String,
        wallpaper: WidgetWallpaper?
    ) = WidgetFrame(id, style, tile, theme, source, thought.id, wallpaper)
}

internal suspend fun Repository.widgetContent(style: Style): WidgetContent {
    val thought = daily(style)
    return WidgetContent(thought, tile(style, thought), book.await().chapter(thought).work)
}

internal data class WidgetCopy(val id: Int, val style: Style, val size: WidgetSize, val variants: Int)

internal data class WidgetHome(
    val copies: List<WidgetCopy>,
    val filters: Map<String, List<String>>,
    val canPin: Boolean,
    val theme: String,
    val wallpaper: WidgetWallpaper?,
    val opaque: Boolean,
    val still: Boolean,
    val next: WidgetPlacement? = null
) {
    fun sample(style: Style) = style.accessiblePaper(opaque).forWallpaper(wallpaper)
}

internal suspend fun Context.readWidgetHome(landscape: Boolean) = withContext(Dispatchers.IO) {
    val manager = AppWidgetManager.getInstance(this@readWidgetHome)
    val settings = repo.dao.all().associate { it.id to it.value }
    val pending = settings[NEXT_WIDGET].placement()?.takeIf { it.valid(System.currentTimeMillis()) }
    val ids = widgets()
    val copies = ids.sorted().map { id ->
        val options = manager.getAppWidgetOptions(id)
        val variants = options.widgetSizes().size.takeIf { it > 0 } ?: 2
        // A launcher may open Configure before its first widget update.
        val style = if (pending != null && pending.target(ids) == id && "widget$id" !in settings) {
            pending.style
        } else {
            repo.style(id)
        }
        WidgetCopy(id, style, options.currentWidgetSize(landscape), variants)
    }
    WidgetHome(
        copies,
        repo.book.await().widgetFilters(),
        manager.isRequestPinAppWidgetSupported,
        settings.displayTheme(repo.theme.first(), LocalTime.now()),
        homeColors(),
        "opaque" in settings || "contrast" in settings,
        "still" in settings || "noDecor" in settings,
        pending
    )
}

// Applying a look must never replace another copy's content, gestures or schedule.
internal fun Style.withAppearance(from: Style) = copy(
    theme = from.theme,
    font = from.font,
    size = from.size,
    align = from.align,
    opacity = from.opacity,
    light = from.light,
    padding = from.padding,
    radius = from.radius,
    glassIntensity = from.glassIntensity,
    autoContrast = from.autoContrast,
    glassTint = from.glassTint
)

internal class WidgetRemoved : IllegalStateException()

internal suspend fun Repository.writeWidget(id: Int, draft: Style, all: Boolean) {
    val installed = context.widgets()
    if (id !in installed) throw WidgetRemoved()
    db.withTransaction {
        dao.put(Record("widget$id", Json.encodeToString(draft)))
        val pending = dao.read(NEXT_WIDGET).placement()
        if (pending != null && (id !in pending.existing || pending.style == draft)) dao.remove(NEXT_WIDGET)
        if (all) {
            installed.filter { it != id }.forEach { other ->
                val updated = style(other).withAppearance(draft)
                dao.put(Record("widget$other", Json.encodeToString(updated)))
            }
        }
    }
}

// Once Save has been pressed, finish the submission even if the activity rotates.
internal suspend fun Repository.saveWidget(id: Int, draft: Style, all: Boolean) = scope.async {
    writeWidget(id, draft, all)
    context.updateWidgets()
}.await()

private const val DESIGN = "widgetDesign"
internal val pinnedDesigns = MutableSharedFlow<String>(replay = 1)

// Android only assigns the new widget ID after the user accepts the launcher prompt.
// Give each request its own explicit one-shot callback, including across process death.
internal suspend fun Context.pinWidget(style: Style, home: WidgetHome, token: String): Boolean {
    val manager = AppWidgetManager.getInstance(this)
    val provider = ComponentName(this, Wisdom::class.java)
    val result = Intent(this, WidgetPinned::class.java).setAction(token).putExtra(DESIGN, Json.encodeToString(style))
    val callback = PendingIntent.getBroadcast(
        this,
        0,
        result,
        PendingIntent.FLAG_MUTABLE or PendingIntent.FLAG_ONE_SHOT
    )
    val preview = withContext(Dispatchers.Default) {
        val frame = repo.widgetContent(style).frame(0, home.sample(style), home.theme, home.wallpaper)
        val size = previewSizes.getValue("Medium")
        render(frame, size.width, size.height)
    }
    val extras = Bundle().apply { putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, preview) }
    return manager.requestPinAppWidget(provider, extras, callback)
}

internal fun newPinToken() = UUID.randomUUID().toString()

class WidgetPinned : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val token = intent.action ?: return
        val design = intent.getStringExtra(DESIGN) ?: return
        dispatch(context) {
            // A launcher that ran Configure during pinning may have already saved a design.
            if (id in context.widgets()) {
                context.repo.db.withTransaction {
                    val dao = context.repo.dao
                    if (dao.read("widget$id") == null) dao.put(Record("widget$id", design))
                    if (dao.read(NEXT_WIDGET).placement()?.token == token) dao.remove(NEXT_WIDGET)
                }
                pinnedDesigns.emit(token)
            }
        }
    }
}
