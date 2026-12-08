package app.pocketactions

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import app.pocketactions.data.KFile
import app.pocketactions.data.Note
import app.pocketactions.data.Settings
import java.util.concurrent.TimeUnit

/** Prüft die Preise im Hintergrund (WorkManager) und meldet Preissenkungen. */
class PriceWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        AndroidContext.app = applicationContext
        val notes = runCatching { BackgroundCheck.run(KFile(applicationContext.filesDir.path)) }.getOrElse { return Result.retry() }
        notes.forEach { show(applicationContext, it) }
        return Result.success()
    }

    companion object {
        private const val WORK = "price-check"
        private const val CHANNEL = "price_drops"

        fun schedule(ctx: Context, s: Settings) {
            val req = PeriodicWorkRequestBuilder<PriceWorker>(s.intervalHours.toLong().coerceAtLeast(1), TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            WorkManager.getInstance(ctx).enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.UPDATE, req)
        }

        fun show(ctx: Context, note: Note) {
            if (Build.VERSION.SDK_INT >= 33 && ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
            val nm = ctx.getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(NotificationChannel(CHANNEL, "Preissenkungen", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Meldet, wenn ein Artikel im Warenkorb günstiger wird"
            })
            val intent = Intent(ctx, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                .putExtra(MainActivity.EXTRA_PRODUCT, note.productId)
            val open = PendingIntent.getActivity(ctx, note.id, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            val n = NotificationCompat.Builder(ctx, CHANNEL)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(note.title)
                .setContentText(note.text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(note.text))
                .setContentIntent(open)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(ctx).notify(note.id, n)
        }
    }
}
