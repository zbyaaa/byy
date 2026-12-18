package com.automsg.simple.scheduler

import com.automsg.simple.data.TaskEntity
import com.automsg.simple.model.TargetApp

/**
 * Root (KernelSU / Magisk) 工具类：
 * 1. 通过 `su -c "am start ..."` 绕过 Android 10+ 后台启动 Activity 限制（BAL），
 *    解决“必须在软件界面内才能打开目标 App，切到其他界面无反应”的 Bug。
 * 2. 同步定时任务表到 /data/adb/automsg/tasks.tsv，供可选的 KernelSU 守护模块在 App 被杀后依然准点唤醒。
 */
object RootShellHelper {

    fun testRootAvailable(): Boolean = runCatching {
        val p = Runtime.getRuntime().exec(arrayOf("su", "-c", "id"))
        val out = p.inputStream.bufferedReader().readText()
        p.waitFor() == 0 && out.contains("uid=0")
    }.getOrDefault(false)

    fun launchAndBroadcastAsRoot(
        userId: Int,
        packageName: String,
        targetApp: TargetApp,
        payloadJson: String,
        silent: Boolean
    ): Boolean {
        return runCatching {
            val escaped = payloadJson.replace("'", "'"'"'")
            val userFlag = if (userId > 0) "--user $userId" else "--user 0"

            // 1) 向宿主进程发送广播（若宿主已存活可立即入队）
            val cmdBroadcast = buildString {
                append("am broadcast ").append(userFlag)
                append(" -a ").append(IpcContract.ACTION_EXECUTE_UI_SEND)
                append(" -p ").append(packageName)
                append(" -f 32") // FLAG_INCLUDE_STOPPED_PACKAGES
                append(" --es ").append(IpcContract.EXTRA_TOKEN).append(" '").append(IpcContract.SHARED_TOKEN).append("'")
                append(" --es ").append(IpcContract.EXTRA_PAYLOAD_JSON).append(" '").append(escaped).append("'")
            }

            // 2) 通过 Root am start 强行拉起目标 App（绕过后台 BAL 限制，无论当前在桌面还是其他 App 均可触发）
            //    优先使用已知启动组件；若为自定义改包名分身则用 -a MAIN -c LAUNCHER -p <pkg>
            val componentPart = if (packageName == targetApp.packageName) {
                "-n ${targetApp.launcherComponent}"
            } else {
                "-a android.intent.action.MAIN -c android.intent.category.LAUNCHER -p $packageName"
            }

            val cmdStart = buildString {
                append("am start ").append(userFlag).append(" ")
                append(componentPart)
                append(" -f 0x10000000") // FLAG_ACTIVITY_NEW_TASK
                append(" --es ").append(IpcContract.EXTRA_TOKEN).append(" '").append(IpcContract.SHARED_TOKEN).append("'")
                append(" --es ").append(IpcContract.EXTRA_PAYLOAD_JSON).append(" '").append(escaped).append("'")
                append(" --ez ").append(IpcContract.EXTRA_SILENT_MODE).append(" ").append(silent)
            }

            // 3) 若第一步启动后广播早于进程冷启动，延迟 1.5 秒补发一次广播确保宿主 100% 收到任务
            val fullCmd = "$cmdBroadcast; $cmdStart; (sleep 1.5; $cmdBroadcast) &"
            val p = Runtime.getRuntime().exec(arrayOf("su", "-c", fullCmd))
            p.waitFor() == 0
        }.getOrDefault(false)
    }

    /**
     * 导出所有启用任务到 /data/adb/automsg/tasks.tsv (格式: taskId<TAB>triggerEpochSec)
     * 配合 KernelSU 守护模块 (AutoMsgSimple_KSU_Daemon.zip) 实现 App 被强杀后依然准点触发。
     */
    fun syncTasksForKsuDaemon(enabledTasks: List<TaskEntity>) {
        runCatching {
            val lines = enabledTasks.joinToString("\n") { "${it.id}\t${it.triggerTimeMillis / 1000L}" }
            val cmd = "mkdir -p /data/adb/automsg && printf '$lines\n' > /data/adb/automsg/tasks.tsv"
            Runtime.getRuntime().exec(arrayOf("su", "-c", cmd)).waitFor()
        }
    }
}
