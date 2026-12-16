package site.hellodeepak.telos

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Suppress("FunctionNaming")
@Composable
internal fun UpdateNotice(s: State, go: (String) -> Unit) {
    val next = s.offeredUpdate() ?: return
    val label = if (s.isPrepared(next)) "Ready to install" else "Update available"
    Item("$label · Telos ${next.tag}", "Review in Settings") { go("prefs-updates") }
}

@Suppress("FunctionNaming")
@Composable
internal fun AppUpdateControls(s: State, vm: Session, go: (String) -> Unit) {
    val next = s.offeredUpdate()
    val busy by updateActivity.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf("") }
    fun check(download: Boolean) {
        error = ""
        scope.launch {
            try {
                vm.repo.checkUpdates(automatic = false, download = download)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                error = if (download) {
                    "Could not download or verify this update. Check your connection and free space, then try again."
                } else {
                    "Could not reach a verified release. Check your connection and try again."
                }
            }
        }
    }
    Column(
        Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, appShape()).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Meta("Installed · Telos " + BuildConfig.VERSION_NAME)
        UpdateStatus(next, s)
        if (busy.isNotEmpty()) {
            Meta(busy, accent)
        } else {
            if (next != null && !BuildConfig.DEBUG) {
                if (s.isPrepared(next)) InstallAction(next, vm) else Primary("Download update") { check(true) }
            }
            Link("Check for updates") { check(false) }
        }
        if (error.isNotEmpty()) Meta(error)
    }
    Gap()
    if (BuildConfig.DEBUG) {
        Meta("This debug build has a different signing key. Back up your journal before switching to public releases.")
        Link("Encrypted backup") { go("Backup") }
    } else {
        SwitchRow("Automatic updates", s.has("autoUpdate")) { enabled ->
            vm.runOp { setAutomaticUpdates(enabled) }
        }
        Meta(
            "Check GitHub daily on unmetered networks and download verified updates. " +
                "When one is ready, tap the notice on Today and confirm in Android. Your data stays in place."
        )
    }
    Gap()
    Meta("Checks contact GitHub. Your journal and reading history stay on this device.")
}

@Suppress("FunctionNaming")
@Composable
private fun UpdateStatus(next: ReleaseFile?, s: State) {
    val checked = s.lastCheck
    when {
        next != null -> {
            Title("Telos " + next.tag.removePrefix("v"))
            Meta(if (s.isPrepared(next)) "Verified · Ready to install" else "New version available", accent)
        }
        checked != null -> Meta("Up to date at last check", accent)
        else -> Meta("Check for a newer version of Telos.")
    }
    if (checked != null) Meta("Last checked · " + DateFormat.getDateTimeInstance().format(Date(checked)))
}

@Suppress("FunctionNaming")
@Composable
private fun InstallAction(next: ReleaseFile, vm: Session) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var error by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    fun install() {
        checking = true
        scope.launch {
            try {
                context.startActivity(vm.repo.installer(next))
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                vm.error.value = "The update could not be opened. Check for updates and try again."
            } finally {
                checking = false
            }
        }
    }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        if (context.packageManager.canRequestPackageInstalls()) install() else error = "Installation was not allowed."
    }
    if (checking) {
        Meta("Verifying package…")
    } else {
        Primary("Install update") {
            error = ""
            if (context.packageManager.canRequestPackageInstalls()) {
                install()
            } else {
                runCatching { permission.launch(context.allowInstaller()) }
                    .onFailure { error = "Allow installs from Telos in Android Settings, then try again." }
            }
        }
    }
    Meta("Android may ask you to allow installs from Telos. You can revoke this after updating.")
    if (error.isNotEmpty()) Meta(error)
}
