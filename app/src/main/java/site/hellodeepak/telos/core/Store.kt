package site.hellodeepak.telos

import android.app.Application
import android.content.Context
import android.security.keystore.*
import android.util.Base64
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import androidx.room.*
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.qualifiers.ApplicationContext
import java.security.KeyStore
import java.time.*
import javax.crypto.*
import javax.crypto.spec.GCMParameterSpec
import javax.inject.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

@HiltAndroidApp class Telos : Application() {
    @Inject lateinit var repo: Repository
}
val Context.repo get() = (applicationContext as Telos).repo
val Context.preferences by preferencesDataStore("appearance")

@Entity data class Record(@PrimaryKey val id: String, val value: String, val stamp: Long = System.currentTimeMillis())

@Entity data class Diary(@PrimaryKey val id: String, val sealedText: String, val stamp: Long)

@Entity data class Selection(@PrimaryKey val token: String, val thought: String)

@Dao interface Shelf {
    @Query("SELECT * FROM Record ORDER BY stamp DESC")
    fun watch(): Flow<List<Record>>

    @Query("SELECT * FROM Record")
    suspend fun all(): List<Record>

    @Query("SELECT value FROM Record WHERE id=:id")
    suspend fun read(id: String): String?

    @Upsert suspend fun put(r: Record)

    @Query("DELETE FROM Record WHERE id=:id")
    suspend fun remove(id: String)

    @Query("SELECT * FROM Diary ORDER BY stamp DESC")
    fun diary(): Flow<List<Diary>>

    @Upsert suspend fun save(d: Diary)

    @Query("DELETE FROM Diary WHERE id=:id")
    suspend fun erase(id: String)

    @Query("SELECT thought FROM Selection WHERE token=:token")
    suspend fun selected(token: String): String?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun select(s: Selection)
}

@Database(entities = [Record::class, Diary::class, Selection::class], version = 1)
abstract class Storage : RoomDatabase() {
    abstract fun shelf(): Shelf
}

@Serializable data class Note(val id: String, val title: String = "", val text: String = "", val prompt: String = "", val tags: String = "", val created: Long = System.currentTimeMillis(), val pinned: Boolean = false, val folder: String = "Journal", val updated: Long = created)
class Vault {
    private val key by lazy {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        store.getKey("telos.notes", null) as? SecretKey ?: KeyGenerator.getInstance("AES", "AndroidKeyStore").apply {
            init(
                KeyGenParameterSpec.Builder("telos.notes", KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build()
            )
        }.generateKey()
    }
    fun seal(n: Note): Diary {
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key)
        c.updateAAD(n.id.toByteArray())
        val bytes = c.iv + c.doFinal(Json.encodeToString(n).toByteArray())
        return Diary(n.id, Base64.encodeToString(bytes, Base64.NO_WRAP), n.updated)
    }
    fun open(d: Diary): Note {
        val bytes = Base64.decode(d.sealedText, Base64.NO_WRAP)
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12))
        c.updateAAD(d.id.toByteArray())
        return Json.decodeFromString(String(c.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8))
    }
}

@Singleton class Repository @Inject constructor(@param:ApplicationContext val context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val db by lazy { Room.databaseBuilder(context, Storage::class.java, "telos.db").build() }
    val dao get() = db.shelf()
    val vault = Vault()
    val catalogue = Catalogue(context)
    val study by lazy { context.loadStudy() }
    val book = scope.async { context.assets.open("book.json").bufferedReader().use { Json.decodeFromString<Book>(it.readText()) } }
    val theme = context.preferences.data.map { it[stringPreferencesKey("theme")] ?: "System" }
    suspend fun appearance(value: String) {
        context.preferences.edit { it[stringPreferencesKey("theme")] = value }
    }
    suspend fun toggle(id: String) = db.withTransaction {
        if (dao.read(id) == null) dao.put(Record(id, "yes")) else dao.remove(id)
    }
    suspend fun style(id: Int) = dao.read("widget$id")?.let { Json.decodeFromString<Style>(it) } ?: Style()
    suspend fun daily(style: Style = Style(), now: ZonedDateTime = ZonedDateTime.now()): Thought {
        val b = book.await()
        val date = DailyQuotationProvider.day(now, LocalTime.parse(style.time))
        val filter = style.filter
        val saved = if (filter == "Saved") dao.all().map { it.id }.toSet() else emptySet()
        val pool = b.pool.filter {
            val c = b.chapter(it)
            when (filter) {
                "Saved" -> "save" + it.id in saved
                else -> filter in listOf(c.name, c.school, c.topic, "Daily", "Questions", "Practice", "Concept", "Quick journal", "Evening", "Time reflection", "Continue reading")
            }
        }.ifEmpty { b.pool }
        val token = "$date|$filter"
        return db.withTransaction {
            val pick = DailyQuotationProvider.pick(pool, date, dao.selected(token))
            dao.select(Selection(token, pick.id))
            pick
        }
    }
}
