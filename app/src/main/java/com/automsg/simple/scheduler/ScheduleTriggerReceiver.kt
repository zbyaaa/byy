package com.automsg.simple.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.automsg.simple.App
import com.automsg.simple.data.LogEntity
import com.automsg.simple.data.TaskEntity
import com.automsg.simple.model.CloneDefaults
import com.automsg.simple.model.DispatchTaskPayload
import com.automsg.simple.model.RunMode
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScheduleTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(TaskAlarmScheduler.EXTRA_TASK_ID, -1L)
            .takeIf { it > 0L }
            ?: intent.getStringExtra(TaskAlarmScheduler.EXTRA_TASK_ID)?.toLongOrNull()
            ?: -1L
        if (taskId <= 0L) return

        val isManualTest = intent.getBooleanExtra("is_manual_test", false)
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = App.instance.db.taskDao()
                val task = dao.getById(taskId) ?: return@launch
                if ((!task.enabled && !isManualTest) || task.targetNames.isEmpty()) return@launch

                dispatchTaskNow(context, task)

                if (!isManualTest) {
                    val nextTime = TaskAlarmScheduler.nextTriggerAfterRun(task)
                    val updated = if (nextTime != null) {
                        task.copy(triggerTimeMillis = nextTime)
                    } else {
                        task.copy(enabled = false)
                    }
                    dao.update(updated)
                    if (updated.enabled) {
                        TaskAlarmScheduler.schedule(context, updated)
                    }
                    RootShellHelper.syncTasksForKsuDaemon(dao.getEnabled())
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        suspend fun dispatchTaskNow(context: Context, task: TaskEntity) {
            val effectivePackage = task.clonePackageOverride.trim().ifBlank { task.targetApp.packageName }
            val userId = if (task.cloneIndex > 0 && task.clonePackageOverride.isBlank()) task.cloneUserId else 0
            val payload = DispatchTaskPayload(
                taskId = task.id,
                packageName = effectivePackage,
                targetNames = task.targetNames,
                messageText = task.messageText,
                runMode = task.runMode,
                cloneIndex = task.cloneIndex
            )
            val payloadJson = Gson().toJson(payload)
            val silent = task.runMode == RunMode.BACKGROUND_SILENT

            // 优先使用 Root (su) 唤起目标 App，彻底绕过 Android 10+ 后台启动限制 (BAL)
            val rootOk = RootShellHelper.launchAndBroadcastAsRoot(
                userId = userId,
                packageName = effectivePackage,
                targetApp = task.targetApp,
                payloadJson = payloadJson,
                silent = silent
            )

            val note = if (rootOk) {
                "【${CloneDefaults.label(task.cloneIndex)}】已通过 Root 绕过后台限制唤醒 $effectivePackage"
            } else {
                // 未授权 Root 时退回普通广播 + startActivity
                val broadcast = Intent(IpcContract.ACTION_EXECUTE_UI_SEND).apply {
                    `package` = effectivePackage
                    addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                    putExtra(IpcContract.EXTRA_TOKEN, IpcContract.SHARED_TOKEN)
                    putExtra(IpcContract.EXTRA_PAYLOAD_JSON, payloadJson)
                }
                context.sendBroadcast(broadcast)

                context.packageManager.getLaunchIntentForPackage(effectivePackage)?.let { launchIntent ->
                    launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    launchIntent.putExtra(IpcContract.EXTRA_TOKEN, IpcContract.SHARED_TOKEN)
                    launchIntent.putExtra(IpcContract.EXTRA_PAYLOAD_JSON, payloadJson)
                    launchIntent.putExtra(IpcContract.EXTRA_SILENT_MODE, silent)
                    runCatching { context.startActivity(launchIntent) }
                }
                "【${CloneDefaults.label(task.cloneIndex)}】未获取到 Root，已降级为普通唤醒（后台可能受系统限制，建议在 KSU/Magisk 中授权 Root）"
            }

            App.instance.db.logDao().insert(
                LogEntity(
                    taskId = task.id,
                    targetApp = task.targetApp,
                    targetName = task.targetNames.joinToString("、"),
                    runMode = task.runMode,
                    success = rootOk,
                    detail = note
                )
            )
        }
    }
}
