package com.automsg.simple.ui

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.automsg.simple.data.TaskEntity
import com.automsg.simple.model.RepeatMode
import com.automsg.simple.model.RunMode
import com.automsg.simple.model.TargetApp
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
                    Text("定时发消息", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = if (active) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(if (active) Icons.Default.CheckCircle else Icons.Default.Warning, null)
                            Text(
                                text = if (active) "LSPosed 模块已激活，请确认已勾选目标应用作用域"
                                else "LSPosed 模块未激活，请前往 LSPosed 启用并重启目标 App",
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
                                        text = "${task.targetApp.displayName} → ${task.targetNames.joinToString("、")}",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = "${fmt.format(Date(task.triggerTimeMillis))} · ${task.repeatMode.displayName}",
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
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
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
    val context = LocalContext.current
    var selectedApp by remember { mutableStateOf(initial?.targetApp ?: TargetApp.WECHAT) }
    var runMode by remember { mutableStateOf(initial?.runMode ?: RunMode.FOREGROUND) }
    var repeatMode by remember { mutableStateOf(initial?.repeatMode ?: RepeatMode.ONCE) }
    var messageText by remember { mutableStateOf(initial?.messageText.orEmpty()) }
    var triggerMillis by remember {
        mutableLongStateOf(initial?.triggerTimeMillis ?: (System.currentTimeMillis() + 5 * 60 * 1000L))
    }
    val targets = remember {
        mutableStateListOf<String>().apply { initial?.targetNames?.let { addAll(it) } }
    }
    var targetInput by remember { mutableStateOf("") }
    val fmt = remember { SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()) }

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

            Text("2. 添加好友或群聊名称（与聊天列表显示一致）", style = MaterialTheme.typography.titleSmall)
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

            Text("3. 要发送的文字内容", style = MaterialTheme.typography.titleSmall)
            OutlinedTextField(
                value = messageText,
                onValueChange = { messageText = it },
                label = { Text("支持文字、Emoji 表情及平台表情代码（如 [微笑]）") },
                modifier = Modifier.fillMaxWidth(),
                minLines = 3
            )

            Text("4. 定时时间与重复", style = MaterialTheme.typography.titleSmall)
            OutlinedButton(
                onClick = {
                    val cal = Calendar.getInstance().apply { timeInMillis = triggerMillis }
                    DatePickerDialog(
                        context,
                        { _, y, m, d ->
                            cal.set(y, m, d)
                            TimePickerDialog(
                                context,
                                { _, h, min ->
                                    cal.set(Calendar.HOUR_OF_DAY, h)
                                    cal.set(Calendar.MINUTE, min)
                                    cal.set(Calendar.SECOND, 0)
                                    triggerMillis = cal.timeInMillis
                                },
                                cal.get(Calendar.HOUR_OF_DAY),
                                cal.get(Calendar.MINUTE),
                                true
                            ).show()
                        },
                        cal.get(Calendar.YEAR),
                        cal.get(Calendar.MONTH),
                        cal.get(Calendar.DAY_OF_MONTH)
                    ).show()
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("触发时间：${fmt.format(Date(triggerMillis))}（点击修改）")
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RepeatMode.entries.forEach { mode ->
                    FilterChip(
                        selected = repeatMode == mode,
                        onClick = { repeatMode = mode },
                        label = { Text(mode.displayName) }
                    )
                }
            }

            Text("5. 运行模式", style = MaterialTheme.typography.titleSmall)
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
                    onSave(
                        TaskEntity(
                            id = initial?.id ?: 0L,
                            targetApp = selectedApp,
                            targetNames = targets.toList(),
                            messageText = messageText,
                            triggerTimeMillis = triggerMillis,
                            repeatMode = repeatMode,
                            runMode = runMode,
                            enabled = true
                        )
                    )
                },
                enabled = targets.isNotEmpty() && messageText.isNotBlank(),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("保存并启用")
            }
        }
    }
}
