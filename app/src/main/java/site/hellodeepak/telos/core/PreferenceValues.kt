// Compose uses PascalCase and the shared Telos package across feature directories.
@file:Suppress("InvalidPackageDeclaration")

package site.hellodeepak.telos

import androidx.room.withTransaction
import java.time.LocalTime

internal fun State.pref(key: String) = value(key, options[key]?.initial.orEmpty())
internal fun State.number(key: String) = pref(key).toIntOrNull() ?: 0
internal fun State.order(key: String, defaults: List<String>) = value(key).ordered(defaults)
internal fun State.motionOff() = has("still") || has("noDecor")
internal fun inWindow(now: LocalTime, from: LocalTime, until: LocalTime) = if (from <= until) {
    now >= from &&
        now < until
} else {
    now >= from || now < until
}

internal fun State.appearance() = map.displayTheme(theme, now.toLocalTime())

internal fun Map<String, String>.themeTimes() = if ("schedule" in this) {
    listOf("dusk", "dawn").map { LocalTime.parse(get(it) ?: options.getValue(it).initial) }
} else {
    emptyList()
}

internal fun Map<String, String>.displayTheme(base: String, time: LocalTime): String {
    val times = themeTimes()
    if (times.isEmpty()) return base
    return if (inWindow(time, times.first(), times.last())) get("nightTheme") ?: "Charcoal" else "Ivory"
}

internal suspend fun Repository.resetPanel(panel: Panel?) {
    val groups = panel?.let { listOf(it) } ?: panels
    db.withTransaction {
        groups.flatMap { it.resetKeys }.forEach { dao.remove(it) }
        if (panel == null || panel.id == "widgets") {
            dao.remove(NEXT_WIDGET)
            context.widgets().forEach { dao.remove("widget$it") }
        }
    }
    if (panel == null || panel.id == "appearance") appearance("System")
    if (panel == null) setBackupSchedule(null)
    if (panel == null || panel.id == "updates") resetUpdates()
    reminders(context)
    context.updateWidgets()
}

private const val PERCENT = 100
internal fun State?.percent(key: String) = (this?.number(key) ?: PERCENT) / PERCENT.toFloat()
