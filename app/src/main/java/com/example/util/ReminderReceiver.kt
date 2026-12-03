package com.example.util

import android.Manifest
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.local.EcutDatabase
import com.example.data.local.EcutRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }

        NotificationScheduler.ensureChannels(context)
        val notifId = intent.getIntExtra(NotificationScheduler.EXTRA_NOTIF_ID, (System.currentTimeMillis() % Int.MAX_VALUE).toInt())
        val channelId = intent.getStringExtra(NotificationScheduler.EXTRA_CHANNEL_ID)
            ?: NotificationScheduler.CHANNEL_PRE_CLASS
        val title = intent.getStringExtra(NotificationScheduler.EXTRA_TITLE) ?: "教务课表提醒"
        val body = intent.getStringExtra(NotificationScheduler.EXTRA_BODY) ?: "请查看课程与任务安排"

        val launchIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPi = PendingIntent.getActivity(
            context,
            notifId,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        nm?.notify(notifId, notification)
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val db = EcutDatabase.getInstance(context)
                val repo = EcutRepository(db.ecutDao(), context)
                val (year, term) = ScheduleAndExportUtils.getCurrentAcademicSemester()
                val courses = repo.getCoursesForSemester(year, term).first()
                val cfg = repo.getSemesterConfig(year, term)
                NotificationScheduler.reschedulePreClassReminders(
                    context = context,
                    courses = courses,
                    config = cfg,
                    enabled = repo.isPreClassNotifyEnabled(),
                    leadMinutes = repo.getPreClassLeadMinutes()
                )
                val reminders = repo.allReminders.first()
                NotificationScheduler.rescheduleCustomReminders(context, reminders)
            } catch (_: Exception) {
            } finally {
                pendingResult.finish()
            }
        }
    }
}
