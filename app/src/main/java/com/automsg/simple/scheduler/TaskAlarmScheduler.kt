package com.automsg.simple.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.automsg.simple.data.TaskEntity
import com.automsg.simple.model.RepeatMode
import java.util.concurrent.TimeUnit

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

    fun nextTriggerTime(task: TaskEntity, now: Long = System.currentTimeMillis()): Long? {
        val stepMs = when (task.repeatMode) {
            RepeatMode.ONCE -> return null
            RepeatMode.DAILY -> TimeUnit.DAYS.toMillis(1)
            RepeatMode.WEEKLY -> TimeUnit.DAYS.toMillis(7)
        }
        var next = task.triggerTimeMillis
        while (next <= now) next += stepMs
        return next
    }

    private fun pendingIntent(context: Context, taskId: Long): PendingIntent {
        val intent = Intent(context, ScheduleTriggerReceiver::class.java).apply {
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
