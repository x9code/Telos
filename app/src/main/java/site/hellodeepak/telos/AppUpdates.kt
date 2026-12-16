package site.hellodeepak.telos

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.io.File
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private const val JOB = "telos-app-update"
private const val AUTO = "autoUpdate"
private const val READY = "preparedUpdate"
private const val OFFER = "availableUpdate"
private const val CHECKED = "updateChecked"
internal const val UPDATE_KEYS = "$AUTO $READY $OFFER $CHECKED"
private val lock = Mutex()
internal val updateActivity = MutableStateFlow("")

internal fun State.offeredUpdate(): ReleaseFile? = map[OFFER]?.let {
    Json.decodeFromString<ReleaseFile>(it).takeIf { file -> file.newerThan(BuildConfig.VERSION_NAME) }
}

internal fun State.isPrepared(file: ReleaseFile) = value(READY) == file.digest
internal val State.lastCheck get() = value(CHECKED).toLongOrNull()

internal suspend fun Repository.setAutomaticUpdates(enabled: Boolean) {
    val work = WorkManager.getInstance(context)
    if (enabled) {
        dao.put(Record(AUTO, "yes"))
        val network = Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build()
        val check = PeriodicWorkRequestBuilder<UpdateWorker>(1, TimeUnit.DAYS).setConstraints(network).build()
        work.enqueueUniquePeriodicWork(JOB, ExistingPeriodicWorkPolicy.UPDATE, check)
    } else {
        dao.remove(AUTO)
        work.cancelUniqueWork(JOB)
    }
}

private val Context.packageFile get() = File(cacheDir, "updates/Telos.apk")

// A rotated installation reports its oldest identity through the legacy signatures field.
// Compare the current APK signers on Android 9 and newer.
@Suppress("DEPRECATION")
private fun PackageInfo.currentSigners() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
    requireNotNull(requireNotNull(signingInfo).apkContentsSigners)
} else {
    requireNotNull(signatures)
}

@Suppress("DEPRECATION")
internal fun Context.verifyUpgrade(apk: File, file: ReleaseFile) {
    val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        PackageManager.GET_SIGNING_CERTIFICATES
    } else {
        PackageManager.GET_SIGNATURES
    }
    val installed = packageManager.getPackageInfo(packageName, flags)
    val next = requireNotNull(packageManager.getPackageArchiveInfo(apk.path, flags))
    val signatures = installed.currentSigners()
    require(signatures.isNotEmpty() && signatures.contentEquals(next.currentSigners()))
    require(next.packageName == packageName && next.versionCode > installed.versionCode)
    require(file.tag == "v" + next.versionName)
    val info = requireNotNull(next.applicationInfo)
    require(info.minSdkVersion <= Build.VERSION.SDK_INT && info.flags and ApplicationInfo.FLAG_DEBUGGABLE == 0)
}

private suspend fun Repository.stage(file: ReleaseFile) {
    val apk = context.packageFile
    val dir = requireNotNull(apk.parentFile)
    dir.mkdirs()
    val temporary = File(dir, "incoming.apk")
    try {
        updateActivity.value = "Downloading ${file.tag}…"
        file.download(temporary)
        updateActivity.value = "Verifying update…"
        context.verifyUpgrade(temporary, file)
        check(temporary.renameTo(apk))
        dao.put(Record(READY, file.digest))
    } finally {
        temporary.delete()
    }
}

internal suspend fun Repository.checkUpdates(automatic: Boolean, download: Boolean) = withContext(Dispatchers.IO) {
    lock.withLock {
        try {
            updateActivity.value = "Checking GitHub Releases…"
            val release = latestRelease()
            if (release.newerThan(BuildConfig.VERSION_NAME)) {
                dao.put(Record(OFFER, Json.encodeToString(release)))
                val needed = dao.read(READY) != release.digest || !context.packageFile.exists()
                val permitted = !automatic || dao.read(AUTO) != null
                if (download && needed && permitted) stage(release)
            } else {
                dao.remove(OFFER)
                dao.remove(READY)
                context.packageFile.delete()
            }
            dao.put(Record(CHECKED, System.currentTimeMillis().toString()))
        } finally {
            updateActivity.value = ""
        }
    }
}

internal suspend fun Repository.installer(file: ReleaseFile): Intent = withContext(Dispatchers.IO) {
    lock.withLock {
        val apk = context.packageFile
        var verified = false
        try {
            apk.inputStream().use { file.verify(it) }
            context.verifyUpgrade(apk, file)
            verified = true
        } finally {
            if (!verified) {
                dao.remove(READY)
                apk.delete()
            }
        }
        val uri = FileProvider.getUriForFile(context, context.packageName + ".prints", apk)
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
}

internal fun Context.allowInstaller() = Intent(
    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
    Uri.parse("package:$packageName")
)

class UpdateWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val repo = applicationContext.repo
        return try {
            if (repo.dao.read(AUTO) != null) repo.checkUpdates(automatic = true, download = true)
            Result.success()
        } catch (failure: CancellationException) {
            throw failure
        } catch (_: Exception) {
            // WorkManager will try again on the next day, without a tight retry loop.
            Result.failure()
        }
    }
}

internal suspend fun Repository.resetUpdates() {
    setAutomaticUpdates(false)
    lock.withLock {
        dao.remove(OFFER)
        dao.remove(READY)
        dao.remove(CHECKED)
        context.packageFile.delete()
    }
}
