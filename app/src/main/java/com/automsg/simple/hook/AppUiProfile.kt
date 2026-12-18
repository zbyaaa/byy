package com.automsg.simple.hook

data class AppUiProfile(
    val packageName: String,
    val sendButtonTexts: List<String>,
    val sendButtonDescHints: List<String>
) {
    companion object {
        private val defaultProfile = AppUiProfile(
            packageName = "",
            sendButtonTexts = listOf("发送", "Send"),
            sendButtonDescHints = listOf("发送", "Send")
        )

        fun forPackage(pkg: String): AppUiProfile = defaultProfile.copy(packageName = pkg)
    }
}
