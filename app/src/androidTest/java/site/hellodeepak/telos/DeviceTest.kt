package site.hellodeepak.telos

import android.content.Context
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.room.Room
import androidx.room.withTransaction
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class StorageTest {
    private val ctx get() = ApplicationProvider.getApplicationContext<Context>()

    @Test fun portableBackupAndPrint() = runBlocking {
        val repo = ctx.repo
        val sample = repo.archive()
        val pass = "testing a sample only"
        val file = withContext(Dispatchers.Default) { Backup.encode(sample, pass) }
        val decoded = withContext(Dispatchers.Default) { Backup.decode(file, pass) }
        assertEquals(sample, decoded)
        repo.restore(decoded, false)
        val t = repo.daily()
        val c = repo.book.await().chapter(t)
        for (height in listOf(1080, 1350, 1920)) {
            val image = ctx.printThought(t, c, "Sage", height, true, true)
            assertEquals(height, image.height)
            assertEquals(1080, image.width)
            image.recycle()
        }
    }

    @Test fun encryptAndRejectTampering() {
        val vault = Vault()
        val n = Note("private", text = "local entry", tags = "test")
        val record = vault.seal(n)
        assertFalse(record.sealedText.contains(n.text))
        assertEquals(n, vault.open(record))
        assertNotEquals(record.sealedText, vault.seal(n).sealedText)
        assertTrue(runCatching { vault.open(record.copy(id = "other")) }.isFailure)
    }

    @Test fun recordsSurviveRollback() = runBlocking {
        val db = Room.inMemoryDatabaseBuilder(ctx, Storage::class.java).build()
        try {
            val dao = db.shelf()
            dao.put(Record("key", "first"))
            runCatching {
                db.withTransaction {
                    dao.put(Record("key", "second"))
                    error("rollback")
                }
            }
            assertEquals("first", dao.read("key"))
            dao.remove("key")
            assertNull(dao.read("key"))
        } finally {
            db.close()
        }
    }

    @Test fun settingsResetPreservesPrivateRecordsAndSnapshot() = runBlocking {
        val repo = ctx.repo
        val id = java.util.UUID.randomUUID().toString()
        val note = Note(id, text = java.util.UUID.randomUUID().toString())
        val key = "read:$id"
        val original = repo.dao.read("writingSize")
        val before = repo.snapshots()
        try {
            repo.dao.save(repo.vault.seal(note))
            repo.dao.put(Record(key, "4"))
            repo.dao.put(Record("writingSize", "28"))
            repo.takeSnapshot()
            val file = (repo.snapshots() - before.toSet()).single()
            assertFalse(file.readText().contains(note.text))
            assertTrue(repo.openSnapshot(file).entries.any { it == note })
            repo.resetPanel(panels.single { it.id == "journal" })
            assertNull(repo.dao.read("writingSize"))
            assertEquals("4", repo.dao.read(key))
            assertTrue(repo.archive().entries.any { it == note })
        } finally {
            repo.dao.erase(id)
            repo.dao.remove(key)
            if (original != null) repo.dao.put(Record("writingSize", original))
            (repo.snapshots() - before.toSet()).forEach { it.delete() }
        }
        Unit
    }

    @Test fun offlineDefinitions() = runBlocking {
        val repo = ctx.repo
        val dictionary = repo.dictionary
        val courage = dictionary.lookup("“Courage,”", repo)
        assertTrue(courage.meanings.any { it.contains("fear") })
        assertEquals("child", dictionary.lookup("children", repo).word)
        val term = repo.book.await().chapters.first().terms.first()
        assertEquals(term.meaning, dictionary.lookup(term.word, repo).meanings.first())
        assertTrue(dictionary.lookup("qqzxyzzy", repo).meanings.isEmpty())
        assertTrue(dictionary.license().contains("WordNet 3.0 Copyright"))
    }

    @Test fun widgetVariantsMatchToday() = runBlocking {
        val repo = ctx.repo
        val thought = repo.daily()
        val styles = listOf(
            Style(),
            Style(theme = "Charcoal", font = "Italic"),
            Style(theme = "Transparent", opacity = 40),
            Style(theme = "Sage", date = true, source = true, bookmark = true, reflect = true),
            Style().selectPaper(GLASS_PAPER).copy(glassIntensity = 100)
        )
        for (s in styles) {
            val tile = repo.tile(s, thought)
            assertEquals(thought.id, tile.target)
            for ((w, h) in listOf(106 to 48, 130 to 130, 210 to 130, 280 to 62, 280 to 130, 280 to 210, 310 to 300, 360 to 130, 360 to 210, 360 to 300)) {
                val frame = WidgetFrame(12345, s, tile, "Ivory", "Source", thought.id)
                val view = ctx.render(frame, w, h).apply(ctx, FrameLayout(ctx))
                val text = view.findViewById<TextView>(R.id.quote)
                assertEquals(thought.text, text.text.toString())
                assertTrue(text.maxLines > 0)
                val density = ctx.resources.displayMetrics.density
                fun exact(dp: Int) = android.view.View.MeasureSpec.makeMeasureSpec((dp * density).toInt(), android.view.View.MeasureSpec.EXACTLY)
                view.measure(exact(w), exact(h))
                view.layout(0, 0, view.measuredWidth, view.measuredHeight)
                assertTrue(text.height > 0 && text.bottom <= view.height)
                val actions = view.findViewById<android.view.View>(R.id.actions)
                if (s.bookmark && h >= 300) {
                    assertEquals(android.view.View.VISIBLE, actions.visibility)
                    assertTrue(actions.bottom <= view.height)
                    assertTrue(view.findViewById<android.view.View>(R.id.save).hasOnClickListeners())
                }
            }
        }
    }
}
class DeviceTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()
    private fun visible(label: String) {
        rule.waitUntil(10000) { rule.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun click(label: String) {
        visible(label)
        val target = rule.onAllNodesWithText(label).onFirst().performScrollTo()
        // performScrollTo sees the whole viewport, including the area behind the floating tabs.
        val tab = SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab) and (hasText("Today") or hasContentDescription("Today"))
        val barTop = rule.onAllNodes(tab).fetchSemanticsNodes().maxOfOrNull { it.boundsInRoot.top }
        if (barTop != null) {
            val bounds = target.fetchSemanticsNode().boundsInRoot
            val overlap = bounds.bottom - barTop
            if (overlap > 0f) {
                val scroll = hasScrollAction() and hasAnyDescendant(hasText(label))
                rule.onAllNodes(scroll).onFirst().performSemanticsAction(SemanticsActions.ScrollBy) {
                    it(0f, overlap + bounds.height / 2)
                }
                assertTrue(target.fetchSemanticsNode().boundsInRoot.center.y < barTop)
            }
        }
        target.performClick()
    }
    private fun start() {
        rule.waitUntil(15000) { rule.onAllNodesWithText("Begin").fetchSemanticsNodes().isNotEmpty() || rule.onAllNodesWithText("Today").fetchSemanticsNodes().isNotEmpty() }
        if (rule.onAllNodesWithText("Begin").fetchSemanticsNodes().isNotEmpty())click("Explore without setup")
        visible("Today")
    }

    @Test fun nestedBackAndWidgetEditor() {
        start()
        rule.onNodeWithContentDescription("Settings").performClick()
        click("Home screen widgets")
        click("Design a new widget")
        visible("Preview · Medium  ▾")
        rule.onNodeWithText("Preview · Medium  ▾").performClick()
        rule.onNodeWithText("Compact").performClick()
        visible("Preview · Compact  ▾")
        rule.onNodeWithText("Time").performClick()
        click("Show current time")
        click("Show seconds")
        rule.onNodeWithText("Style").performClick()
        click("Liquid Glass")
        click("Automatic text contrast")
        visible("Light text")
        click("Automatic text contrast")
        rule.onNodeWithText("Light text").assertDoesNotExist()
        val intensity = rule.onNodeWithContentDescription("Glass intensity")
        intensity.performSemanticsAction(SemanticsActions.SetProgress) { it(85f) }
        visible("85%")
        click("Soft Glass")
        visible("85%")
        rule.onNodeWithText("Tinted").assertDoesNotExist()
        rule.activityRule.scenario.recreate()
        visible("85%")
        click("Liquid Glass")
        visible("85%")
        rule.onNodeWithContentDescription("Sage").performScrollTo().performClick()
        intensity.assertDoesNotExist()
        visible("Preview · Compact  ▾")
        rule.onNodeWithText("Time").performClick()
        rule.onNodeWithText("Show seconds").assertIsOn()
        rule.onNodeWithText("‹  Back").performClick()
        visible("Design a new widget")
        click("‹  Back")
        visible("Appearance")
    }

    @Test fun preferenceSpacingAndTabs() {
        start()
        rule.onNodeWithContentDescription("Settings").performClick()
        click("Your profile")
        visible("Interests")
        click("Knowledge")
        fun bounds(label: String) = rule.onNodeWithText(label).fetchSemanticsNode().boundsInRoot
        val a = bounds("Freedom")
        val b = bounds("Time")
        val c = bounds("Happiness")
        if (b.left > a.left) {
            assertEquals(a.width, b.width, 2f)
            assertEquals(b.left - a.right, c.top - a.bottom, 2f)
        }
        rule.onNode(hasText("Library") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
        visible("Search saved items")
        rule.onNode(hasText("Today") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
        visible("Interests")
    }

    @Test fun settingsSearchChangesAndResetsOnlyNavigation() {
        start()
        rule.onNodeWithContentDescription("Settings").performClick()
        visible("Search settings")
        rule.onNode(hasSetTextAction()).performTextInput("Refraction")
        rule.onNode(hasSetTextAction()).performImeAction()
        click("Navigation & motion")
        visible("Refraction")
        click("Low")
        rule.waitUntil(10000) { rule.onAllNodes(hasText("Low") and isSelected()).fetchSemanticsNodes().isNotEmpty() }
        click("All navigation & motion settings")
        click("Reset navigation & motion")
        rule.onNodeWithText("Confirm").performClick()
        rule.waitUntil(10000) { rule.onAllNodes(hasText("Low") and isSelected()).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun settingsCategoriesOpenAndReturn() {
        start()
        rule.onNodeWithContentDescription("Settings").performClick()
        val screens = listOf(
            "Appearance" to "Paper tone",
            "Today & daily wisdom" to "Today sections",
            "Reading" to "Page margins",
            "Learning" to "Manage course progress",
            "Journal & reflection" to "Default template",
            "Notifications & reminders" to "Enable notifications",
            "Books & storage" to "Wi-Fi only downloads",
            "Privacy & security" to "Privacy dashboard",
            "Backup & data" to "Local snapshots",
            "Accessibility" to "High contrast",
            "About Telos" to "Open-source licenses"
        )
        for ((title, option) in screens) {
            click(title)
            visible(option)
            click("‹  Back")
            visible("Search settings")
        }
    }

    @Test fun settingsSurviveRecreation() {
        start()
        rule.onNodeWithContentDescription("Settings").performClick()
        click("Accessibility")
        click("Larger touch targets")
        rule.waitUntil(10000) { rule.onAllNodes(hasText("Larger touch targets") and isOn()).fetchSemanticsNodes().isNotEmpty() }
        rule.activityRule.scenario.recreate()
        visible("Larger touch targets")
        rule.onNodeWithText("Larger touch targets").assertIsOn()
        click("Larger touch targets")
        rule.waitUntil(10000) { rule.onAllNodes(hasText("Larger touch targets") and isOff()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test fun openBookFromLearn() {
        start()
        rule.onNode(hasText("Learn") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
        click("Browse all →")
        visible("Title, author, subject or language")
        rule.onNode(hasSetTextAction()).performTextInput("Aurelius")
        rule.onNode(hasSetTextAction()).performImeAction()
        click("Meditations")
        rule.waitUntil(15000) { listOf("Read book", "Resume book").any { rule.onAllNodesWithText(it).fetchSemanticsNodes().isNotEmpty() } }
        if (rule.onAllNodesWithText("Read book").fetchSemanticsNodes().isEmpty())click("Resume book") else click("Read book")
        visible("Full licence")
        if (rule.onAllNodesWithText("Start reading").fetchSemanticsNodes().isEmpty())click("Continue reading") else click("Start reading")
        visible("Find")
        rule.onNodeWithContentDescription("Book position").assertDoesNotExist()
        rule.onNodeWithContentDescription("Jump to reading position").performClick()
        rule.onNodeWithContentDescription("Book position").assertIsDisplayed()
        rule.onNodeWithText("Cancel").performClick()
        rule.onNodeWithContentDescription("Book position").assertDoesNotExist()
        rule.onNodeWithText("Find").performClick()
        visible("Find in this book")
        rule.onNode(hasSetTextAction()).performTextInput("first book")
        rule.onNode(hasSetTextAction()).performImeAction()
        // Wait for the first result before scrolling to the later chapter heading.
        visible("FIRST BOOK")
        val chapter = hasText("THE FIRST BOOK")
        rule.onNode(hasScrollToIndexAction()).performScrollToNode(chapter)
        rule.onNode(chapter).performClick()
        visible("Contents")
        visible("THE FIRST BOOK")
    }

    @Test fun readingAndSearch() {
        start()
        rule.onNode(hasText("Explore") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
        visible("Search Telos")
        rule.onNode(hasSetTextAction()).performTextInput("hume")
        click("David Hume")
        click("Will the bus come tomorrow?")
        visible("Reading preferences")
        if (rule.onAllNodesWithText("Next passage →").fetchSemanticsNodes().isEmpty()) click("Previous passage") else click("Next passage →")
        rule.onNode(hasText("Learn") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
        visible("Continue reading")
    }

    @Test fun studyOutlineAndRecall() {
        start()
        rule.onNode(hasText("Learn") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
        click("From logic to the good life")
        visible("Topic, thinker or phrase")
        rule.onNode(hasSetTextAction()).performTextInput("Nyaya")
        rule.onNode(hasSetTextAction()).performImeAction()
        visible("Classical Indian Philosophy")
        rule.onNodeWithText("Classical Indian Philosophy").performClick()
        visible("Outline")
        rule.onNodeWithText("Outline").performClick()
        visible("Beginning")
        rule.onNodeWithText("Beginning").performClick()
        visible("Classical Indian Philosophy")
        rule.onNodeWithText("‹ Back").performClick()
        visible("Recall")
        rule.onNodeWithText("Recall").performClick()
        click("Reveal definition")
        click("Review at the end")
        visible("Reveal definition")
    }

    @Test fun autosaveJournal() {
        val sample = "Emulator entry " + System.nanoTime()
        start()
        rule.onNode(hasText("Journal") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).performClick()
        click("New entry")
        visible("Your thoughts")
        rule.onAllNodes(hasSetTextAction())[1].performTextInput(sample)
        click("Done")
        visible(sample)
        click(sample)
        click("Move to trash")
        rule.onNodeWithText("Confirm").performClick()
        visible("Trash")
        click("Trash")
        visible(sample)
    }
}
