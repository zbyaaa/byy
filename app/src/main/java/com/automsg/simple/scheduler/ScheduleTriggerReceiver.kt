package com.automsg.simple.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.automsg.simple.App
import com.automsg.simple.data.LogEntity
import com.automsg.simple.model.DispatchTaskPayload
import com.automsg.simple.model.RunMode
import com.google.gson.Gson
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class ScheduleTriggerReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val taskId = intent.getLongExtra(TaskAlarmScheduler.EXTRA_TASK_ID, -1L)
        if (taskId <= 0L) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dao = App.instance.db.taskDao()
                val task = dao.getById(taskId) ?: return@launch
                if (!task.enabled || task.targetNames.isEmpty()) return@launch

                val payload = DispatchTaskPayload(
                    taskId = task.id,
                    packageName = task.targetApp.packageName,
                    targetNames = task.targetNames,
                    messageText = task.messageText,
                    runMode = task.runMode
                )
                val payloadJson = Gson().toJson(payload)

                // 1) 先向已存活的宿主进程发送定向广播（可零切换唤醒后台已存活宿主）
                val broadcast = Intent(IpcContract.ACTION_EXECUTE_UI_SEND).apply {
                    `package` = task.targetApp.packageName
                    addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
                    putExtra(IpcContract.EXTRA_TOKEN, IpcContract.SHARED_TOKEN)
                    putExtra(IpcContract.EXTRA_PAYLOAD_JSON, payloadJson)
                }
                context.sendBroadcast(broadcast)

                // 2) 拉起目标 App 的启动 Activity（并附带 payload）：
                //    - 前台模式：正常切到前台打开聊天框输入并点击发送
                //    - 后台静默模式：标记 EXTRA_SILENT_MODE=true，宿主端 Hook 在 onCreate/onResume
                //      自动将窗口设为不可见并 moveTaskToBack(true)，静默完成操作
                val launchIntent = context.packageManager.getLaunchIntentForPackage(task.targetApp.packageName)
                if (launchIntent != null) {
                    launchIntent.addFlags(
                        Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                    )
                    launchIntent.putExtra(IpcContract.EXTRA_TOKEN, IpcContract.SHARED_TOKEN)
                    launchIntent.putExtra(IpcContract.EXTRA_PAYLOAD_JSON, payloadJson)
                    launchIntent.putExtra(
                        IpcContract.EXTRA_SILENT_MODE,
                        task.runMode == RunMode.BACKGROUND_SILENT
                    )
                    runCatching { context.startActivity(launchIntent) }
                }

                // 3) 更新下一次触发时间或关闭单次任务
                val nextTime = TaskAlarmScheduler.nextTriggerTime(task)
                val updated = if (nextTime != null) {
                    task.copy(triggerTimeMillis = nextTime)
                } else {
                    task.copy(enabled = false)
                }
                dao.update(updated)
                if (updated.enabled) {
                    TaskAlarmScheduler.schedule(context, updated)
                }

                App.instance.db.logDao().insert(
                    LogEntity(
                        taskId = task.id,
                        targetApp = task.targetApp,
                        targetName = task.targetNames.joinToString("、"),
                        runMode = task.runMode,
                        success = true,
                        detail = "已按【${task.runMode.displayName}】触发并唤醒 ${task.targetApp.displayName}"
                    )
                )
            } finally {
                pending.finish()
            }
        }
    }
}
