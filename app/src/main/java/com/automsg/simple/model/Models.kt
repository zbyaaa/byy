package com.automsg.simple.model

enum class TargetApp(
    val packageName: String,
    val displayName: String,
    val launcherComponent: String
) {
    WECHAT("com.tencent.mm", "微信", "com.tencent.mm/.ui.LauncherUI"),
    QQ("com.tencent.mobileqq", "QQ", "com.tencent.mobileqq/.activity.SplashActivity"),
    DOUYIN("com.ss.android.ugc.aweme", "抖音", "com.ss.android.ugc.aweme/.splash.SplashActivity"),
    DINGTALK("com.alibaba.android.rimet", "钉钉", "com.alibaba.android.rimet/.biz.LaunchHomeActivity"),
    WECOM("com.tencent.wework", "企业微信", "com.tencent.wework/.launch.LaunchSplashActivity");

    companion object {
        fun fromPackage(pkg: String): TargetApp? = entries.firstOrNull { it.packageName == pkg }
    }
}

enum class RunMode(val displayName: String, val desc: String) {
    FOREGROUND("前台运行", "通过 Root 在任意界面拉起目标 App，点开聊天框输入并点击发送"),
    BACKGROUND_SILENT("后台静默唤醒", "通过 Root 唤醒目标 App 极速完成发送并自动切回后台（需授予 Root 权限）")
}

enum class RepeatMode(val displayName: String) {
    ONCE("仅一次"),
    DAILY("每天"),
    CUSTOM_DAYS("自定义")
}

enum class TimeInputMode(val displayName: String) {
    DROPDOWN("下拉选择"),
    MANUAL("手动输入")
}

object CloneDefaults {
    const val MAX_CLONES = 5

    fun label(cloneIndex: Int): String = if (cloneIndex <= 0) "主应用" else "分身 $cloneIndex"

    fun defaultUserId(cloneIndex: Int): Int = when (cloneIndex) {
        0 -> 0
        1 -> 999
        2 -> 10
        3 -> 11
        4 -> 12
        else -> 13
    }
}

object WeekdayUtil {
    val allDays: List<Pair<Int, String>> = listOf(
        1 to "周一",
        2 to "周二",
        3 to "周三",
        4 to "周四",
        5 to "周五",
        6 to "周六",
        7 to "周日"
    )

    fun formatDays(days: List<Int>): String {
        if (days.isEmpty()) return "未选星期"
        val map = allDays.toMap()
        return days.distinct().sorted().mapNotNull { map[it] }.joinToString("、")
    }
}

data class DispatchTaskPayload(
    val taskId: Long,
    val packageName: String,
    val targetNames: List<String>,
    val messageText: String,
    val runMode: RunMode,
    val cloneIndex: Int = 0
)
