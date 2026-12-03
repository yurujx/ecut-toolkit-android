package com.example.util

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.example.data.local.CourseEntity
import com.example.data.local.CourseReminderEntity
import com.example.data.local.SemesterConfig
import java.util.Calendar
import kotlin.math.abs

/**
 * Manages Android notification channels and AlarmManager schedules for:
 * 1) Pre-class reminders (next 7 days of scheduled courses).
 * 2) Custom user reminders (homework deadlines, teacher tasks, exams).
 */
object NotificationScheduler {

    const val CHANNEL_PRE_CLASS = "ecut_pre_class"
    const val CHANNEL_CUSTOM_TASK = "ecut_custom_task"

    const val EXTRA_NOTIF_ID = "notif_id"
    const val EXTRA_CHANNEL_ID = "channel_id"
    const val EXTRA_TITLE = "title"
    const val EXTRA_BODY = "body"

    private const val PREF_SCHEDULED_IDS = "ecut_alarm_ids_pref"
    private const val KEY_CLASS_ALARM_IDS = "class_alarm_ids"
    private const val KEY_TASK_ALARM_IDS = "task_alarm_ids"

    fun ensureChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return

        val classChannel = NotificationChannel(
            CHANNEL_PRE_CLASS,
            "课前上课提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "在上课前按设定时间发送课程地点与节次提醒"
            enableVibration(true)
        }

        val taskChannel = NotificationChannel(
            CHANNEL_CUSTOM_TASK,
            "课程作业与任务提醒",
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "自定义的课程作业提交、教师任务安排与截止提醒"
            enableVibration(true)
        }

        nm.createNotificationChannel(classChannel)
        nm.createNotificationChannel(taskChannel)
    }

    fun reschedulePreClassReminders(
        context: Context,
        courses: List<CourseEntity>,
        config: SemesterConfig,
        enabled: Boolean,
        leadMinutes: Int
    ): Int {
        ensureChannels(context)
        val appCtx = context.applicationContext
        val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return 0

        cancelTrackedAlarms(appCtx, am, KEY_CLASS_ALARM_IDS)
        if (!enabled || courses.isEmpty()) return 0

        val nowMs = System.currentTimeMillis()
        val newIds = mutableSetOf<String>()
        var scheduledCount = 0

        val baseToday = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }

        // Schedule upcoming 7 days of classes
        for (dayOffset in 0..6) {
            val targetDay = (baseToday.clone() as Calendar).apply {
                add(Calendar.DAY_OF_MONTH, dayOffset)
            }
            val weekStatus = ScheduleAndExportUtils.getWeekStatus(config.firstMonday, config.totalWeeks, targetDay)
            if (!weekStatus.inRange) continue

            // Calendar.DAY_OF_WEEK: Sun=1, Mon=2..Sat=7 -> Mon=1..Sun=7
            val dow = targetDay.get(Calendar.DAY_OF_WEEK)
            val monBasedDay = if (dow == Calendar.SUNDAY) 7 else dow - 1

            val dayCourses = courses.filter {
                it.deletedAtMillis == null && !it.isPracticeCourse && it.day == monBasedDay && it.weeks.contains(weekStatus.week)
            }

            for (course in dayCourses) {
                val startSec = course.sections.firstOrNull() ?: continue
                val endSec = course.sections.lastOrNull() ?: startSec
                val secInfo = ScheduleAndExportUtils.SECTIONS.getOrNull(startSec - 1) ?: continue
                val parts = secInfo.startTime.split(":")
                val h = parts.getOrNull(0)?.toIntOrNull() ?: continue
                val m = parts.getOrNull(1)?.toIntOrNull() ?: 0

                val classStartCal = (targetDay.clone() as Calendar).apply {
                    set(Calendar.HOUR_OF_DAY, h)
                    set(Calendar.MINUTE, m)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }
                val triggerAt = classStartCal.timeInMillis - leadMinutes * 60_000L
                if (triggerAt <= nowMs + 10_000L) continue

                val reqCode = 100_000 + (("${course.id}_${targetDay.get(Calendar.DAY_OF_YEAR)}_$startSec".hashCode() and 0x7FFFFFFF) % 400_000)
                val secLabel = if (startSec == endSec) "第${startSec}节" else "第${startSec}-${endSec}节"
                val loc = course.position.ifBlank { "见课表" }
                val teacherPart = if (course.teacher.isNotBlank() && course.teacher != "未知教师") " · ${course.teacher}" else ""

                val title = "即将上课：${course.cleanName}"
                val body = "${secInfo.startTime} ($secLabel) · $loc$teacherPart（${leadMinutes}分钟后开课）"

                scheduleSingleAlarm(
                    context = appCtx,
                    am = am,
                    requestCode = reqCode,
                    triggerAtMillis = triggerAt,
                    channelId = CHANNEL_PRE_CLASS,
                    title = title,
                    body = body
                )
                newIds.add(reqCode.toString())
                scheduledCount++
            }
        }

        saveTrackedAlarms(appCtx, KEY_CLASS_ALARM_IDS, newIds)
        return scheduledCount
    }

    /**
     * Derives a stable, positive AlarmManager requestCode from [syncId] in [600_000, 1_999_999],
     * disjoint from pre-class alarm codes [100_000, 499_999].
     */
    fun reminderRequestCode(syncId: String): Int {
        return 600_000 + ((syncId.hashCode() and 0x7FFFFFFF) % 1_400_000)
    }

    fun rescheduleCustomReminders(
        context: Context,
        reminders: List<CourseReminderEntity>
    ): Int {
        ensureChannels(context)
        val appCtx = context.applicationContext
        val am = appCtx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return 0

        cancelTrackedAlarms(appCtx, am, KEY_TASK_ALARM_IDS)

        val nowMs = System.currentTimeMillis()
        val newIds = mutableSetOf<String>()
        var count = 0

        for (r in reminders) {
            if (r.isDone || r.deletedAtMillis != null) continue
            val leadTriggerAt = r.triggerAtMillis - r.leadMinutes * 60_000L
            val useFallbackExactTime = leadTriggerAt <= nowMs + 5_000L && r.triggerAtMillis > nowMs + 5_000L
            val triggerAt = when {
                leadTriggerAt > nowMs + 5_000L -> leadTriggerAt
                useFallbackExactTime -> r.triggerAtMillis
                else -> continue
            }

            val reqCode = reminderRequestCode(r.syncId.ifBlank { r.id.toString() })
            val prefix = if (r.courseName.isNotBlank()) "【${r.courseName}】" else "【日程提醒】"
            val title = "$prefix${r.title}"
            val leadHint = if (!useFallbackExactTime && r.leadMinutes > 0) "（提前${r.leadMinutes}分钟提醒）" else ""
            val body = (r.note.ifBlank { "请按时处理该项课程任务/作业" }) + leadHint

            scheduleSingleAlarm(
                context = appCtx,
                am = am,
                requestCode = reqCode,
                triggerAtMillis = triggerAt,
                channelId = CHANNEL_CUSTOM_TASK,
                title = title,
                body = body
            )
            newIds.add(reqCode.toString())
            count++
        }

        saveTrackedAlarms(appCtx, KEY_TASK_ALARM_IDS, newIds)
        return count
    }

    private fun scheduleSingleAlarm(
        context: Context,
        am: AlarmManager,
        requestCode: Int,
        triggerAtMillis: Long,
        channelId: String,
        title: String,
        body: String
    ) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_NOTIF_ID, requestCode)
            putExtra(EXTRA_CHANNEL_ID, channelId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_BODY, body)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                if (am.canScheduleExactAlarms()) {
                    am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                } else {
                    am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
                }
            } else {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
            }
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, pi)
        } catch (_: Exception) {
        }
    }

    private fun cancelTrackedAlarms(context: Context, am: AlarmManager, prefKey: String) {
        val prefs = context.getSharedPreferences(PREF_SCHEDULED_IDS, Context.MODE_PRIVATE)
        val existing = prefs.getStringSet(prefKey, emptySet()) ?: emptySet()
        for (idStr in existing) {
            val reqCode = idStr.toIntOrNull() ?: continue
            val intent = Intent(context, ReminderReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
            )
            if (pi != null) {
                am.cancel(pi)
                pi.cancel()
            }
        }
        prefs.edit().remove(prefKey).apply()
    }

    private fun saveTrackedAlarms(context: Context, prefKey: String, ids: Set<String>) {
        context.getSharedPreferences(PREF_SCHEDULED_IDS, Context.MODE_PRIVATE)
            .edit()
            .putStringSet(prefKey, ids)
            .apply()
    }
}
