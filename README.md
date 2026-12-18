# AutoMsgSimple v1.2.0（LSPosed + KSU 协同定时发消息模块）

## 修复与合并内容（v1.1 + v1.2）
1. **修复切出软件后无法打开目标 App**：改用 Root (`su -c "am start"`) 绕过 Android 10+ 后台启动限制（BAL），无论停留在桌面还是其他应用都能准点拉起目标 App。
2. **修复主列表读不到好友/群聊名、必须手动点进聊天框**：重写 View 文本识别引擎，同时支持标准 `TextView`、微信 `NoMeasuredTextView`（反射 `getText()`）、`contentDescription` 与 `AccessibilityNodeInfo`，并在点击列表项时优先调用 `ListView.performItemClick` + 模拟触摸点击。
3. **新增 KernelSU 伴生守护模块 (`AutoMsgSimple_KSU_Daemon.zip`)**：开机常驻 Root 守护进程读取 `/data/adb/automsg/tasks.tsv`，即使「定时发消息」本体 App 被系统杀后台也能准点触发。
4. **合并全部 v1.1 功能**：下拉选择 / 手动输入双时间模式（移除原生弹窗）、自定义星期多选替换每周、支持主应用 + 最多 5 个分身、任务卡片新增「立即测试」按钮。
