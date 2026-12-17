package com.automsg.simple.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Update
import com.automsg.simple.model.RepeatMode
import com.automsg.simple.model.RunMode
import com.automsg.simple.model.TargetApp
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "tasks")
data class TaskEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val targetApp: TargetApp,
    val targetNames: List<String>, // 一个或多个好友备注名/昵称/群聊名称
    val messageText: String,       // 要发送的文字或表情字符
    val triggerTimeMillis: Long,
    val repeatMode: RepeatMode = RepeatMode.ONCE,
    val runMode: RunMode = RunMode.FOREGROUND,
    val enabled: Boolean = true
)

@Entity(tableName = "logs")
data class LogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val taskId: Long,
    val targetApp: TargetApp,
    val targetName: String,
    val runMode: RunMode,
    val success: Boolean,
    val detail: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

class DbConverters {
    private val gson = Gson()

    @TypeConverter fun fromApp(v: TargetApp) = v.name
    @TypeConverter fun toApp(v: String) = TargetApp.valueOf(v)

    @TypeConverter fun fromRepeat(v: RepeatMode) = v.name
    @TypeConverter fun toRepeat(v: String) = RepeatMode.valueOf(v)

    @TypeConverter fun fromRunMode(v: RunMode) = v.name
    @TypeConverter fun toRunMode(v: String) = RunMode.valueOf(v)

    @TypeConverter fun fromStringList(list: List<String>): String = gson.toJson(list)
    @TypeConverter fun toStringList(json: String): List<String> {
        val type = object : TypeToken<List<String>>() {}.type
        return runCatching { gson.fromJson<List<String>>(json, type) }.getOrNull().orEmpty()
    }
}

@Dao
interface TaskDao {
    @Query("SELECT * FROM tasks ORDER BY enabled DESC, triggerTimeMillis ASC")
    fun observeAll(): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE enabled = 1")
    suspend fun getEnabled(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TaskEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TaskEntity): Long

    @Update
    suspend fun update(task: TaskEntity)

    @Delete
    suspend fun delete(task: TaskEntity)
}

@Dao
interface LogDao {
    @Query("SELECT * FROM logs ORDER BY timestampMillis DESC LIMIT 100")
    fun observeRecent(): Flow<List<LogEntity>>

    @Insert
    suspend fun insert(log: LogEntity)

    @Query("DELETE FROM logs")
    suspend fun clear()
}

@Database(entities = [TaskEntity::class, LogEntity::class], version = 1, exportSchema = false)
@TypeConverters(DbConverters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun taskDao(): TaskDao
    abstract fun logDao(): LogDao

    companion object {
        @Volatile private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "auto_msg_simple.db"
                ).build().also { INSTANCE = it }
            }
    }
}
