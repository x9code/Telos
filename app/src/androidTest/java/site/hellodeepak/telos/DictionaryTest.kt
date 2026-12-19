package site.hellodeepak.telos

import android.content.Context
import android.content.Intent
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test

class DictionaryTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun selectedWordShowsItsMeaningWithoutGrammarLabels() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, DictionaryActivity::class.java)
            .setAction(Intent.ACTION_PROCESS_TEXT)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_PROCESS_TEXT, "“Habit,”")
        ActivityScenario.launch<DictionaryActivity>(intent).use {
            val definition = "an established custom"
            rule.waitUntil(15000) { rule.onAllNodesWithText(definition).fetchSemanticsNodes().isNotEmpty() }
            rule.onNodeWithText("habit").assertIsDisplayed()
            rule.onNodeWithText(definition).assertIsDisplayed()
            rule.onNodeWithText("Other meanings").assertExists()
            rule.onNodeWithText("noun").assertDoesNotExist()
            rule.onNodeWithText("verb").assertDoesNotExist()
        }
    }
}
