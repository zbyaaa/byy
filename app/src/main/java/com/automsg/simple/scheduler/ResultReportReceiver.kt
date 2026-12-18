package com.automsg.simple.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.automsg.simple.App
import com.automsg.simple.data.LogEntity
import com.automsg.simple.model.RunMode
import com.automsg.simple.model.TargetApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ResultReportReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != IpcContract.ACTION_TASK_RESULT) return
        if (intent.getStringExtra(IpcContract.EXTRA_TOKEN) != IpcContract.SHARED_TOKEN) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val pkg = intent.getStringExtra(IpcContract.EXTRA_PACKAGE_NAME) ?: return@launch
                val app = TargetApp.fromPackage(pkg) ?: TargetApp.WECHAT
                val runMode = runCatching {
                    RunMode.valueOf(intent.getStringExtra(IpcContract.EXTRA_RUN_MODE) ?: RunMode.FOREGROUND.name)
                }.getOrDefault(RunMode.FOREGROUND)

                App.instance.db.logDao().insert(
                    LogEntity(
                        taskId = intent.getLongExtra(IpcContract.EXTRA_TASK_ID, 0L),
                        targetApp = app,
                        targetName = intent.getStringExtra(IpcContract.EXTRA_TARGET_NAME).orEmpty(),
                        runMode = runMode,
                        success = intent.getBooleanExtra(IpcContract.EXTRA_SUCCESS, false),
                        detail = intent.getStringExtra(IpcContract.EXTRA_DETAIL).orEmpty()
                    )
                )
            } finally {
                pending.finish()
            }
        }
    }
}
