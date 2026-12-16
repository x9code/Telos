package site.hellodeepak.telos

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import androidx.core.view.WindowCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.*
import androidx.navigation.toRoute
import dagger.hilt.android.AndroidEntryPoint
import java.time.*
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data class Page(val key: String)
val tabs = linkedMapOf("Today" to R.drawable.today, "Explore" to R.drawable.explore, "Learn" to R.drawable.learn, "Journal" to R.drawable.journal, "Library" to R.drawable.library)

@AndroidEntryPoint class MainActivity : ComponentActivity() {
    private val vm: Session by viewModels()
    private var unlocked by mutableStateOf(false)
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) unlocked = false
    }
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val target = intent.data?.takeIf { it.scheme == "telos" && it.host == "open" }?.lastPathSegment?.takeIf { it.length < 1200 && (it.startsWith("new:") || it == "Today" || it.matches(Regex("[a-zA-Z0-9 -]+"))) }
        setContent {
            val snapshot by vm.state.collectAsStateWithLifecycle()
            val error by vm.error.collectAsStateWithLifecycle()
            val s = snapshot
            Paper(s?.theme ?: "System") {
                val light = ink == Color(0xff232320)
                SideEffect {
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = light
                        isAppearanceLightNavigationBars = light
                    }
                    if (s?.has("screenshots") == true && !s.has("lock")) {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }
                LifecycleResumeEffect(Unit) {
                    vm.clock.value = ZonedDateTime.now()
                    vm.runOp {
                        context.updateWidgets()
                        reminders(context)
                    }
                    onPauseOrDispose {}
                }
                LaunchedEffect(Unit) {
                    while (true) {
                        delay(30000)
                        vm.clock.value = ZonedDateTime.now()
                    }
                }
                if (error != null) {
                    AlertDialog(onDismissRequest = {}, title = { Text("Telos") }, text = { Text(error.orEmpty()) }, confirmButton = {
                        Link(if (s == null)"Retry" else "Close") {
                            vm.error.value = null
                            if (s == null)vm.load()
                        }
                    })
                }
                val sessionHolder = rememberSaveableStateHolder()
                when {
                    s == null -> Box(contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    s.has("lock") && !unlocked -> {
                        val auth = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { unlocked = it.resultCode == RESULT_OK }
                        Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.Center) {
                            Title("Telos")
                            Primary("Unlock with device credential") {
                                @Suppress("DEPRECATION")
                                getSystemService(android.app.KeyguardManager::class.java).createConfirmDeviceCredentialIntent("Telos", "Open your private notebook")?.let(auth::launch)
                            }
                        }
                    }
                    !s.has("ready") && target == null -> Onboarding(s, vm)
                    else -> sessionHolder.SaveableStateProvider("unlocked") { Shell(s, vm, target) }
                }
            }
        }
    }
}

@Composable fun Shell(s: State, vm: Session, target: String?) {
    var tab by rememberSaveable { mutableStateOf("Today") }
    val holder = rememberSaveableStateHolder()
    var focus by rememberSaveable { mutableStateOf(false) }
    val bottom: @Composable () -> Unit = {
        if (!focus) Island(tab, s.has("still")) { tab = it }
    }
    BackHandler(tab != "Today") { tab = "Today" }
    Scaffold(bottomBar = bottom, modifier = Modifier.imePadding()) { insets ->
        Arrival(tab, s.has("still")) {
            holder.SaveableStateProvider(tab) {
                val nav = rememberNavController()
                val first = rememberSaveable {
                    if (tab == "Today" && target != null && target.startsWith("new:")) {
                        "edit:" + vm.fresh(target.drop(4))
                    } else if (tab == "Today") {
                        target ?: tab
                    } else {
                        tab
                    }
                }
                val start = remember { Page(first) }
                val still = s.has("still")
                NavHost(nav, startDestination = start, modifier = Modifier.padding(insets), enterTransition = { if (still) EnterTransition.None else fadeIn(androidx.compose.animation.core.tween(250)) + slideInHorizontally(androidx.compose.animation.core.tween(290)) { it / 10 } }, exitTransition = { if (still) ExitTransition.None else fadeOut(androidx.compose.animation.core.tween(150)) }, popEnterTransition = { if (still) EnterTransition.None else fadeIn() + slideInHorizontally { -it / 14 } }, popExitTransition = { if (still) ExitTransition.None else fadeOut() + slideOutHorizontally { it / 10 } }) {
                    composable<Page> { entry ->
                        val page = entry.toRoute<Page>().key
                        LaunchedEffect(page) { if (!page.startsWith("lesson-") && !page.startsWith("edit:") && !page.startsWith("volume:")) focus = false }
                        val go: (String) -> Unit = { key ->
                            if (key == "back") {
                                if (nav.previousBackStackEntry != null) nav.popBackStack() else nav.navigate(Page(tab)) { popUpTo(nav.graph.id) }
                            } else {
                                val route = if (key.startsWith("new:")) "edit:" + vm.fresh(key.drop(4)) else key
                                if (route != page && nav.currentBackStackEntry == entry) nav.navigate(Page(route))
                            }
                        }
                        val scroll = rememberScrollState()
                        BackHandler(focus) { focus = false }
                        if (page.startsWith("study:")) {
                            StudyPage(page, s, vm, go)
                            return@composable
                        }
                        if (page == "Books" || page == "SavedBooks") {
                            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                                Column(Modifier.widthIn(max = 690.dp).fillMaxSize().padding(horizontal = 22.dp)) {
                                    Link("‹  Back") { go("back") }
                                    Books(s, go, page == "SavedBooks")
                                }
                            }
                            return@composable
                        }
                        if (page.startsWith("volume:")) {
                            BookReader(page.substringAfter(":").toIntOrNull() ?: 0, s, vm, go, focus) { focus = it }
                            return@composable
                        }
                        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                            Column(Modifier.widthIn(max = 690.dp).fillMaxWidth().verticalScroll(scroll).padding(horizontal = 22.dp)) {
                                Gap(12)
                                if (page !in tabs && !focus) {
                                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                        Link("‹  Back") { go("back") }
                                        Spacer(Modifier.weight(1f))
                                        if (page.startsWith("lesson-") || page.startsWith("edit:")) Link("Focus") { focus = true }
                                    }
                                }
                                if (focus) Link("Show controls") { focus = false }
                                when (page) {
                                    "Today" -> Today(s, vm, go)
                                    "Explore", "Library" -> Discover(page, s, vm, go)
                                    "Learn" -> Learn(s, go)

                                    "Journal" -> Journal(s, vm, go)
                                    "Settings" -> Settings(s, vm, go)
                                    "Widgets" -> Widgets(go)
                                    "Backup" -> BackupScreen(s, vm)
                                    "Compare" -> Compare(s)
                                    else -> when {
                                        page.startsWith("edition:") -> WithCatalogue { catalogue, all ->
                                            all.find { it.id.toString() == page.substringAfter(":") }?.let { EditionPage(it, catalogue, s, vm, go) } ?: Meta("Unavailable edition")
                                        }
                                        page.startsWith("print:") -> s.book.entry(page.drop(6))?.takeIf { it.type == "Thought" }?.let { PrintPage(it) } ?: Meta("Unavailable thought")
                                        page.startsWith("passage:") -> s.book.entry(page.split(":").getOrNull(1).orEmpty())?.let {
                                            Title(it.title)
                                            Reader(it, s, vm, go, page.substringAfterLast(":").toIntOrNull())
                                        } ?: Meta("Unavailable passage")
                                        page.startsWith("widget:") -> WidgetEditor(page.substringAfter(":").toIntOrNull() ?: 0, s.book, s.theme) { go("back") }
                                        page.startsWith("edit:") -> Editor(page.drop(5), s, vm, go)
                                        else -> s.book.entry(page)?.let { Detail(it, s, vm, go) } ?: Meta("This reading is unavailable in this edition.")
                                    }
                                }
                                Gap(32)
                            }
                        }
                    }
                }
            }
        }
    }
}
