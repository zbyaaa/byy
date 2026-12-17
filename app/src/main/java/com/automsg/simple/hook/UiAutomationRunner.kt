package com.automsg.simple.hook

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import com.automsg.simple.model.DispatchTaskPayload
import com.automsg.simple.model.RunMode
import com.automsg.simple.scheduler.IpcContract
import com.highcapable.yukihookapi.hook.log.YLog
import java.lang.ref.WeakReference
import java.util.ArrayDeque

/**
 * 宿主进程内的 UI 自动操作状态机：
 * 1. 收到任务队列后，按顺序处理每个目标联系人/群聊名称；
 * 2. 在当前 Activity 的 View 树中：
 *    - 若尚未进入对应聊天框：查找文本匹配目标好友/群聊名称的会话条目并点击打开；
 *    - 若已进入聊天框（存在可见 EditText 输入框）：自动键入文字，短暂延迟后点击「发送」按钮；
 * 3. 若配置为 BACKGROUND_SILENT 模式：在操作过程中保持窗口静默并在完成后自动退回后台 (moveTaskToBack)。
 */
class UiAutomationRunner(
    private val packageName: String,
    private val profile: AppUiProfile
) {
    private val mainHandler = Handler(Looper.getMainLooper())

    private var currentTask: DispatchTaskPayload? = null
    private val pendingTargets = ArrayDeque<String>()
    private var activeTarget: String? = null
    private var lastActivityRef: WeakReference<Activity>? = null
    private var retryCount = 0

    fun enqueueTask(payload: DispatchTaskPayload) {
        mainHandler.post {
            // 避免同一 taskId 重复入队（广播 + startActivity 双通道兜底时去重）
            if (currentTask?.taskId == payload.taskId && activeTarget != null) return@post

            currentTask = payload
            pendingTargets.clear()
            payload.targetNames.forEach { pendingTargets.addLast(it) }
            activeTarget = pendingTargets.pollFirst()
            retryCount = 0

            YLog.info(msg = "[AutoMsgSimple] Enqueued task #${payload.taskId} (${payload.runMode}), targets=${payload.targetNames}")
            lastActivityRef?.get()?.let { activity ->
                if (!activity.isFinishing && !activity.isDestroyed) {
                    scheduleStep(activity, delayMs = 600L)
                }
            }
        }
    }

    fun onActivityResumed(activity: Activity) {
        lastActivityRef = WeakReference(activity)
        val task = currentTask ?: return
        if (activeTarget == null) return

        // 后台静默模式：降低视觉打扰，让窗口透明且不拦截触摸
        if (task.runMode == RunMode.BACKGROUND_SILENT) {
            runCatching {
                activity.window?.decorView?.alpha = 0.01f
            }
        }

        scheduleStep(activity, delayMs = 800L)
    }

    private fun scheduleStep(activity: Activity, delayMs: Long) {
        mainHandler.postDelayed({
            executeStep(activity)
        }, delayMs)
    }

    private fun executeStep(activity: Activity) {
        val task = currentTask ?: return
        val targetName = activeTarget ?: return
        if (activity.isFinishing || activity.isDestroyed) return

        val root = activity.window?.decorView ?: return

        // 检查是否已在目标聊天框（聊天标题含目标名称，且存在聊天输入框）
        val inputBox = findChatInputBox(root)
        val isInTargetChat = inputBox != null && containsVisibleText(root, targetName)

        if (isInTargetChat && inputBox != null) {
            performTypeAndSend(activity, root, inputBox, task, targetName)
            return
        }

        // 若不在目标聊天框，尝试在当前列表（消息列表 / 通讯录）点击该好友/群聊条目
        val targetRow = findClickableItemByText(root, targetName)
        if (targetRow != null) {
            YLog.info(msg = "[AutoMsgSimple] Clicking conversation item: $targetName")
            targetRow.performClick()
            retryCount = 0
            // 点击后等待聊天界面加载完成再继续执行输入与发送
            scheduleStep(activity, delayMs = 900L)
            return
        }

        // 若当前在别人的聊天框，尝试返回上一页回到消息列表
        if (inputBox != null && retryCount == 0) {
            retryCount++
            @Suppress("DEPRECATION")
            activity.onBackPressed()
            scheduleStep(activity, delayMs = 800L)
            return
        }

        // 有限次重试，避免死循环
        retryCount++
        if (retryCount <= 5) {
            scheduleStep(activity, delayMs = 1000L)
        } else {
            reportResult(
                context = activity.applicationContext,
                task = task,
                targetName = targetName,
                success = false,
                detail = "未在当前界面找到【$targetName】的聊天入口，请确认好友/群聊在消息列表中可见"
            )
            advanceToNextTarget(activity, task)
        }
    }

    private fun performTypeAndSend(
        activity: Activity,
        root: View,
        inputBox: EditText,
        task: DispatchTaskPayload,
        targetName: String
    ) {
        runCatching {
            inputBox.requestFocus()
            inputBox.setText(task.messageText)
            inputBox.setSelection(task.messageText.length)
        }.onFailure { err ->
            reportResult(activity.applicationContext, task, targetName, false, "输入框写入失败: ${err.message}")
            advanceToNextTarget(activity, task)
            return
        }

        // 等待输入框内容变更后「发送」按钮渲染出来
        mainHandler.postDelayed({
            val sendBtn = findSendButton(root)
            if (sendBtn != null) {
                sendBtn.performClick()
                YLog.info(msg = "[AutoMsgSimple] Clicked Send button for $targetName")
                reportResult(
                    context = activity.applicationContext,
                    task = task,
                    targetName = targetName,
                    success = true,
                    detail = "已自动输入文字并点击发送"
                )
            } else {
                reportResult(
                    context = activity.applicationContext,
                    task = task,
                    targetName = targetName,
                    success = false,
                    detail = "已键入文字，但未找到「发送」按钮"
                )
            }
            advanceToNextTarget(activity, task)
        }, 450L)
    }

    private fun advanceToNextTarget(activity: Activity, task: DispatchTaskPayload) {
        retryCount = 0
        val next = pendingTargets.pollFirst()
        if (next != null) {
            activeTarget = next
            // 返回消息列表准备打开下一个好友/群聊
            @Suppress("DEPRECATION")
            activity.onBackPressed()
            scheduleStep(activity, delayMs = 1500L)
        } else {
            // 全部目标发送完成
            activeTarget = null
            currentTask = null
            if (task.runMode == RunMode.BACKGROUND_SILENT) {
                runCatching {
                    activity.window?.decorView?.alpha = 1f
                    activity.moveTaskToBack(true)
                }
            }
        }
    }

    private fun findChatInputBox(root: View): EditText? {
        val candidates = mutableListOf<EditText>()
        traverse(root) { v ->
            if (v is EditText && v.isShown && v.isEnabled) {
                candidates.add(v)
            }
        }
        // 聊天输入框通常位于屏幕下半区（排除顶部搜索栏）
        return candidates.maxByOrNull { v ->
            val loc = IntArray(2)
            v.getLocationOnScreen(loc)
            loc[1]
        }
    }

    private fun findSendButton(root: View): View? {
        var found: View? = null
        traverse(root) { v ->
            if (found != null || !v.isShown || !v.isEnabled) return@traverse
            val text = (v as? TextView)?.text?.toString()?.trim().orEmpty()
            val desc = v.contentDescription?.toString()?.trim().orEmpty()
            val textMatched = profile.sendButtonTexts.any { it.equals(text, ignoreCase = true) }
            val descMatched = profile.sendButtonDescHints.any { it.equals(desc, ignoreCase = true) }
            if ((textMatched || descMatched) && (v.isClickable || (v.parent as? View)?.isClickable == true)) {
                found = if (v.isClickable) v else (v.parent as? View)
            }
        }
        return found
    }

    private fun findClickableItemByText(root: View, keyword: String): View? {
        var match: View? = null
        traverse(root) { v ->
            if (match != null || !v.isShown) return@traverse
            if (v is TextView && v !is EditText) {
                val txt = v.text?.toString()?.trim().orEmpty()
                if (txt == keyword || txt.contains(keyword)) {
                    var p: View? = v
                    while (p != null && !p.isClickable) {
                        p = p.parent as? View
                    }
                    if (p != null && p.isClickable) {
                        match = p
                    }
                }
            }
        }
        return match
    }

    private fun containsVisibleText(root: View, keyword: String): Boolean {
        var found = false
        traverse(root) { v ->
            if (!found && v.isShown && v is TextView && v !is EditText) {
                val txt = v.text?.toString()?.trim().orEmpty()
                if (txt == keyword || txt.contains(keyword)) {
                    found = true
                }
            }
        }
        return found
    }

    private fun traverse(view: View, visitor: (View) -> Unit) {
        visitor(view)
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                traverse(view.getChildAt(i), visitor)
            }
        }
    }

    private fun reportResult(
        context: Context,
        task: DispatchTaskPayload,
        targetName: String,
        success: Boolean,
        detail: String
    ) {
        val intent = Intent(IpcContract.ACTION_TASK_RESULT).apply {
            `package` = IpcContract.MODULE_PACKAGE
            putExtra(IpcContract.EXTRA_TOKEN, IpcContract.SHARED_TOKEN)
            putExtra(IpcContract.EXTRA_TASK_ID, task.taskId)
            putExtra(IpcContract.EXTRA_PACKAGE_NAME, packageName)
            putExtra(IpcContract.EXTRA_TARGET_NAME, targetName)
            putExtra(IpcContract.EXTRA_RUN_MODE, task.runMode.name)
            putExtra(IpcContract.EXTRA_SUCCESS, success)
            putExtra(IpcContract.EXTRA_DETAIL, detail)
        }
        runCatching { context.sendBroadcast(intent) }
    }
}
