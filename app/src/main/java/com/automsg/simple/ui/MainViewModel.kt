package com.automsg.simple.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.automsg.simple.App
import com.automsg.simple.data.LogEntity
import com.automsg.simple.data.TaskEntity
import com.automsg.simple.scheduler.RootShellHelper
import com.automsg.simple.scheduler.ScheduleTriggerReceiver
import com.automsg.simple.scheduler.TaskAlarmScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val taskDao = App.instance.db.taskDao()
    private val logDao = App.instance.db.logDao()

    val tasks: StateFlow<List<TaskEntity>> = taskDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val logs: StateFlow<List<LogEntity>> = logDao.observeRecent()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _rootGranted = MutableStateFlow<Boolean?>(null)
    val rootGranted: StateFlow<Boolean?> = _rootGranted

    init {
        refreshRootStatus()
    }

    fun refreshRootStatus() {
        viewModelScope.launch(Dispatchers.IO) {
            _rootGranted.value = RootShellHelper.testRootAvailable()
        }
    }

    fun saveTask(task: TaskEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            val id = if (task.id == 0L) taskDao.insert(task) else {
                taskDao.update(task)
                task.id
            }
            val saved = task.copy(id = id)
            if (saved.enabled) {
                TaskAlarmScheduler.schedule(getApplication(), saved)
            } else {
                TaskAlarmScheduler.cancel(getApplication(), saved.id)
            }
            RootShellHelper.syncTasksForKsuDaemon(taskDao.getEnabled())
        }
    }

    fun toggleTask(task: TaskEntity, enabled: Boolean) = saveTask(task.copy(enabled = enabled))

    fun deleteTask(task: TaskEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            TaskAlarmScheduler.cancel(getApplication(), task.id)
            taskDao.delete(task)
            RootShellHelper.syncTasksForKsuDaemon(taskDao.getEnabled())
        }
    }

    fun testSendNow(task: TaskEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            ScheduleTriggerReceiver.dispatchTaskNow(getApplication(), task)
        }
    }

    fun clearLogs() {
        viewModelScope.launch(Dispatchers.IO) { logDao.clear() }
    }
}
