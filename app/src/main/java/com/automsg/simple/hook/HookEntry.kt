package com.automsg.simple.hook

import android.app.Activity
import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import com.automsg.simple.model.DispatchTaskPayload
import com.automsg.simple.scheduler.IpcContract
import com.google.gson.Gson
import com.highcapable.yukihookapi.annotation.xposed.InjectYukiHookWithXposed
import com.highcapable.yukihookapi.hook.factory.configs
import com.highcapable.yukihookapi.hook.factory.encase
import com.highcapable.yukihookapi.hook.log.YLog
import com.highcapable.yukihookapi.hook.xposed.proxy.IYukiHookXposedInit
import java.util.concurrent.atomic.AtomicBoolean

@InjectYukiHookWithXposed
object HookEntry : IYukiHookXposedInit {

    private val initialized = AtomicBoolean(false)
    private val gson = Gson()

    override fun onInit() = configs {
        debugLog {
            tag = "AutoMsgSimple"
            isEnable = true
        }
    }

    override fun onHook() = encase {
        val profile = AppUiProfile.forPackage(packageName) ?: return@encase
        if (processName != packageName) return@encase

        onAppLifecycle {
            onCreate {
                if (!initialized.compareAndSet(false, true)) return@onCreate
                val app: Application = this
                val runner = UiAutomationRunner(packageName, profile)

                // 1) 注册动态广播，接收来自模块的定时发送指令
                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        if (intent.action != IpcContract.ACTION_EXECUTE_UI_SEND) return
                        if (intent.getStringExtra(IpcContract.EXTRA_TOKEN) != IpcContract.SHARED_TOKEN) return
                        val json = intent.getStringExtra(IpcContract.EXTRA_PAYLOAD_JSON) ?: return
                        val payload = runCatching {
                            gson.fromJson(json, DispatchTaskPayload::class.java)
                        }.getOrNull() ?: return
                        runner.enqueueTask(payload)
                    }
                }
                val filter = IntentFilter(IpcContract.ACTION_EXECUTE_UI_SEND)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    app.registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
                } else {
                    @Suppress("UnspecifiedRegisterReceiverFlag")
                    app.registerReceiver(receiver, filter)
                }

                // 2) 监听宿主所有 Activity 生命周期：
                //    - 若通过冷启动 Intent 携带了任务，直接入队
                //    - 每次 onActivityResumed 驱动 UI 状态机（点开好友 -> 输入文字 -> 点发送）
                app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
                    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                        extractPayloadFromIntent(activity.intent)?.let { runner.enqueueTask(it) }
                    }

                    override fun onActivityResumed(activity: Activity) {
                        extractPayloadFromIntent(activity.intent)?.let { runner.enqueueTask(it) }
                        runner.onActivityResumed(activity)
                    }

                    override fun onActivityStarted(activity: Activity) {}
                    override fun onActivityPaused(activity: Activity) {}
                    override fun onActivityStopped(activity: Activity) {}
                    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
                    override fun onActivityDestroyed(activity: Activity) {}
                })

                YLog.info(msg = "[AutoMsgSimple] Hooked $packageName UI runner successfully")
            }
        }
    }

    private fun extractPayloadFromIntent(intent: Intent?): DispatchTaskPayload? {
        if (intent == null) return null
        if (intent.getStringExtra(IpcContract.EXTRA_TOKEN) != IpcContract.SHARED_TOKEN) return null
        val json = intent.getStringExtra(IpcContract.EXTRA_PAYLOAD_JSON) ?: return null
        // 消费后清除，避免重复触发
        intent.removeExtra(IpcContract.EXTRA_PAYLOAD_JSON)
        return runCatching { gson.fromJson(json, DispatchTaskPayload::class.java) }.getOrNull()
    }
}
