# AutoMsgSimple（极简定时发消息 LSPosed 模块）

独立 APK 模块，不依赖底层混淆协议逆向、无需 DexKit，也不处理图片发送，专注于：
**在模块内设定好友/群聊名称、文字内容与定时时间 → 到点打开/唤醒目标 App → 打开指定聊天框 → 输入框键入文字 → 自动点击「发送」**。

## 支持应用
- 微信 (`com.tencent.mm`)
- QQ (`com.tencent.mobileqq`)
- 抖音 (`com.ss.android.ugc.aweme`)
- 钉钉 (`com.alibaba.android.rimet`)
- 企业微信 (`com.tencent.wework`)

## 两种运行模式（按任务独立切换）
1. **前台运行 (`FOREGROUND`)**：到点后正常拉起目标 App 至前台，自动点开指定好友/群聊的聊天框，在输入框填入文字并点击「发送」。
2. **后台静默唤醒 (`BACKGROUND_SILENT`)**：到点后通过带 `FLAG_INCLUDE_STOPPED_PACKAGES` 的定向广播与静默标记唤醒目标 App，宿主内 Hook 将界面设为极低透明度并在完成所有目标发送后立即调用 `moveTaskToBack(true)` 退回后台。

## 编译与使用
1. 用 **Android Studio (JDK 17)** 打开 `AutoMsgSimple/`，执行 `./gradlew assembleDebug` 即可编译出独立 APK。
2. 安装后在 **LSPosed 管理器** 中启用模块并勾选上述目标应用，重启目标应用生效。
3. 在系统设置中为本模块关闭电池优化并允许「精确闹钟」及「后台弹出界面」（MIUI/HyperOS、ColorOS、OriginOS 需开启，否则锁屏/后台无法拉起目标 App）。
4. 使用建议：目标好友/群聊名称请填写**与消息列表中显示完全一致的备注名或群名**（建议置顶常用联系人，以确保打开 App 后立即可见）。
