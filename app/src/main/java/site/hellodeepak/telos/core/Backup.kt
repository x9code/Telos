package site.hellodeepak.telos

import androidx.room.withTransaction
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.*
import javax.crypto.spec.*
import kotlinx.coroutines.flow.first
import kotlinx.serialization.*
import kotlinx.serialization.json.Json

@Serializable data class Archive(val created: Long, val entries: List<Note>, val bookmarks: Set<String>, val reading: Map<String, String>, val annotations: Map<String, String> = emptyMap()) {
    init {
        require(annotations.keys.all { it.matches(Regex("study:[mr][0-9]+")) || it.matches(Regex("volume:[0-9]+")) || it.startsWith("group:") || it.matches(Regex("mark:lesson-[a-z0-9-]+:[0-9a-f]{64}")) })
        require(entries.map { it.id }.distinct().size == entries.size)
        require(entries.all { it.id.length in 1..64 && it.folder in listOf("Journal", "Archive", "Trash") })
        require(reading.values.all { it == "done" || (it.toIntOrNull() ?: -1) in 0..10000 })
    }
}

@Serializable private data class Envelope(val version: Int, val salt: String, val nonce: String, val body: String)
object Backup {
    private const val VERSION = 1
    private val aad = "site.hellodeepak.telos.backup.v1".toByteArray()
    private fun key(password: String, salt: ByteArray): SecretKeySpec {
        require(salt.size == 16)
        val spec = PBEKeySpec(password.toCharArray(), salt, 600000, 256)
        return try {
            SecretKeySpec(SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded, "AES")
        } finally {
            spec.clearPassword()
        }
    }
    fun encode(data: Archive, password: String): String {
        require(password.length >= 12)
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key(password, salt))
        cipher.updateAAD(aad)
        val bytes = cipher.doFinal(Json.encodeToString(data).toByteArray())
        val enc = Base64.getEncoder()
        return Json.encodeToString(Envelope(VERSION, enc.encodeToString(salt), enc.encodeToString(cipher.iv), enc.encodeToString(bytes)))
    }
    fun decode(file: String, password: String): Archive {
        val envelope = Json.decodeFromString<Envelope>(file)
        require(envelope.version == VERSION)
        val dec = Base64.getDecoder()
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        val iv = dec.decode(envelope.nonce)
        require(iv.size == 12)
        cipher.init(Cipher.DECRYPT_MODE, key(password, dec.decode(envelope.salt)), GCMParameterSpec(128, iv))
        cipher.updateAAD(aad)
        return Json.decodeFromString(String(cipher.doFinal(dec.decode(envelope.body)), Charsets.UTF_8))
    }
}
suspend fun Repository.archive() = db.withTransaction {
    val rows = dao.all()
    Archive(
        System.currentTimeMillis(),
        dao.diary().first().map(vault::open),
        rows.filter { it.id.startsWith("save") }.map { it.id.drop(4) }.toSet(),
        rows.filter { it.id.startsWith("read:") }.associate { it.id.drop(5) to it.value },
        rows.filter { it.id.startsWith("study:") || it.id.startsWith("volume:") || it.id.startsWith("group:") || it.id.startsWith("mark:") }.associate { it.id to it.value }
    )
}
suspend fun Repository.restore(data: Archive, replace: Boolean) {
    val sealed = data.entries.map(vault::seal)
    db.withTransaction {
        val old = dao.diary().first().map { it.id }.toSet()
        val rows = dao.all()
        if (replace) {
            old.forEach { dao.erase(it) }
            rows.filter { it.id.startsWith("study:") || it.id.startsWith("volume:") || it.id.startsWith("group:") || it.id.startsWith("mark:") || it.id.startsWith("save") || it.id.startsWith("read:") }.forEach { dao.remove(it.id) }
        }
        sealed.filter { replace || it.id !in old }.forEach { dao.save(it) }
        data.bookmarks.forEach { dao.put(Record("save" + it, "yes")) }
        data.annotations.forEach { (k, v) -> if (replace || dao.read(k) == null) dao.put(Record(k, v)) }
        data.reading.forEach { (k, v) -> if (replace || dao.read("read:$k") == null) dao.put(Record("read:$k", v)) }
    }
}
