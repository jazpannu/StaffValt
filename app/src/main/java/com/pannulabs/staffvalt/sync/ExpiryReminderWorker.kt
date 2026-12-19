package com.pannulabs.staffvalt.sync

import android.Manifest
import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.pannulabs.staffvalt.MainActivity
import com.pannulabs.staffvalt.R
import com.pannulabs.staffvalt.container
import com.pannulabs.staffvalt.data.model.ExpiryRules
import java.util.concurrent.TimeUnit

/**
 * Checks once a day for documents about to expire and posts a reminder 60, 30 and 7 days before,
 * and on the day itself. Each reminder is posted once per document. Notifications show only the
 * document's title, never its number.
 */
class ExpiryReminderWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = (applicationContext as Application).container
        container.ready.await()
        val prefs = applicationContext.getSharedPreferences("staffvalt_reminders", Context.MODE_PRIVATE)
        if (!canNotify(applicationContext)) return Result.success()
        ensureChannel(applicationContext)

        for (doc in container.repository.documentsWithExpiry()) {
            val threshold = ExpiryRules.dueThreshold(doc.expiryDate) ?: continue
            val key = "doc_${doc.id}_${doc.expiryDate}_$threshold"
            if (prefs.getBoolean(key, false)) continue
            val days = ExpiryRules.daysUntil(doc.expiryDate) ?: continue
            val text = when (days) {
                0L -> "Expires today"
                1L -> "Expires tomorrow"
                else -> "Expires in $days days, on ${doc.expiryDate}"
            }
            post(applicationContext, doc.id.toInt(), doc.title, text)
            prefs.edit().putBoolean(key, true).apply()
        }
        return Result.success()
    }

    private fun post(context: Context, id: Int, title: String, text: String) {
        val open = PendingIntent.getActivity(
            context, id,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val public = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("A document is expiring soon")
            .build()
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(text)
            .setContentIntent(open)
            .setAutoCancel(true)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setPublicVersion(public)
            .build()
        try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_BASE + id, notification)
        } catch (e: SecurityException) {
            // Permission was withdrawn between the check and the post.
        }
    }

    companion object {
        private const val CHANNEL_ID = "expiry_reminders"
        private const val NOTIFICATION_BASE = 10_000
        private const val WORK_NAME = "expiry_reminders"

        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<ExpiryReminderWorker>(1, TimeUnit.DAYS).build()
            WorkManager.getInstance(context)
                .enqueueUniquePeriodicWork(WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request)
        }

        fun canNotify(context: Context): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val channel = NotificationChannel(CHANNEL_ID, "Expiry reminders", NotificationManager.IMPORTANCE_DEFAULT)
                channel.description = "Reminders before a document expires"
                context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
            }
        }
    }
}
