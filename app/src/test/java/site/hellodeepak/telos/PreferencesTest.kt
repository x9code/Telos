package site.hellodeepak.telos

import java.time.ZonedDateTime
import org.junit.Assert.*
import org.junit.Test

class PreferencesTest {
    @Test fun defaultsAreValidAndSearchReachesEveryOption() {
        val all = panels.flatMap { it.options }
        assertEquals(all.size, options.size)
        panels.forEach { section ->
            assertTrue(section.matches(section.title))
            section.options.forEach {
                assertTrue(it.label, section.matches(it.label))
                assertTrue(it.id, it.accepts(if (it.flag) "yes" else it.initial))
            }
        }
        assertEquals("nav", panels.single { it.matches("refraction") }.id)
    }

    @Test fun portableFilesRejectSecretsAndInvalidValues() {
        val values = mapOf(
            "defaultTags" to "private", "name" to "example", "lock" to "yes",
            "study:r1" to "done", "barHeight" to "-5", "size" to "19",
            "noDrag" to "yes", "dawn" to "99:90", "accent" to "invalid", "theme" to "OLED"
        )
        assertEquals(setOf("size", "noDrag", "theme"), portableValues(values).keys)
    }

    @Test fun orderAlwaysKeepsEveryTabAndDoesNotRepeat() {
        val tabs = listOf("Today", "Learn", "Explore", "Journal", "Library")
        assertEquals(listOf("Library", "Today", "Learn", "Explore", "Journal"), "Library|Today|Today|broken".ordered(tabs))
        assertEquals(tabs, "".ordered(tabs))
    }

    @Test fun reminderRespectsQuietHoursAndWeekdays() {
        val start = ZonedDateTime.parse("2026-12-18T20:30:00+05:30")
        val prefs = mapOf("reminder" to "08:00", "weekdays" to "Mon|Tue", "quietHours" to "yes")
        assertEquals(21, prefs.nextReminder("reminder", start)?.dayOfMonth)
        assertNull((prefs + ("muteAlerts" to "yes")).nextReminder("reminder", start))
        assertNull((prefs + ("reminder" to "23:30")).nextReminder("reminder", start))
        assertNull((prefs + ("reminder" to "06:10")).nextReminder("reminder", start))
        assertNotNull((prefs + ("reminder" to "07:00")).nextReminder("reminder", start))
    }

    @Test fun partialArchivesDoNotIncludeOtherScopes() {
        val sample = Archive(0, listOf(Note("a")), setOf("t"), mapOf("x" to "1"), mapOf("group:a" to "set", "volume:1" to "0,0"))
        val saved = sample.subset(listOf("Bookmarks"))
        assertTrue(saved.entries.isEmpty() && saved.reading.isEmpty())
        assertEquals(setOf("group:a"), saved.annotations.keys)
        assertEquals(setOf("volume:1"), sample.subset(listOf("Progress")).annotations.keys)
        assertEquals(sample, sample.subset(backupSections))
    }

    @Test fun resetKeysNeverIncludeSavedContent() {
        val keys = panels.flatMap { it.resetKeys }
        assertFalse(keys.any { it.startsWith("save") || it.historyKey() || it.startsWith("group:") || it == "ready" })
    }
}
