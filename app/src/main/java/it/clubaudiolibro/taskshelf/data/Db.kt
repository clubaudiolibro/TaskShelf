package it.clubaudiolibro.taskshelf.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.Upsert
import it.clubaudiolibro.taskshelf.core.Folder
import it.clubaudiolibro.taskshelf.core.Recurrence
import it.clubaudiolibro.taskshelf.core.Settings
import it.clubaudiolibro.taskshelf.core.SortMode
import it.clubaudiolibro.taskshelf.core.Step
import it.clubaudiolibro.taskshelf.core.Tag
import it.clubaudiolibro.taskshelf.core.Task
import it.clubaudiolibro.taskshelf.core.TaskList
import it.clubaudiolibro.taskshelf.core.TaskTag
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import kotlinx.serialization.json.Json

class Converters {
    @TypeConverter fun date(v: LocalDate?): String? = v?.toString()
    @TypeConverter fun toDate(v: String?): LocalDate? = v?.let(LocalDate::parse)
    @TypeConverter fun time(v: LocalTime?): String? = v?.toString()
    @TypeConverter fun toTime(v: String?): LocalTime? = v?.let(LocalTime::parse)
    @TypeConverter fun dateTime(v: LocalDateTime?): String? = v?.toString()
    @TypeConverter fun toDateTime(v: String?): LocalDateTime? = v?.let(LocalDateTime::parse)
    @TypeConverter fun recurrence(v: Recurrence?): String? = v?.let { Json.encodeToString(Recurrence.serializer(), it) }
    @TypeConverter fun toRecurrence(v: String?): Recurrence? = v?.let { Json.decodeFromString(Recurrence.serializer(), it) }
    @TypeConverter fun sorts(v: Map<String, SortMode>): String = v.entries.joinToString("\n") { "${it.key}=${it.value.name}" }
    @TypeConverter fun toSorts(v: String): Map<String, SortMode> =
        v.lines().filter { '=' in it }.associate { it.substringBeforeLast('=') to SortMode.valueOf(it.substringAfterLast('=')) }
}

@Dao
interface ShelfDao {
    @Query("SELECT * FROM folders ORDER BY position") suspend fun folders(): List<Folder>
    @Query("SELECT * FROM lists ORDER BY position") suspend fun lists(): List<TaskList>
    @Query("SELECT * FROM tasks") suspend fun tasks(): List<Task>
    @Query("SELECT * FROM steps ORDER BY position") suspend fun steps(): List<Step>
    @Query("SELECT * FROM tags ORDER BY name COLLATE NOCASE") suspend fun tags(): List<Tag>
    @Query("SELECT * FROM task_tags") suspend fun taskTags(): List<TaskTag>
    @Query("SELECT * FROM settings LIMIT 1") suspend fun settings(): Settings?
    @Query("SELECT * FROM tasks WHERE id = :id") suspend fun task(id: String): Task?

    @Upsert suspend fun putFolders(v: List<Folder>)
    @Upsert suspend fun putLists(v: List<TaskList>)
    @Upsert suspend fun putTasks(v: List<Task>)
    @Upsert suspend fun putSteps(v: List<Step>)
    @Upsert suspend fun putTags(v: List<Tag>)
    @Upsert suspend fun putTaskTags(v: List<TaskTag>)
    @Upsert suspend fun putSettings(v: Settings)

    @Query("DELETE FROM folders WHERE id = :id") suspend fun deleteFolder(id: String)
    @Query("DELETE FROM lists WHERE id = :id") suspend fun deleteList(id: String)
    @Query("DELETE FROM tasks WHERE id = :id") suspend fun deleteTask(id: String)
    @Query("DELETE FROM steps WHERE id = :id OR parentId = :id") suspend fun deleteStep(id: String)
    @Query("DELETE FROM tags WHERE id = :id") suspend fun deleteTag(id: String)
    @Query("DELETE FROM task_tags WHERE taskId = :taskId AND tagId = :tagId") suspend fun deleteTaskTag(taskId: String, tagId: String)
    @Query("DELETE FROM folders") suspend fun clearFolders()
    @Query("DELETE FROM lists") suspend fun clearLists()
    @Query("DELETE FROM tags") suspend fun clearTags()
}

@Database(
    entities = [Folder::class, TaskList::class, Task::class, Step::class, Tag::class, TaskTag::class, Settings::class],
    version = 2,
    // 2: sottoattività dentro le sottoattività e numero di livelli per lista
    autoMigrations = [AutoMigration(1, 2)],
)
@TypeConverters(Converters::class)
abstract class ShelfDatabase : RoomDatabase() {
    abstract fun dao(): ShelfDao

    companion object {
        fun open(context: Context, name: String = "taskshelf.db"): ShelfDatabase =
            Room.databaseBuilder(context, ShelfDatabase::class.java, name).build()
    }
}
