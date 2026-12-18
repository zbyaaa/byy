package com.automsg.simple.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.automsg.simple.App
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED && action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val enabled = App.instance.db.taskDao().getEnabled()
                enabled.forEach { TaskAlarmScheduler.schedule(context, it) }
                RootShellHelper.syncTasksForKsuDaemon(enabled)
            } finally {
                pending.finish()
            }
        }
    }
}
