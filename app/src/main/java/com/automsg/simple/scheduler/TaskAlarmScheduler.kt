package com.automsg.simple.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.automsg.simple.data.TaskEntity
import com.automsg.simple.model.RepeatMode
import java.util.Calendar

object TaskAlarmScheduler {
    const val EXTRA_TASK_ID = "extra_task_id"

    fun schedule(context: Context, task: TaskEntity) {
        if (!task.enabled) {
            cancel(context, task.id)
            return
        }
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = pendingIntent(context, task.id)
        val triggerAt = maxOf(task.triggerTimeMillis, System.currentTimeMillis() + 1000L)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && !am.canScheduleExactAlarms()) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        } else {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAt, pi)
        }
    }

    fun cancel(context: Context, taskId: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pendingIntent(context, taskId))
    }

    fun computeNextTriggerTime(
        repeatMode: RepeatMode,
        year: Int,
        month: Int,
        day: Int,
        hour: Int,
        minute: Int,
        customDays: List<Int>,
        nowMillis: Long = System.currentTimeMillis()
    ): Long {
        val cal = Calendar.getInstance()
        return when (repeatMode) {
            RepeatMode.ONCE -> {
                cal.set(Calendar.YEAR, year)
                cal.set(Calendar.MONTH, (month - 1).coerceIn(0, 11))
                cal.set(Calendar.DAY_OF_MONTH, day.coerceIn(1, 31))
                cal.set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                cal.set(Calendar.MINUTE, minute.coerceIn(0, 59))
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                cal.timeInMillis
            }

            RepeatMode.DAILY -> {
                cal.timeInMillis = nowMillis
                cal.set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                cal.set(Calendar.MINUTE, minute.coerceIn(0, 59))
                cal.set(Calendar.SECOND, 0)
                cal.set(Calendar.MILLISECOND, 0)
                if (cal.timeInMillis <= nowMillis) cal.add(Calendar.DAY_OF_YEAR, 1)
                cal.timeInMillis
            }

            RepeatMode.CUSTOM_DAYS -> {
                val allowed = customDays.filter { it in 1..7 }.distinct()
                if (allowed.isEmpty()) {
                    cal.timeInMillis = nowMillis
                    cal.set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                    cal.set(Calendar.MINUTE, minute.coerceIn(0, 59))
                    cal.set(Calendar.SECOND, 0)
                    cal.set(Calendar.MILLISECOND, 0)
                    if (cal.timeInMillis <= nowMillis) cal.add(Calendar.DAY_OF_YEAR, 1)
                    cal.timeInMillis
                } else {
                    for (offset in 0..7) {
                        val candidate = Calendar.getInstance().apply {
                            timeInMillis = nowMillis
                            add(Calendar.DAY_OF_YEAR, offset)
                            set(Calendar.HOUR_OF_DAY, hour.coerceIn(0, 23))
                            set(Calendar.MINUTE, minute.coerceIn(0, 59))
                            set(Calendar.SECOND, 0)
                            set(Calendar.MILLISECOND, 0)
                        }
                        val isoWeekday = toIsoWeekday(candidate.get(Calendar.DAY_OF_WEEK))
                        if (isoWeekday in allowed && candidate.timeInMillis > nowMillis) {
                            return candidate.timeInMillis
                        }
                    }
                    nowMillis + 24 * 60 * 60 * 1000L
                }
            }
        }
    }

    fun nextTriggerAfterRun(task: TaskEntity, now: Long = System.currentTimeMillis()): Long? {
        if (task.repeatMode == RepeatMode.ONCE) return null
        val c = Calendar.getInstance().apply { timeInMillis = now }
        return computeNextTriggerTime(
            repeatMode = task.repeatMode,
            year = c.get(Calendar.YEAR),
            month = c.get(Calendar.MONTH) + 1,
            day = c.get(Calendar.DAY_OF_MONTH),
            hour = task.hour,
            minute = task.minute,
            customDays = task.customDays,
            nowMillis = now
        )
    }

    private fun toIsoWeekday(calendarDayOfWeek: Int): Int = when (calendarDayOfWeek) {
        Calendar.MONDAY -> 1
        Calendar.TUESDAY -> 2
        Calendar.WEDNESDAY -> 3
        Calendar.THURSDAY -> 4
        Calendar.FRIDAY -> 5
        Calendar.SATURDAY -> 6
        Calendar.SUNDAY -> 7
        else -> 1
    }

    private fun pendingIntent(context: Context, taskId: Long): PendingIntent {
        val intent = Intent(context, ScheduleTriggerReceiver::class.java).apply {
            action = IpcContract.ACTION_TRIGGER_TASK
            putExtra(EXTRA_TASK_ID, taskId)
        }
        return PendingIntent.getBroadcast(
            context,
            taskId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }
}
