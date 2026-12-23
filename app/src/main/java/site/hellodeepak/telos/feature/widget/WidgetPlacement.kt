@file:Suppress("InvalidPackageDeclaration")

package site.hellodeepak.telos

import androidx.room.withTransaction
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal const val NEXT_WIDGET = "widget:placement"
internal const val PLACEMENT_MINUTES = 15L
private val placementWindow = TimeUnit.MINUTES.toMillis(PLACEMENT_MINUTES)

// Some launchers open their own picker without delivering the pin result. A short-lived
// handoff is valid only for a new ID. Existing copies may have no saved row at all.
@Serializable
internal data class WidgetPlacement(
    val token: String,
    val style: Style,
    val existing: Set<Int>,
    val created: Long = System.currentTimeMillis()
) {
    fun valid(now: Long) = now - created in 0 until placementWindow

    fun target(ids: IntArray) = ids.singleOrNull { it > 0 && it !in existing }
}

internal fun String?.placement() = this?.let { Json.decodeFromString<WidgetPlacement>(it) }

internal suspend fun Repository.prepareWidget(style: Style, token: String) = withContext(Dispatchers.IO) {
    val request = WidgetPlacement(token, style, context.widgets().toSet())
    dao.put(Record(NEXT_WIDGET, Json.encodeToString(request)))
}

internal suspend fun Repository.cancelPlacement(token: String) {
    db.withTransaction {
        if (dao.read(NEXT_WIDGET).placement()?.token == token) dao.remove(NEXT_WIDGET)
    }
}

internal suspend fun Repository.finishPlacement(ids: IntArray) {
    if (dao.read(NEXT_WIDGET) == null) return
    val completed = db.withTransaction {
        val request = dao.read(NEXT_WIDGET).placement() ?: return@withTransaction null
        if (!request.valid(System.currentTimeMillis())) {
            dao.remove(NEXT_WIDGET)
            return@withTransaction null
        }
        val id = request.target(ids) ?: return@withTransaction null
        val key = "widget$id"
        if (dao.read(key) == null) dao.put(Record(key, Json.encodeToString(request.style)))
        dao.remove(NEXT_WIDGET)
        request.token
    }
    if (completed != null) pinnedDesigns.emit(completed)
}
