package site.hellodeepak.telos

import android.content.Context
import android.widget.FrameLayout
import android.widget.TextView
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

    @Test fun widgetVariantsMatchToday() = runBlocking {
        val repo = ctx.repo
        val thought = repo.daily()
        val styles = listOf(Style(), Style(theme = "Charcoal", font = "Italic"), Style(theme = "Transparent", opacity = 40))
        for (s in styles) {
            val tile = repo.tile(s)
            assertEquals(thought.id, tile.target)
            for ((w, h) in listOf(130 to 130, 280 to 62, 280 to 130, 310 to 300)) {
                val view = ctx.render(-1, s, tile, "Ivory", w, h, "Source", thought.id).apply(ctx, FrameLayout(ctx))
                val text = view.findViewById<TextView>(R.id.quote)
                assertEquals(thought.text, text.text.toString())
                assertTrue(text.maxLines > 0)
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
        rule.onAllNodesWithText(label).onFirst().performScrollTo().performClick()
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
        click("Preview sizes & themes")
        click("Compact")
        click("Sage")
        click("‹  Back")
        visible("Preview sizes & themes")
        click("‹  Back")
        visible("Appearance")
    }

    @Test fun preferenceSpacingAndTabs() {
        start()
        rule.onNodeWithContentDescription("Settings").performClick()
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
        rule.onNodeWithText("Library").performClick()
        visible("Search saved items")
        rule.onNodeWithText("Today").performClick()
        visible("Interests")
    }

    @Test fun openBookFromLearn() {
        start()
        rule.onNodeWithText("Learn").performClick()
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
        rule.onNodeWithText("Explore").performClick()
        visible("Search Telos")
        rule.onNode(hasSetTextAction()).performTextInput("hume")
        click("David Hume")
        click("Will the bus come tomorrow?")
        visible("Reading preferences")
        if (rule.onAllNodesWithText("Next passage →").fetchSemanticsNodes().isEmpty()) click("Previous passage") else click("Next passage →")
        rule.onNodeWithText("Learn").performClick()
        visible("Continue reading")
    }

    @Test fun studyOutlineAndRecall() {
        start()
        rule.onNodeWithText("Learn").performClick()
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
        rule.onNodeWithText("Journal").performClick()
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
