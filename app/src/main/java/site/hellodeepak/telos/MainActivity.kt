package site.hellodeepak.telos

import android.content.Intent
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt.AuthenticationResult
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.nestedscroll.nestedScroll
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

private const val LIGHT_SURFACE = .4f

@AndroidEntryPoint class MainActivity : ComponentActivity() {
    private val vm: Session by viewModels()
    private var unlocked by mutableStateOf(false)
    internal var pageTurn: ((Int) -> Unit)? = null
    private var protectedCount by mutableIntStateOf(0)
    private var leftAt = 0L
    internal fun protect(enable: Boolean) {
        if (enable) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        protectedCount += if (enable) 1 else -1
    }
    private fun direction(keyCode: Int) = when (keyCode) {
        android.view.KeyEvent.KEYCODE_VOLUME_DOWN -> 1
        android.view.KeyEvent.KEYCODE_VOLUME_UP -> -1
        else -> 0
    }
    override fun onKeyDown(keyCode: Int, event: android.view.KeyEvent): Boolean {
        val delta = direction(keyCode)
        val turn = pageTurn
        if (delta == 0 || turn == null) return super.onKeyDown(keyCode, event)
        turn(delta)
        return true
    }
    override fun onKeyUp(keyCode: Int, event: android.view.KeyEvent): Boolean {
        val reading = pageTurn != null && direction(keyCode) != 0
        return reading || super.onKeyUp(keyCode, event)
    }
    override fun onStart() {
        super.onStart()
        if (leftAt > 0L) {
            val minutes = vm.state.value?.pref("lockDelay")?.substringBefore(" ")?.toLongOrNull() ?: 0L
            val away = android.os.SystemClock.elapsedRealtime() - leftAt
            if (away >= Duration.ofMinutes(minutes).toMillis()) unlocked = false
            leftAt = 0L
        }
    }
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
            leftAt = android.os.SystemClock.elapsedRealtime()
            if (vm.state.value?.pref("lockDelay") == "Immediately") unlocked = false
        }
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
            AppPaper(s) {
                val light = MaterialTheme.colorScheme.surface.luminance() > LIGHT_SURFACE
                val separateRecents = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU
                val allowScreenshots = s?.has("screenshots") == true && !s.has("lock") &&
                    protectedCount == 0 && (separateRecents || !s.has("hideRecents"))
                SideEffect {
                    runOnUiThread {
                        WindowCompat.getInsetsController(window, window.decorView).apply {
                            if (isAppearanceLightStatusBars != light) isAppearanceLightStatusBars = light
                            if (isAppearanceLightNavigationBars != light) isAppearanceLightNavigationBars = light
                        }
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                            setRecentsScreenshotEnabled(allowScreenshots && s?.has("hideRecents") != true)
                        }
                        val flag = WindowManager.LayoutParams.FLAG_SECURE
                        val secure = window.attributes.flags and flag != 0
                        if (secure == allowScreenshots) window.setFlags(if (allowScreenshots) 0 else flag, flag)
                    }
                }
                LifecycleResumeEffect(Unit) {
                    vm.clock.value = ZonedDateTime.now()
                    vm.runOp {
                        context.updateWidgets()
                        reminders(context)
                        pruneTrash()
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
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
                                Primary("Unlock Telos") {
                                    val prompt = android.hardware.biometrics.BiometricPrompt.Builder(this@MainActivity)
                                        .setTitle("Unlock Telos")
                                        .setAllowedAuthenticators(
                                            Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL
                                        )
                                        .build()
                                    prompt.authenticate(
                                        android.os.CancellationSignal(),
                                        mainExecutor,
                                        object : android.hardware.biometrics.BiometricPrompt.AuthenticationCallback() {
                                            override fun onAuthenticationSucceeded(result: AuthenticationResult) {
                                                unlocked = true
                                            }
                                        }
                                    )
                                }
                            }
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
    var tab by rememberSaveable {
        mutableStateOf(
            if (target == null) {
                s.pref("startup").takeIf {
                    it in tabs
                } ?: "Today"
            } else {
                "Today"
            }
        )
    }
    val holder = rememberSaveableStateHolder()
    var focus by rememberSaveable { mutableStateOf(false) }
    val visibility = rememberBarVisibility(s.has("autoHide"), tab)
    val bottom: @Composable () -> Unit = {
        if (!focus) {
            Box(Modifier.graphicsLayer { translationY = size.height * visibility.offset.value }) {
                Island(tab, s.motionOff()) { tab = it }
            }
        }
    }
    BackHandler(tab != "Today") { tab = "Today" }
    FloatingTabLayout(bottom) {
        Arrival(tab, s.motionOff()) {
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
                val still = s.motionOff()
                NavHost(nav, startDestination = start, modifier = Modifier.fillMaxSize().nestedScroll(visibility.scroll), enterTransition = { if (still) EnterTransition.None else fadeIn(androidx.compose.animation.core.tween(250)) + slideInHorizontally(androidx.compose.animation.core.tween(290)) { it / 10 } }, exitTransition = { if (still) ExitTransition.None else fadeOut(androidx.compose.animation.core.tween(150)) }, popEnterTransition = { if (still) EnterTransition.None else fadeIn() + slideInHorizontally { -it / 14 } }, popExitTransition = { if (still) ExitTransition.None else fadeOut() + slideOutHorizontally { it / 10 } }) {
                    composable<Page> { entry ->
                        val page = entry.toRoute<Page>().key
                        LaunchedEffect(page) {
                            visibility.show()
                            focus = when {
                                page.startsWith("edit:") -> s.has("writeFocus")
                                page.readingRoute() -> s.has("readerFocus")
                                page.startsWith("widget:") -> true
                                else -> false
                            }
                        }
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
                        PageEnvironment(page, s, vm) {
                            if (page.startsWith("widget:")) {
                                Box(Modifier.fillMaxSize().navigationBarsPadding()) {
                                    WidgetEditor(page.substringAfter(":").toIntOrNull() ?: 0) { go("back") }
                                }
                                return@PageEnvironment
                            }
                            if (page.startsWith("study:")) {
                                StudyPage(page, s, vm, go)
                                return@PageEnvironment
                            }
                            if (page in listOf("Books", "SavedBooks", "OfflineBooks")) {
                                Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Column(Modifier.widthIn(max = 690.dp).fillMaxSize().padding(horizontal = 22.dp)) {
                                        Link("‹  Back") { go("back") }
                                        Books(s, go, page == "SavedBooks", page == "OfflineBooks")
                                    }
                                }
                                return@PageEnvironment
                            }
                            if (page.startsWith("volume:")) {
                                BookReader(page.substringAfter(":").toIntOrNull() ?: 0, s, vm, go, focus) { focus = it }
                                return@PageEnvironment
                            }
                            Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
                                if (LocalReading.current) PageTurns(scroll) { scroll.viewportSize }
                                val margin = if (LocalReading.current) s.number("margins").dp else 22.dp
                                Column(Modifier.widthIn(max = 690.dp).fillMaxWidth().pageScroll(scroll).padding(horizontal = margin).padding(pagePadding())) {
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
                                        "Preferences" -> PreferencesFiles(s, vm)
                                        "Archive" -> Journal(s, vm, go, "Archive")
                                        "Widgets" -> Widgets(vm, go)
                                        "Backup" -> BackupScreen(s, vm)
                                        "Compare" -> Compare(s)
                                        else -> when {
                                            page.startsWith("prefs-") -> SettingsDetail(
                                                page.removePrefix("prefs-"),
                                                s,
                                                vm,
                                                go
                                            )
                                            page.startsWith("edition:") -> WithCatalogue { catalogue, all ->
                                                all.find { it.id.toString() == page.substringAfter(":") }?.let { EditionPage(it, catalogue, s, vm, go) } ?: Meta("Unavailable edition")
                                            }
                                            page.startsWith("print:") -> s.book.entry(page.drop(6))?.takeIf { it.type == "Thought" }?.let { PrintPage(it) } ?: Meta("Unavailable thought")
                                            page.startsWith("passage:") -> s.book.entry(page.split(":").getOrNull(1).orEmpty())?.let {
                                                Title(it.title)
                                                Reader(it, s, vm, go, page.substringAfterLast(":").toIntOrNull())
                                            } ?: Meta("Unavailable passage")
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
}
