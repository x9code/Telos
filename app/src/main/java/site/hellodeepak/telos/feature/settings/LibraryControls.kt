// UI dimensions, motion and color tokens are expressed directly at their call sites.
@file:Suppress("InvalidPackageDeclaration", "WildcardImport", "FunctionNaming", "MagicNumber")

package site.hellodeepak.telos

import android.content.Intent
import android.net.Uri
import android.text.format.Formatter
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class DiskUsage(
    val downloaded: Set<Int>,
    val books: Long,
    val prints: Long,
    val incomplete: Long,
    val journal: Long,
    val external: Boolean
)

private fun Repository.prints() = File(context.cacheDir, "prints").listFiles().orEmpty().filter {
    it.extension == "png"
}
private fun Catalogue.incomplete() = folders.flatMap { it.listFiles().orEmpty().toList() }
    .filter {
        it.extension == "part" && it.lastModified() < System.currentTimeMillis() - java.time.Duration.ofHours(1)
            .toMillis()
    }

private fun Repository.usage() = DiskUsage(
    catalogue.available(),
    catalogue.folders.sumOf { dir -> dir.listFiles().orEmpty().filter { it.extension == "txt" }.sumOf(File::length) },
    prints().sumOf(File::length),
    catalogue.incomplete().sumOf(File::length),
    context.getDatabasePath("telos.db").length(),
    catalogue.external != null
)

@Composable internal fun StorageControls(s: State, vm: Session, go: (String) -> Unit) {
    val ctx = LocalContext.current
    var version by remember { mutableIntStateOf(0) }
    val usage by produceState<DiskUsage?>(null, version) { value = withContext(Dispatchers.IO) { vm.repo.usage() } }
    usage?.let { disk ->
        fun size(value: Long) = Formatter.formatShortFileSize(ctx, value)
        Meta("Downloaded books · " + size(disk.books))
        Meta("Local database · " + size(disk.journal))
        Meta("Share images · " + size(disk.prints))
        Meta("Incomplete book files · " + size(disk.incomplete))
        if (disk.external) {
            SwitchRow(
                "Use external app storage for new downloads",
                s.has("externalBooks")
            ) { vm.toggle("externalBooks") }
        }
        Meta("Existing books stay in place. App storage is removed on uninstall.")
        ResetButton("Clear temporary files", "Remove cached share images?") {
            vm.runOp {
                prints().forEach { it.delete() }
                withContext(Dispatchers.Main) { version++ }
            }
        }
        ResetButton(
            "Clear book cache",
            "Remove interrupted downloads older than one hour? Finished books and progress stay intact."
        ) {
            vm.runOp {
                catalogue.incomplete().forEach { it.delete() }
                withContext(Dispatchers.Main) { version++ }
            }
        }
        Item("Offline books", "${disk.downloaded.size} downloaded · Browse bundled and downloaded editions") {
            go("OfflineBooks")
        }
        Item("Saved books") { go("SavedBooks") }
        Item("Bookmarks & highlights") { go("Library") }
        Item("Reading history") { go("prefs-privacy") }
        WithCatalogue { _, all ->
            all.filter { it.id in disk.downloaded }.forEach { e ->
                Item(e.title, "Open or remove download") { go("edition:" + e.id) }
            }
        }
    }
}

@Composable internal fun AboutTelos(go: (String) -> Unit) {
    val ctx = LocalContext.current
    val version by produceState("") {
        value = withContext(Dispatchers.IO) {
            @Suppress("DEPRECATION")
            val info = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
            @Suppress("DEPRECATION")
            "Version " + info.versionName + " · Build " + info.versionCode
        }
    }
    val repo = "https://github.com/x9code/Telos"
    val site = "https://x9code.github.io/Telos/"
    var error by remember { mutableStateOf(false) }
    fun open(url: String) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }.onFailure { error = true }
    }
    Column(
        Modifier.fillMaxWidth().background(
            MaterialTheme.colorScheme.surfaceContainer,
            appShape()
        ).padding(22.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(painterResource(R.drawable.sun), null, Modifier.size(72.dp), tint = accent)
        Title("Telos", 34)
        Prose("The Art of Living Deliberately", 18)
        Meta(version)
    }
    Gap()
    Prose(
        "Telos brings philosophy into everyday decisions through short readings, practical exercises and a " +
            "private place to reflect.",
        18
    )
    Item("What’s new", "Personal settings, floating navigation and reading controls") { open("$repo/releases") }
    Item("App updates", "Check for updates and manage automatic downloads") { go("prefs-updates") }
    Item("Official website") { open(site) }
    Item("GitHub repository") { open(repo) }
    Item("Report an issue") { open("$repo/issues/new?title=Bug%3A%20") }
    Item("Suggest a feature") { open("$repo/issues/new?title=Feature%3A%20") }
    Item("Share Telos") { ctx.share("Telos · The Art of Living Deliberately\n$site") }
    if (error) Meta("No browser available.")
    Item("Privacy policy", "Local storage and network access") { go("prefs-privacy") }
    Item("Content sources & credits") { go("study:credits") }
    Section("Open-source licenses")
    Meta("Source Serif 4 by Adobe and Inter by Rasmus Andersson · SIL Open Font License 1.1")
    Link("Font license") { open("https://openfontlicense.org/open-font-license-official-text/") }
    Meta("AndroidX, Jetpack Compose, Kotlin and Dagger · Apache License 2.0")
    Link("Apache License") { open("https://www.apache.org/licenses/LICENSE-2.0") }
    Meta(
        "Books from Project Gutenberg include individual notices. Telos paraphrases are original " +
            "interpretations pending independent editorial review."
    )
}
