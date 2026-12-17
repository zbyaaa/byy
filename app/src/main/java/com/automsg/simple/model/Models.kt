package com.automsg.simple.model

enum class TargetApp(
    val packageName: String,
    val displayName: String
) {
    WECHAT("com.tencent.mm", "微信"),
    QQ("com.tencent.mobileqq", "QQ"),
    DOUYIN("com.ss.android.ugc.aweme", "抖音"),
    DINGTALK("com.alibaba.android.rimet", "钉钉"),
    WECOM("com.tencent.wework", "企业微信");

    companion object {
        fun fromPackage(pkg: String): TargetApp? = entries.firstOrNull { it.packageName == pkg }
    }
}

enum class RunMode(val displayName: String, val desc: String) {
    FOREGROUND("前台运行", "到点自动打开目标 App 并进入聊天框键入发送"),
    BACKGROUND_SILENT("后台静默唤醒", "到点在后台唤醒目标 App 并静默完成打开聊天框与发送")
}

enum class RepeatMode(val displayName: String) {
    ONCE("仅一次"),
    DAILY("每天"),
    WEEKLY("每周")
}

data class DispatchTaskPayload(
    val taskId: Long,
    val packageName: String,
    val targetNames: List<String>,
    val messageText: String,
    val runMode: RunMode
)
