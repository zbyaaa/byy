package com.automsg.simple.ui

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.automsg.simple.data.TaskEntity
import com.automsg.simple.model.CloneDefaults
import com.automsg.simple.model.RepeatMode
import com.automsg.simple.model.RunMode
import com.automsg.simple.model.TargetApp
import com.automsg.simple.model.TimeInputMode
import com.automsg.simple.model.WeekdayUtil
import com.automsg.simple.scheduler.TaskAlarmScheduler
import com.highcapable.yukihookapi.YukiHookAPI
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MaterialTheme {
                AutoMsgSimpleApp()
            }
        }
    }
}

@Composable
private fun AutoMsgSimpleApp(vm: MainViewModel = viewModel()) {
    val tasks by vm.tasks.collectAsState()
    val logs by vm.logs.collectAsState()
    val rootGranted by vm.rootGranted.collectAsState()

    var tab by remember { mutableIntStateOf(0) }
    var showEditor by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<TaskEntity?>(null) }
    val active = remember { YukiHookAPI.Status.isXposedModuleActive }

    if (showEditor) {
        TaskEditor(
            initial = editing,
            onBack = {
                showEditor = false
                editing = null
            },
            onSave = {
                vm.saveTask(it)
                showEditor = false
                editing = null
            }
        )
        return
    }

    Scaffold(
        bottomBar = {
            NavigationBar {
                NavigationBarItem(
                    selected = tab == 0,
                    onClick = { tab = 0 },
                    icon = { Icon(Icons.Default.Schedule, null) },
                    label = { Text("定时任务") }
                )
                NavigationBarItem(
                    selected = tab == 1,
                    onClick = { tab = 1 },
                    icon = { Icon(Icons.Default.History, null) },
                    label = { Text("发送记录") }
                )
            }
        },
        floatingActionButton = {
            if (tab == 0) {
                FloatingActionButton(onClick = {
                    editing = null
                    showEditor = true
                }) {
                    Icon(Icons.Default.Add, contentDescription = "新建任务")
                }
            }
        }
    ) { padding ->
        val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

        if (tab == 0) {
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    Text("定时发消息 v1.2.1", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (active && rootGranted == true) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { vm.refreshRootStatus() }
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(if (active) Icons.Default.CheckCircle else Icons.Default.Warning, null)
                                Text(
                                    text = if (active) "LSPosed 模块已激活" else "LSPosed 模块未激活（请启用并重启目标 App）",
                                    fontWeight = FontWeight.SemiBold,
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                            Text(
                                text = when (rootGranted) {
                                    true -> "Root 权限已获取（支持任意界面及后台唤醒，点击可刷新）"
                                    false -> "未获取 Root 权限！请在 KernelSU / Magisk 中授予本应用超级用户权限，否则切出本软件后无法拉起目标 App（点击重试）"
                                    null -> "正在检测 Root 权限..."
                                },
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                if (tasks.isEmpty()) {
                    item {
                        Text(
                            text = "暂无任务，点击右下角 + 新建定时消息。",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 16.dp)
                        )
                    }
                }

                items(tasks, key = { it.id }) { task ->
                    val repeatLabel = when (task.repeatMode) {
                        RepeatMode.ONCE -> "仅一次"
                        RepeatMode.DAILY -> "每天"
                        RepeatMode.CUSTOM_DAYS -> "自定义 (${WeekdayUtil.formatDays(task.customDays)})"
                    }
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                editing = task
                                showEditor = true
                            }
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "${task.targetApp.displayName} (${CloneDefaults.label(task.cloneIndex)}) → ${task.targetNames.joinToString("、")}",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "下次: ${fmt.format(Date(task.triggerTimeMillis))} · $repeatLabel",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Switch(checked = task.enabled, onCheckedChange = { vm.toggleTask(task, it) })
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AssistChip(onClick = {}, label = { Text(task.runMode.displayName) })
                                AssistChip(onClick = {}, label = { Text("${task.targetNames.size} 个好友/群") })
                            }
                            Text(
                                text = task.messageText,
                                maxLines = 2,
                                style = MaterialTheme.typography.bodyMedium,
                                modifier = Modifier.padding(top = 6.dp)
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.End,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(onClick = { vm.testSendNow(task) }) {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Text("立即测试")
                                }
                                IconButton(onClick = { vm.deleteTask(task) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "删除")
                                }
                            }
                        }
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("发送记录", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        if (logs.isNotEmpty()) TextButton(onClick = { vm.clearLogs() }) { Text("清空") }
                    }
                }
                items(logs, key = { it.id }) { log ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = "${if (log.success) "✅" else "❌"} ${log.targetApp.displayName} · ${log.targetName} (${log.runMode.displayName})",
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(text = log.detail, style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = fmt.format(Date(log.timestampMillis)),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TaskEditor(
    initial: TaskEntity?,
    onBack: () -> Unit,
    onSave: (TaskEntity) -> Unit
) {
    val initCal = remember(initial) {
        Calendar.getInstance().apply {
            timeInMillis = initial?.triggerTimeMillis ?: (System.currentTimeMillis() + 5 * 60 * 1000L)
        }
    }

    var selectedApp by remember { mutableStateOf(initial?.targetApp ?: TargetApp.WECHAT) }
    var cloneIndex by remember { mutableIntStateOf(initial?.cloneIndex ?: 0) }
    var cloneUserIdText by remember {
        mutableStateOf(
            (initial?.cloneUserId ?: CloneDefaults.defaultUserId(initial?.cloneIndex ?: 0)).toString()
        )
    }
    var clonePkgOverride by remember { mutableStateOf(initial?.clonePackageOverride.orEmpty()) }

    var runMode by remember { mutableStateOf(initial?.runMode ?: RunMode.FOREGROUND) }
    var repeatMode by remember { mutableStateOf(initial?.repeatMode ?: RepeatMode.ONCE) }
    var timeInputMode by remember { mutableStateOf(TimeInputMode.DROPDOWN) }

    var year by remember { mutableIntStateOf(initCal.get(Calendar.YEAR)) }
    var month by remember { mutableIntStateOf(initCal.get(Calendar.MONTH) + 1) }
    var day by remember { mutableIntStateOf(initCal.get(Calendar.DAY_OF_MONTH)) }
    var hour by remember { mutableIntStateOf(initial?.hour ?: initCal.get(Calendar.HOUR_OF_DAY)) }
    var minute by remember { mutableIntStateOf(initial?.minute ?: initCal.get(Calendar.MINUTE)) }

    var manualYear by remember { mutableStateOf(year.toString()) }
    var manualMonth by remember { mutableStateOf(month.toString().padStart(2, '0')) }
    var manualDay by remember { mutableStateOf(day.toString().padStart(2, '0')) }
    var manualHour by remember { mutableStateOf(hour.toString().padStart(2, '0')) }
    var manualMinute by remember { mutableStateOf(minute.toString().padStart(2, '0')) }

    val selectedWeekdays = remember {
        mutableStateListOf<Int>().apply {
            val saved = initial?.customDays.orEmpty()
            if (saved.isNotEmpty()) addAll(saved) else addAll(listOf(1, 2, 3, 4, 5))
        }
    }

    var messageText by remember { mutableStateOf(initial?.messageText.orEmpty()) }
    val targets = remember {
        mutableStateListOf<String>().apply { initial?.targetNames?.let { addAll(it) } }
    }
    var targetInput by remember { mutableStateOf("") }

    val effectiveYear = if (timeInputMode == TimeInputMode.MANUAL) manualYear.toIntOrNull()?.coerceIn(2024, 2099) ?: year else year
    val effectiveMonth = if (timeInputMode == TimeInputMode.MANUAL) manualMonth.toIntOrNull()?.coerceIn(1, 12) ?: month else month
    val effectiveDay = if (timeInputMode == TimeInputMode.MANUAL) manualDay.toIntOrNull()?.coerceIn(1, 31) ?: day else day
    val effectiveHour = if (timeInputMode == TimeInputMode.MANUAL) manualHour.toIntOrNull()?.coerceIn(0, 23) ?: hour else hour
    val effectiveMinute = if (timeInputMode == TimeInputMode.MANUAL) manualMinute.toIntOrNull()?.coerceIn(0, 59) ?: minute else minute

    val previewTriggerMillis = TaskAlarmScheduler.computeNextTriggerTime(
        repeatMode = repeatMode,
        year = effectiveYear,
        month = effectiveMonth,
        day = effectiveDay,
        hour = effectiveHour,
        minute = effectiveMinute,
        customDays = selectedWeekdays.toList()
    )
    val previewFmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm (EEE)", Locale.getDefault()) }

    val canSave = targets.isNotEmpty() &&
        messageText.isNotBlank() &&
        (repeatMode != RepeatMode.CUSTOM_DAYS || selectedWeekdays.isNotEmpty())

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(if (initial == null) "新建定时消息" else "编辑定时消息") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("1. 选择目标应用", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TargetApp.entries.forEach { app ->
                    FilterChip(
                        selected = selectedApp == app,
                        onClick = { selectedApp = app },
                        label = { Text(app.displayName) }
                    )
                }
            }

            Text("2. 选择主应用或分身（最多 5 个分身）", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                (0..CloneDefaults.MAX_CLONES).forEach { idx ->
                    FilterChip(
                        selected = cloneIndex == idx,
                        onClick = {
                            cloneIndex = idx
                            cloneUserIdText = CloneDefaults.defaultUserId(idx).toString()
                        },
                        label = { Text(CloneDefaults.label(idx)) }
                    )
                }
            }
            if (cloneIndex > 0) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cloneUserIdText,
                        onValueChange = { cloneUserIdText = it.filter(Char::isDigit) },
                        label = { Text("分身用户ID (如999)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = clonePkgOverride,
                        onValueChange = { clonePkgOverride = it },
                        label = { Text("改包名分身包名(可选)") },
                        modifier = Modifier.weight(1.2f),
                        singleLine = true
                    )
                }
            }

            Text("3. 添加好友或群聊名称（与聊天列表显示一致）", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = targetInput,
                    onValueChange = { targetInput = it },
                    label = { Text("输入好友备注或群聊名") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedButton(onClick = {
                    val name = targetInput.trim()
                    if (name.isNotBlank() && name !in targets) {
                        targets.add(name)
                        targetInput = ""
                    }
                }) { Text("添加") }
            }
            if (targets.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    targets.forEach { name ->
                        InputChip(
                            selected = true,
                            onClick = { targets.remove(name) },
                            label = { Text(name) },
                            trailingIcon = { Icon(Icons.Default.Close, contentDescription = "移除") }
                        )
                    }
                }
            }

            Text("4. 要发送的文字内容", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = messageText,
                onValueChange = { messageText = it },
                label = { Text("支持文字、Emoji 表情及平台表情代码（如 [微笑]）") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3
            )

            Text("5. 重复频率", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RepeatMode.entries.forEach { mode ->
                    FilterChip(
                        selected = repeatMode == mode,
                        onClick = { repeatMode = mode },
                        label = { Text(mode.displayName) }
                    )
                }
            }

            if (repeatMode == RepeatMode.CUSTOM_DAYS) {
                Text("选择一周内要发送的天数（可多选）：", style = MaterialTheme.typography.labelMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    WeekdayUtil.allDays.forEach { (dayNum, label) ->
                        val picked = dayNum in selectedWeekdays
                        FilterChip(
                            selected = picked,
                            onClick = {
                                if (picked) selectedWeekdays.remove(dayNum) else selectedWeekdays.add(dayNum)
                            },
                            label = { Text(label) }
                        )
                    }
                }
            }

            Text("6. 定时时间设置", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TimeInputMode.entries.forEach { mode ->
                    FilterChip(
                        selected = timeInputMode == mode,
                        onClick = {
                            if (mode == TimeInputMode.MANUAL) {
                                manualYear = year.toString()
                                manualMonth = month.toString().padStart(2, '0')
                                manualDay = day.toString().padStart(2, '0')
                                manualHour = hour.toString().padStart(2, '0')
                                manualMinute = minute.toString().padStart(2, '0')
                            } else {
                                year = effectiveYear
                                month = effectiveMonth
                                day = effectiveDay
                                hour = effectiveHour
                                minute = effectiveMinute
                            }
                            timeInputMode = mode
                        },
                        label = { Text(mode.displayName) }
                    )
                }
            }

            if (timeInputMode == TimeInputMode.DROPDOWN) {
                if (repeatMode == RepeatMode.ONCE) {
                    val baseYear = remember { Calendar.getInstance().get(Calendar.YEAR) }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        NumberDropdown(
                            label = "${year}年",
                            options = (baseYear..(baseYear + 3)).toList(),
                            format = { "${it}年" },
                            onSelect = { year = it },
                            modifier = Modifier.weight(1.1f)
                        )
                        NumberDropdown(
                            label = "${month.toString().padStart(2, '0')}月",
                            options = (1..12).toList(),
                            format = { "${it.toString().padStart(2, '0')}月" },
                            onSelect = { month = it },
                            modifier = Modifier.weight(1f)
                        )
                        NumberDropdown(
                            label = "${day.toString().padStart(2, '0')}日",
                            options = (1..31).toList(),
                            format = { "${it.toString().padStart(2, '0')}日" },
                            onSelect = { day = it },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    NumberDropdown(
                        label = "${hour.toString().padStart(2, '0')} 时",
                        options = (0..23).toList(),
                        format = { "${it.toString().padStart(2, '0')} 时" },
                        onSelect = { hour = it },
                        modifier = Modifier.weight(1f)
                    )
                    NumberDropdown(
                        label = "${minute.toString().padStart(2, '0')} 分",
                        options = (0..59).toList(),
                        format = { "${it.toString().padStart(2, '0')} 分" },
                        onSelect = { minute = it },
                        modifier = Modifier.weight(1f)
                    )
                }
            } else {
                if (repeatMode == RepeatMode.ONCE) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = manualYear,
                            onValueChange = { manualYear = it.filter(Char::isDigit).take(4) },
                            label = { Text("年") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1.2f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = manualMonth,
                            onValueChange = { manualMonth = it.filter(Char::isDigit).take(2) },
                            label = { Text("月(1-12)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                        OutlinedTextField(
                            value = manualDay,
                            onValueChange = { manualDay = it.filter(Char::isDigit).take(2) },
                            label = { Text("日(1-31)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = manualHour,
                        onValueChange = { manualHour = it.filter(Char::isDigit).take(2) },
                        label = { Text("时 (00-23)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = manualMinute,
                        onValueChange = { manualMinute = it.filter(Char::isDigit).take(2) },
                        label = { Text("分 (00-59)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                }
            }

            Text(
                text = "预计下次触发：${previewFmt.format(Date(previewTriggerMillis))}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary
            )

            Text("7. 运行模式", style = MaterialTheme.typography.titleSmall)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RunMode.entries.forEach { mode ->
                    FilterChip(
                        selected = runMode == mode,
                        onClick = { runMode = mode },
                        label = { Text(mode.displayName) }
                    )
                }
            }
            Text(
                text = runMode.desc,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Button(
                onClick = {
                    val triggerMillis = TaskAlarmScheduler.computeNextTriggerTime(
                        repeatMode = repeatMode,
                        year = effectiveYear,
                        month = effectiveMonth,
                        day = effectiveDay,
                        hour = effectiveHour,
                        minute = effectiveMinute,
                        customDays = selectedWeekdays.toList()
                    )
                    onSave(
                        TaskEntity(
                            id = initial?.id ?: 0L,
                            targetApp = selectedApp,
                            targetNames = targets.toList(),
                            messageText = messageText,
                            triggerTimeMillis = triggerMillis,
                            hour = effectiveHour,
                            minute = effectiveMinute,
                            repeatMode = repeatMode,
                            customDays = selectedWeekdays.sorted(),
                            runMode = runMode,
                            cloneIndex = cloneIndex,
                            cloneUserId = if (cloneIndex == 0) 0 else (cloneUserIdText.toIntOrNull() ?: CloneDefaults.defaultUserId(cloneIndex)),
                            clonePackageOverride = if (cloneIndex == 0) "" else clonePkgOverride.trim(),
                            enabled = true
                        )
                    )
                },
                enabled = canSave,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("保存并启用")
            }
        }
    }
}

@Composable
private fun NumberDropdown(
    label: String,
    options: List<Int>,
    format: (Int) -> String,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    var expanded by remember { mutableStateOf(false) }
    Box(modifier = modifier) {
        OutlinedButton(
            onClick = { expanded = true },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(label, maxLines = 1)
            Icon(Icons.Default.ArrowDropDown, contentDescription = null)
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.heightIn(max = 280.dp)
        ) {
            options.forEach { value ->
                DropdownMenuItem(
                    text = { Text(format(value)) },
                    onClick = {
                        onSelect(value)
                        expanded = false
                    }
                )
            }
        }
    }
}
