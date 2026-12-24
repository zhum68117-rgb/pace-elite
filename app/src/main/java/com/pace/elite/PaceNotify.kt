package com.pace.elite

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import java.util.Calendar

/**
 * 今日训练通知 + 每日 08:00 提醒。
 * 开关存在 state.notify.enabled；需要 POST_NOTIFICATIONS（Android 13+）权限，未授权时静默跳过。
 */
internal object PaceNotify {
    const val CHANNEL_ID = "daily_training"
    const val NOTIFY_ID = 4101
    const val REMIND_ACTION = "com.pace.elite.action.DAILY_REMINDER"
    private const val REMIND_REQUEST = 4102

    private fun manager(context: Context): NotificationManager? =
        context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager

    fun ensureChannel(context: Context) {
        val nm = manager(context) ?: return
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(CHANNEL_ID, "今日训练", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = "今日课表与恢复状态提醒"
            }
            nm.createNotificationChannel(ch)
        }
    }

    fun canPost(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return false
        return manager(context)?.areNotificationsEnabled() == true
    }

    fun publish(context: Context, title: String, detail: String, status: String) {
        val ctx = context.applicationContext
        if (!canPost(ctx)) return
        try {
            ensureChannel(ctx)
            val intent = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
            val pi = PendingIntent.getActivity(ctx, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            val text = listOf(status, detail).filter { it.isNotBlank() }.joinToString(" · ")
                .ifBlank { "打开应用查看今日安排" }
            val n = NotificationCompat.Builder(ctx, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_launcher_monochrome)
                .setContentTitle("今日训练 · ${title.ifBlank { "Pace Elite" }}")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setOnlyAlertOnce(true)
                .setCategory(NotificationCompat.CATEGORY_STATUS)
                .build()
            manager(ctx)?.notify(NOTIFY_ID, n)
        } catch (_: Exception) {
        }
    }

    fun cancel(context: Context) {
        try {
            manager(context.applicationContext)?.cancel(NOTIFY_ID)
        } catch (_: Exception) {
        }
    }

    /** 每天 08:00 的不精确重复提醒（由系统合并唤醒，不额外耗电）。 */
    fun scheduleReminder(context: Context) {
        try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            val cal = Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 8); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                if (timeInMillis <= System.currentTimeMillis()) add(Calendar.DAY_OF_YEAR, 1)
            }
            am.setInexactRepeating(AlarmManager.RTC_WAKEUP, cal.timeInMillis, AlarmManager.INTERVAL_DAY, reminderIntent(context))
        } catch (_: Exception) {
        }
    }

    fun cancelReminder(context: Context) {
        try {
            val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
            am.cancel(reminderIntent(context))
        } catch (_: Exception) {
        }
    }

    private fun reminderIntent(context: Context): PendingIntent {
        val i = Intent(context, PaceReminderReceiver::class.java).setAction(REMIND_ACTION)
        return PendingIntent.getBroadcast(context, REMIND_REQUEST, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}

/** 每日 08:00 提醒 + 开机后重排闹钟。 */
class PaceReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        Thread({
            try {
                val ctx = context.applicationContext
                val store = PaceStore(ctx)
                val enabled = store.data.optJSONObject("notify")?.optBoolean("enabled", false) == true
                if (enabled) {
                    when (intent.action) {
                        Intent.ACTION_BOOT_COMPLETED -> PaceNotify.scheduleReminder(ctx)
                        PaceNotify.REMIND_ACTION -> {
                            val info = PaceWidget.todayInfo(ctx)
                            PaceNotify.publish(ctx, info.title, info.detail, PaceWidget.statusLabel(info.status).first)
                        }
                    }
                }
            } catch (_: Exception) {
            } finally {
                pending.finish()
            }
        }, "pace-reminder").start()
    }
}
