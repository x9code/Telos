package site.hellodeepak.telos

import android.app.*
import android.content.*
import android.content.pm.PackageManager
import androidx.work.*
import java.time.*
import java.util.concurrent.TimeUnit

suspend fun reminders(ctx: Context) {
    val wm = WorkManager.getInstance(ctx)
    val time = ctx.repo.dao.read("reminder") ?: return wm.cancelUniqueWork("remind").let {}
    val delay = DailyQuotationProvider.delay(ZonedDateTime.now(), LocalTime.parse(time))
    wm.enqueueUniqueWork("remind", ExistingWorkPolicy.REPLACE, OneTimeWorkRequestBuilder<Reminder>().setInitialDelay(delay, TimeUnit.MILLISECONDS).build())
}
class Reminder(val ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (ctx.repo.dao.read("reminder") != null && nm.areNotificationsEnabled() &&
            (android.os.Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == PackageManager.PERMISSION_GRANTED)
        ) {
            nm.createNotificationChannel(NotificationChannel("thought", "Daily reflection", NotificationManager.IMPORTANCE_DEFAULT))
            val open = PendingIntent.getActivity(ctx, 0, Intent(ctx, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
            nm.notify(
                1,
                Notification.Builder(ctx, "thought").setSmallIcon(R.drawable.sun).setContentTitle("A moment to reflect")
                    .setContentText(ctx.repo.daily().question).setAutoCancel(true).setContentIntent(open).build()
            )
        }
        reminders(ctx)
        return Result.success()
    }
}
