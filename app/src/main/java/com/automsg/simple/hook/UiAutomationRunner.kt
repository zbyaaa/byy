package com.automsg.simple.hook

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.AdapterView
import android.widget.EditText
import android.widget.TextView
import com.automsg.simple.model.DispatchTaskPayload
import com.automsg.simple.model.RunMode
import com.automsg.simple.scheduler.IpcContract
import com.highcapable.yukihookapi.hook.log.YLog
import java.lang.ref.WeakReference
import java.util.ArrayDeque

/**
 * 修复版 UI 自动化执行器：
 * 1. 解决微信 (NoMeasuredTextView) / QQ (SingleLineTextView) / 抖音等非标准 TextView 无法读取联系人/群聊名的问题：
 *    同时读取 TextView.text、contentDescription、反射 getText() 与 AccessibilityNodeInfo。
 * 2. 解决 ListView / RecyclerView 点击无效问题：
 *    命中 AdapterView (ListView) 时优先调用 performItemClick，同时支持模拟中心坐标触摸点击 (MotionEvent)。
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
    private var clickedTargetRecently = false

    fun enqueueTask(payload: DispatchTaskPayload) {
        mainHandler.post {
            if (currentTask?.taskId == payload.taskId && activeTarget != null) return@post

            currentTask = payload
            pendingTargets.clear()
            payload.targetNames.forEach { pendingTargets.addLast(it) }
            activeTarget = pendingTargets.pollFirst()
            retryCount = 0
            clickedTargetRecently = false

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
        scheduleStep(activity, delayMs = 800L)
    }

    private fun scheduleStep(activity: Activity, delayMs: Long) {
        mainHandler.postDelayed({ executeStep(activity) }, delayMs)
    }

    private fun executeStep(activity: Activity) {
        val task = currentTask ?: return
        val targetName = activeTarget ?: return
        if (activity.isFinishing || activity.isDestroyed) return

        val root = activity.window?.decorView ?: return
        val inputBox = findChatInputBox(root)
        val headerMatches = containsVisibleText(root, targetName)

        // 若已进入聊天页（存在底部输入框，且顶部标题匹配或刚刚点击了目标会话）
        if (inputBox != null && (headerMatches || clickedTargetRecently)) {
            clickedTargetRecently = false
            performTypeAndSend(activity, root, inputBox, task, targetName)
            return
        }

        // 在当前消息列表中查找匹配联系人/群聊名称的任意 View（兼容微信 NoMeasuredTextView 等自定义控件）
        val matchedView = findViewMatchingText(root, targetName)
        if (matchedView != null) {
            YLog.info(msg = "[AutoMsgSimple] Found target view for [$targetName]: ${matchedView.javaClass.name}")
            smartClick(matchedView, root)
            clickedTargetRecently = true
            retryCount = 0
            scheduleStep(activity, delayMs = 1000L)
            return
        }

        // 如果当前停留在其他人的聊天窗口，先返回消息列表
        if (inputBox != null && retryCount == 0) {
            retryCount++
            @Suppress("DEPRECATION")
            activity.onBackPressed()
            scheduleStep(activity, delayMs = 800L)
            return
        }

        retryCount++
        if (retryCount <= 6) {
            scheduleStep(activity, delayMs = 900L)
        } else {
            reportResult(
                context = activity.applicationContext,
                task = task,
                targetName = targetName,
                success = false,
                detail = "重试 6 次仍未在当前界面找到【$targetName】，请确认该好友/群聊在消息列表首页可见且名称准确"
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

        mainHandler.postDelayed({
            val sendBtn = findSendButton(root)
            if (sendBtn != null) {
                if (!sendBtn.performClick()) {
                    dispatchTouchClick(sendBtn)
                }
                reportResult(
                    context = activity.applicationContext,
                    task = task,
                    targetName = targetName,
                    success = true,
                    detail = "已自动打开聊天框、输入文字并点击发送"
                )
            } else {
                reportResult(
                    context = activity.applicationContext,
                    task = task,
                    targetName = targetName,
                    success = false,
                    detail = "已键入文字，但未定位到「发送」按钮"
                )
            }
            advanceToNextTarget(activity, task)
        }, 500L)
    }

    private fun advanceToNextTarget(activity: Activity, task: DispatchTaskPayload) {
        retryCount = 0
        clickedTargetRecently = false
        val next = pendingTargets.pollFirst()
        if (next != null) {
            activeTarget = next
            @Suppress("DEPRECATION")
            activity.onBackPressed()
            scheduleStep(activity, delayMs = 1300L)
        } else {
            activeTarget = null
            currentTask = null
            if (task.runMode == RunMode.BACKGROUND_SILENT) {
                mainHandler.postDelayed({
                    runCatching { activity.moveTaskToBack(true) }
                }, 400L)
            }
        }
    }

    /**
     * 通用文本提取：兼容标准 TextView、微信 NoMeasuredTextView、QQ SingleLineTextView 与无障碍节点文本
     */
    private fun extractAllText(v: View): String {
        val parts = mutableListOf<String>()
        if (v is TextView) {
            v.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
        } else {
            // 反射调用非 TextView 子类的 getText()（如微信 NoMeasuredTextView）
            runCatching {
                val m = v.javaClass.getMethod("getText")
                val res = m.invoke(v)
                res?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
            }
        }
        v.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }

        if (parts.isEmpty()) {
            runCatching {
                val info = v.createAccessibilityNodeInfo()
                info?.text?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
                info?.contentDescription?.toString()?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(it) }
            }
        }
        return parts.joinToString(" ")
    }

    private fun findViewMatchingText(root: View, keyword: String): View? {
        var exactMatch: View? = null
        var containsMatch: View? = null
        traverse(root) { v ->
            if (exactMatch != null || !v.isShown || v is EditText) return@traverse
            val txt = extractAllText(v)
            if (txt.isEmpty()) return@traverse
            if (txt == keyword) {
                exactMatch = v
            } else if (containsMatch == null && txt.contains(keyword)) {
                containsMatch = v
            }
        }
        return exactMatch ?: containsMatch
    }

    private fun containsVisibleText(root: View, keyword: String): Boolean {
        return findViewMatchingText(root, keyword) != null
    }

    /**
     * 智能点击：
     * 1. 若位于 ListView (AdapterView) 内，调用 performItemClick 触发列表项打开事件（微信主列表必需）；
     * 2. 否则向上查找可点击父容器调用 performClick()；
     * 3. 若均未消费，向该 View 中心派发真实 MotionEvent DOWN/UP 事件。
     */
    private fun smartClick(target: View, root: View) {
        var curr: View? = target
        while (curr != null && curr != root) {
            val parent = curr.parent
            if (parent is AdapterView<*>) {
                val pos = parent.getPositionForView(curr)
                if (pos != AdapterView.INVALID_POSITION) {
                    val id = parent.getItemIdAtPosition(pos)
                    val handled = runCatching { parent.performItemClick(curr, pos, id) }.getOrDefault(false)
                    if (handled) return
                }
            }
            curr = parent as? View
        }

        var clickable: View? = target
        while (clickable != null && !clickable.isClickable) {
            clickable = clickable.parent as? View
        }
        if (clickable != null && clickable.isClickable && clickable.performClick()) {
            return
        }
        dispatchTouchClick(target)
    }

    private fun dispatchTouchClick(view: View) {
        runCatching {
            val now = SystemClock.uptimeMillis()
            val cx = view.width / 2f
            val cy = view.height / 2f
            val down = MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, cx, cy, 0)
            val up = MotionEvent.obtain(now, now + 45L, MotionEvent.ACTION_UP, cx, cy, 0)
            view.dispatchTouchEvent(down)
            view.dispatchTouchEvent(up)
            down.recycle()
            up.recycle()
        }
    }

    private fun findChatInputBox(root: View): EditText? {
        val candidates = mutableListOf<EditText>()
        traverse(root) { v ->
            if (v is EditText && v.isShown && v.isEnabled) candidates.add(v)
        }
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
            val txt = extractAllText(v)
            val matchedText = profile.sendButtonTexts.any { it.equals(txt, ignoreCase = true) } ||
                profile.sendButtonDescHints.any { it.equals(txt, ignoreCase = true) }
            val matchedId = if (v.id != View.NO_ID) {
                runCatching {
                    val name = v.resources.getResourceEntryName(v.id).lowercase()
                    name.contains("btn_send") || name == "send" || name.endsWith("_send")
                }.getOrDefault(false)
            } else false

            if ((matchedText || matchedId) && (v.isClickable || (v.parent as? View)?.isClickable == true)) {
                found = if (v.isClickable) v else (v.parent as? View)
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
