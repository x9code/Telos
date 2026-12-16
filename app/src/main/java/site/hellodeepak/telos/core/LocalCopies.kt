// Compose uses PascalCase and the shared Telos package across feature directories.
@file:Suppress("InvalidPackageDeclaration")

package site.hellodeepak.telos

import android.content.Context
import androidx.room.withTransaction
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val MAX_SNAPSHOTS = 3
private const val WEEK = 7L

internal val backupSections = listOf("Journal", "Bookmarks", "Progress")
internal fun Archive.subset(parts: Collection<String>) = copy(
    entries = if ("Journal" in parts) entries else emptyList(),
    bookmarks = if ("Bookmarks" in parts) bookmarks else emptySet(),
    reading = if ("Progress" in parts) reading else emptyMap(),
    annotations = annotations.filterKeys { key ->
        if (key.startsWith("group:") || key.startsWith("mark:")) "Bookmarks" in parts else "Progress" in parts
    }
)

private val portable = panels.filter { it.id in listOf("appearance", "nav", "reader", "access") }
    .flatMap { it.options }.associateBy { it.id }

internal fun portableValues(values: Map<String, String>) = values.filter { (key, value) ->
    portable[key]?.accepts(value) == true || key == "theme" && value in listOf("System", "Ivory", "Charcoal", "OLED")
}

internal suspend fun Repository.importPreferences(map: Map<String, String>) {
    val safe = portableValues(map)
    require(safe.isNotEmpty() && safe == map)
    db.withTransaction {
        portable.keys.forEach { dao.remove(it) }
        safe.filterKeys { it != "theme" }.forEach { (key, value) -> dao.put(Record(key, value)) }
    }
    safe["theme"]?.let { appearance(it) }
    context.updateWidgets()
}

internal fun Repository.snapshots(): List<File> = File(context.noBackupFilesDir, "snapshots").listFiles().orEmpty()
    .filter { it.extension == "sealed" }.sortedByDescending { it.name }

internal suspend fun Repository.takeSnapshot() {
    val data = archive()
    val dir = File(context.noBackupFilesDir, "snapshots").apply { mkdirs() }
    val id = data.created.toString()
    val encrypted = vault.seal(Note(id, text = Json.encodeToString(data)))
    val temp = File(dir, "$id.tmp")
    try {
        temp.outputStream().use {
            it.write(encrypted.sealedText.toByteArray())
            it.fd.sync()
        }
        check(temp.renameTo(File(dir, "$id.sealed")))
        snapshots().drop(MAX_SNAPSHOTS).forEach { it.delete() }
    } finally {
        temp.delete()
    }
}

internal fun Repository.openSnapshot(file: File): Archive {
    require(file in snapshots())
    val note = vault.open(Diary(file.nameWithoutExtension, file.readText(), 0))
    return Json.decodeFromString(note.text)
}

internal suspend fun Repository.setBackupSchedule(value: String?) {
    val manager = WorkManager.getInstance(context)
    if (value == null) {
        dao.remove("localSchedule")
        manager.cancelUniqueWork("localBackup")
    } else {
        dao.put(Record("localSchedule", value))
        val days = if (value == "Daily") 1L else WEEK
        val request = PeriodicWorkRequestBuilder<SnapshotWorker>(days, TimeUnit.DAYS).build()
        manager.enqueueUniquePeriodicWork("localBackup", ExistingPeriodicWorkPolicy.UPDATE, request)
    }
}

class SnapshotWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = try {
        val repo = applicationContext.repo
        if (repo.dao.read("localSchedule") != null) repo.takeSnapshot()
        Result.success()
    } catch (_: Exception) {
        Result.retry()
    }
}
