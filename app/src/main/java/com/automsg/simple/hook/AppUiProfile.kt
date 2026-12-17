package com.automsg.simple.hook

import com.automsg.simple.model.TargetApp

/**
 * 5 个目标 App 的 UI 特征配置：
 * 不依赖易变的底层混淆协议类，只通过聊天界面常见的「发送按钮文字 / 聊天页类名关键字 / 搜索入口」
 * 在宿主 Activity 的 View 树中自动定位输入框与发送按钮。
 */
data class AppUiProfile(
    val packageName: String,
    val chatActivityHints: List<String>,
    val sendButtonTexts: List<String>,
    val sendButtonDescHints: List<String>
) {
    companion object {
        private val profiles = mapOf(
            TargetApp.WECHAT.packageName to AppUiProfile(
                packageName = TargetApp.WECHAT.packageName,
                chatActivityHints = listOf("ChattingUI", "LauncherUI"),
                sendButtonTexts = listOf("发送", "Send"),
                sendButtonDescHints = listOf("发送", "Send")
            ),
            TargetApp.QQ.packageName to AppUiProfile(
                packageName = TargetApp.QQ.packageName,
                chatActivityHints = listOf("ChatActivity", "SplashActivity", "AIO"),
                sendButtonTexts = listOf("发送", "Send"),
                sendButtonDescHints = listOf("发送", "Send")
            ),
            TargetApp.DOUYIN.packageName to AppUiProfile(
                packageName = TargetApp.DOUYIN.packageName,
                chatActivityHints = listOf("ChatRoomActivity", "ChatActivity", "IM"),
                sendButtonTexts = listOf("发送", "Send"),
                sendButtonDescHints = listOf("发送", "Send")
            ),
            TargetApp.DINGTALK.packageName to AppUiProfile(
                packageName = TargetApp.DINGTALK.packageName,
                chatActivityHints = listOf("ChatMsgActivity", "ChatActivity"),
                sendButtonTexts = listOf("发送", "Send"),
                sendButtonDescHints = listOf("发送", "Send")
            ),
            TargetApp.WECOM.packageName to AppUiProfile(
                packageName = TargetApp.WECOM.packageName,
                chatActivityHints = listOf("MessageListActivity", "ChatActivity"),
                sendButtonTexts = listOf("发送", "Send"),
                sendButtonDescHints = listOf("发送", "Send")
            )
        )

        fun forPackage(pkg: String): AppUiProfile? = profiles[pkg]
    }
}
