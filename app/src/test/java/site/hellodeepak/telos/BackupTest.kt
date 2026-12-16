package site.hellodeepak.telos

import org.junit.Assert.*
import org.junit.Test

class BackupTest {
    private val sample = Archive(1, listOf(Note("sample", text = "Private journal text")), setOf("mill"), mapOf("lesson-mill" to "1"))
    private val password = "sample passphrase"

    @Test fun roundTrip() {
        val file = Backup.encode(sample, password)
        assertFalse(file.contains("Private journal text"))
        assertEquals(sample, Backup.decode(file, password))
        assertThrows(Exception::class.java) { Backup.decode(file, "incorrect password") }
        assertThrows(Exception::class.java) { Backup.decode(file.dropLast(3), password) }
        assertThrows(Exception::class.java) { Backup.decode(file.replace("version\":1", "version\":2"), password) }
    }

    @Test fun invalidInput() {
        assertThrows(IllegalArgumentException::class.java) { sample.copy(entries = sample.entries + sample.entries) }
        assertThrows(IllegalArgumentException::class.java) { sample.copy(reading = mapOf("bad" to "999999999")) }
    }
}
