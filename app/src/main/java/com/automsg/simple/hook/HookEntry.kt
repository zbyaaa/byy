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
import com.highcapable.yukihookapi.hook.xposed.proxy.IYukiHookXposedInit
import java.util.concurrent.atomic.AtomicBoolean

@InjectYukiHookWithXposed
object HookEntry : IYukiHookXposedInit {

    private val initialized = AtomicBoolean(false)
    private val gson by lazy { Gson() }

    override fun onInit() = configs {
        debugLog {
            tag = "AutoMsgSimple"
            isEnable = false // 关闭常驻调试日志，降低宿主内存与 I/O 开销
        }
        isEnableHookSharedPreferences = false
    }

    override fun onHook() = encase {
        if (packageName == IpcContract.MODULE_PACKAGE) return@encase
        if (processName != packageName) return@encase

        onAppLifecycle {
            onCreate {
                if (!initialized.compareAndSet(false, true)) return@onCreate
                val app: Application = this
                val runner by lazy { UiAutomationRunner(packageName, AppUiProfile.forPackage(packageName)) }
                var hasEverQueued = false

                val receiver = object : BroadcastReceiver() {
                    override fun onReceive(context: Context, intent: Intent) {
                        if (intent.action != IpcContract.ACTION_EXECUTE_UI_SEND) return
                        if (intent.getStringExtra(IpcContract.EXTRA_TOKEN) != IpcContract.SHARED_TOKEN) return
                        val json = intent.getStringExtra(IpcContract.EXTRA_PAYLOAD_JSON) ?: return
                        val payload = runCatching {
                            gson.fromJson(json, DispatchTaskPayload::class.java)
                        }.getOrNull() ?: return
                        hasEverQueued = true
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

                app.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
                    override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                        extractPayloadFromIntent(activity.intent)?.let {
                            hasEverQueued = true
                            runner.enqueueTask(it)
                        }
                    }

                    override fun onActivityResumed(activity: Activity) {
                        val extraPayload = extractPayloadFromIntent(activity.intent)
                        if (extraPayload != null) {
                            hasEverQueued = true
                            runner.enqueueTask(extraPayload)
                        }
                        // 无待发任务时零开销直接返回
                        if (hasEverQueued) {
                            runner.onActivityResumed(activity)
                        }
                    }

                    override fun onActivityStarted(activity: Activity) {}
                    override fun onActivityPaused(activity: Activity) {}
                    override fun onActivityStopped(activity: Activity) {}
                    override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}
                    override fun onActivityDestroyed(activity: Activity) {}
                })
            }
        }
    }

    private fun extractPayloadFromIntent(intent: Intent?): DispatchTaskPayload? {
        if (intent == null || !intent.hasExtra(IpcContract.EXTRA_PAYLOAD_JSON)) return null
        if (intent.getStringExtra(IpcContract.EXTRA_TOKEN) != IpcContract.SHARED_TOKEN) return null
        val json = intent.getStringExtra(IpcContract.EXTRA_PAYLOAD_JSON) ?: return null
        intent.removeExtra(IpcContract.EXTRA_PAYLOAD_JSON)
        return runCatching { gson.fromJson(json, DispatchTaskPayload::class.java) }.getOrNull()
    }
}
