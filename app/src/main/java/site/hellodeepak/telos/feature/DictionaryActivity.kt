@file:Suppress("InvalidPackageDeclaration", "FunctionNaming", "MagicNumber")

package site.hellodeepak.telos

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.IOException
import java.time.LocalTime
import kotlinx.coroutines.flow.first

// Android supplies the selected range directly. Never copy it to the clipboard or a saved route.
class DictionaryActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val selection = intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString().orEmpty()
        setContent {
            val theme by produceState("System") {
                value = repo.dao.all().associate { it.id to it.value }.displayTheme(repo.theme.first(), LocalTime.now())
            }
            Paper(theme, Modifier.widthIn(max = 480.dp).clip(RoundedCornerShape(24.dp))) {
                DefinitionCard(selection, repo) { finish() }
            }
        }
    }
}

@Composable private fun DefinitionCard(selection: String, repo: Repository, close: () -> Unit) {
    var showLicense by remember { mutableStateOf(false) }
    val result by produceState<Lookup?>(null, selection) {
        value = try {
            repo.dictionary.lookup(selection, repo)
        } catch (_: IOException) {
            Lookup("", listOf("Could not load the offline dictionary."))
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(24.dp)) {
        Text("Dictionary", fontFamily = sans, color = accent, fontSize = 14.sp)
        Gap(8)
        val entry = result
        if (entry == null) {
            Text("Looking up…")
        } else {
            Text(entry.word, color = ink, fontFamily = serif, fontSize = 29.sp, lineHeight = 36.sp)
            Gap(12)
            val meaning = entry.meanings.firstOrNull()
            if (meaning == null) {
                Text("No offline definition found. Try a single word or its base form.", color = quiet)
            } else {
                Text(meaning, color = ink, fontFamily = serif, fontSize = 20.sp, lineHeight = 29.sp)
                if (entry.meanings.size > 1) {
                    Gap(20)
                    Text("Other meanings", color = accent, fontFamily = sans, fontSize = 14.sp)
                    entry.meanings.drop(1).forEach { alternative ->
                        Gap(10)
                        Text(alternative, color = ink, fontFamily = serif, fontSize = 17.sp, lineHeight = 25.sp)
                    }
                }
            }
            Gap()
            Link("WordNet 3.0 · Licence") { showLicense = !showLicense }
            if (showLicense) {
                val license by produceState("") { value = repo.dictionary.license() }
                Text(license, fontSize = 14.sp, lineHeight = 21.sp)
            }
        }
        Link("Close", close)
    }
}
