package site.hellodeepak.telos

import android.Manifest
import android.app.*
import android.content.*
import android.content.pm.PackageManager
import androidx.work.*
import java.time.*
import java.util.concurrent.TimeUnit

internal fun Map<String, String>.alertsOn() = "muteAlerts" !in this && (
    "alertsEnabled" in this ||
        alertTypes.keys.any { it in this }
    )

private fun Map<String, String>.quietAt(t: LocalTime) = "quietHours" in this &&
    inWindow(t, LocalTime.parse(get("quietFrom") ?: "22:00"), LocalTime.parse(get("quietTo") ?: "07:00"))

internal fun Map<String, String>.nextReminder(key: String, now: ZonedDateTime): ZonedDateTime? {
    val time = get(key)?.let(LocalTime::parse) ?: return null
    val days = get("weekdays")?.split("|") ?: weekdays
    return if (!alertsOn() || quietAt(time)) {
        null
    } else {
        (0L..weekdays.size.toLong()).map { now.toLocalDate().plusDays(it).atTime(time).atZone(now.zone) }
            .firstOrNull { it > now && weekdays[it.dayOfWeek.value - 1] in days }
    }
}

suspend fun reminders(ctx: Context) {
    val wm = WorkManager.getInstance(ctx)
    wm.cancelUniqueWork("remind")
    val settings = ctx.repo.dao.all().associate { it.id to it.value }
    alertTypes.keys.forEach { schedule(ctx, settings, it) }
}

private fun schedule(ctx: Context, settings: Map<String, String>, key: String) {
    val wm = WorkManager.getInstance(ctx)
    val now = ZonedDateTime.now()
    val next = settings.nextReminder(key, now)
    if (next == null) {
        wm.cancelUniqueWork("alert-$key")
        return
    }
    val job = OneTimeWorkRequestBuilder<Reminder>()
        .setInputData(workDataOf("key" to key))
        .setInitialDelay(
            Duration.between(now, next).toMillis().coerceAtLeast(TimeUnit.SECONDS.toMillis(1)),
            TimeUnit.MILLISECONDS
        )
        .build()
    wm.enqueueUniqueWork("alert-$key", ExistingWorkPolicy.REPLACE, job)
}

internal fun Context.alertPermission() = (
    android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.TIRAMISU ||
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    ) &&
    getSystemService(NotificationManager::class.java).areNotificationsEnabled()

internal suspend fun Context.notifyReminder(key: String, settings: Map<String, String>) {
    if (!alertPermission()) return
    val nm = getSystemService(NotificationManager::class.java)
    val sound = "silent" !in settings
    val buzz = "vibrate" in settings
    val channel = NotificationChannel("telos-$sound-$buzz", "Telos reminders", NotificationManager.IMPORTANCE_DEFAULT)
    if (!sound) channel.setSound(null, null)
    channel.enableVibration(buzz)
    nm.createNotificationChannel(channel)
    val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
    val hidden = "privateAlert" in settings || "lock" in settings
    val title = if (hidden) "Telos" else alertTypes[key] ?: "Test reminder"
    val text = reminderText(key, hidden)
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU &&
        checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    ) {
        return
    }
    nm.notify(
        key.hashCode(),
        Notification.Builder(this, channel.id).setSmallIcon(R.drawable.sun)
            .setContentTitle(title).setContentText(text).setAutoCancel(true).setContentIntent(open)
            .setVisibility(if (hidden) Notification.VISIBILITY_SECRET else Notification.VISIBILITY_PRIVATE).build()
    )
}

class Reminder(val ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val key = inputData.getString("key") ?: "reminder"
        val prefs = ctx.repo.dao.all().associate { it.id to it.value }
        val now = ZonedDateTime.now()
        val enabled = prefs["weekdays"]?.split("|") ?: weekdays
        val activeToday = weekdays[now.dayOfWeek.value - 1] in enabled && !prefs.quietAt(now.toLocalTime())
        if (prefs.alertsOn() && key in prefs && activeToday) {
            ctx.notifyReminder(key, prefs)
        }
        schedule(ctx, prefs, key)
        return Result.success()
    }
}

private suspend fun Context.reminderText(key: String, hidden: Boolean): String = when {
    hidden -> "A moment for Telos"
    key == "reminder" -> repo.daily().question
    key == "practiceAlert" -> repo.book.await().chapter(repo.daily()).practice
    key == "readingAlert" -> "Return to a page you saved."
    key == "learnAlert" -> "Make time for a short lesson."
    key == "writingAlert" -> "Make a little space to write."
    else -> "Take a moment to reflect."
}
