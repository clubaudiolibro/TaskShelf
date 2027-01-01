@file:UseSerializers(DateSerializer::class, TimeSerializer::class, DateTimeSerializer::class)

package it.clubaudiolibro.taskshelf.core

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseSerializers
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

// Le classi sono insieme righe del database (Room) e contenuto del backup (JSON).

fun newId(): String = UUID.randomUUID().toString()

@Serializable
@Entity(tableName = "folders")
data class Folder(
    @PrimaryKey val id: String = newId(),
    val name: String,
    val position: Int = 0,
    val collapsed: Boolean = false,
)

/** DAY: divise per giorno; quelle senza data nell'ordine messo a mano. */
enum class SortMode { DAY, PRIORITY, STARRED, NAME, CREATED }

@Serializable
@Entity(tableName = "lists")
data class TaskList(
    @PrimaryKey val id: String = newId(),
    val name: String,
    /** Posizione nella tavolozza del tema: cambiando grafica cambiano anche le tinte. */
    val color: Int = 0,
    /** Nome dell'icona, vedi ListIcons nell'app. */
    val icon: String = "list",
    val folderId: String? = null,
    val position: Int = 0,
    val sort: SortMode = SortMode.DAY,
    /** Quanti livelli di sottoattività si vedono: 0, 1 o 2. Quelli più profondi restano salvati, nascosti. */
    @ColumnInfo(defaultValue = "1") val stepLevels: Int = 1,
) {
    companion object { const val MAX_STEP_LEVELS = 2 }
}

enum class Priority { NONE, LOW, MEDIUM, HIGH }

@Serializable
@Entity(
    tableName = "tasks",
    foreignKeys = [ForeignKey(TaskList::class, ["id"], ["listId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("listId")],
)
data class Task(
    @PrimaryKey val id: String = newId(),
    val listId: String,
    val title: String,
    val note: String = "",
    val starred: Boolean = false,
    val priority: Priority = Priority.NONE,
    val dueDate: LocalDate? = null,
    /** Solo insieme a [dueDate]. */
    val dueTime: LocalTime? = null,
    val reminderAt: LocalDateTime? = null,
    /** Il promemoria rimandato dalla notifica; [reminderAt] resta quello scelto. */
    val snoozedUntil: LocalDateTime? = null,
    /** La notifica dell'ultimo promemoria è già comparsa. */
    val reminderShown: Boolean = false,
    val recurrence: Recurrence? = null,
    /** Il giorno in cui è stata messa ne "Il mio giorno": da domani non vale più. */
    val myDay: LocalDate? = null,
    val createdAt: Long = 0,
    val completedAt: Long? = null,
    /** La ripetizione nata completando questa: serve ad annullare. */
    val nextId: String? = null,
    val position: Int = 0,
    /** Negli elenchi mostra anche le sottoattività. */
    @ColumnInfo(defaultValue = "0") val expanded: Boolean = false,
) {
    val done: Boolean get() = completedAt != null

    /** Quando deve comparire la prossima notifica, o null. */
    val nextReminder: LocalDateTime? get() = if (done || reminderShown) null else snoozedUntil ?: reminderAt
}

@Serializable
@Entity(
    tableName = "steps",
    foreignKeys = [ForeignKey(Task::class, ["id"], ["taskId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("taskId")],
)
data class Step(
    @PrimaryKey val id: String = newId(),
    val taskId: String,
    val title: String,
    val done: Boolean = false,
    val position: Int = 0,
    /** La sottoattività che la contiene; null al primo livello. */
    val parentId: String? = null,
    /** Il nodo è aperto e mostra quelle dentro. */
    @ColumnInfo(defaultValue = "0") val expanded: Boolean = false,
)

@Serializable
@Entity(tableName = "tags")
data class Tag(@PrimaryKey val id: String = newId(), val name: String, val color: Int = 0)

@Serializable
@Entity(
    tableName = "task_tags",
    primaryKeys = ["taskId", "tagId"],
    foreignKeys = [
        ForeignKey(Task::class, ["id"], ["taskId"], onDelete = ForeignKey.CASCADE),
        ForeignKey(Tag::class, ["id"], ["tagId"], onDelete = ForeignKey.CASCADE),
    ],
    indices = [Index("tagId")],
)
data class TaskTag(val taskId: String, val tagId: String)

enum class ThemeMode { AUTO, LIGHT, DARK }

@Serializable
@Entity(tableName = "settings")
data class Settings(
    @PrimaryKey val id: Int = 0,
    val theme: ThemeMode = ThemeMode.AUTO,
    /** Dove finiscono le attività aggiunte da "Il mio giorno" e simili. */
    val defaultListId: String? = null,
    /** Il calendario creato su Google: nel backup, così dopo un ripristino si riusa lo stesso. */
    val calendarId: String? = null,
    /** Ordine scelto nelle viste che non sono liste. */
    val viewSort: Map<String, SortMode> = emptyMap(),
)

/** Tutto il contenuto dell'app. */
@Serializable
data class Dataset(
    val folders: List<Folder> = emptyList(),
    val lists: List<TaskList> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val steps: List<Step> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val taskTags: List<TaskTag> = emptyList(),
    val settings: Settings = Settings(),
) {
    fun list(id: String?): TaskList? = lists.find { it.id == id }
    fun task(id: String?): Task? = tasks.find { it.id == id }

    /** Quanti livelli di sottoattività ha l'attività, secondo la sua lista. */
    fun stepLevels(taskId: String): Int = list(task(taskId)?.listId)?.stepLevels?.coerceIn(0, TaskList.MAX_STEP_LEVELS) ?: 1

    /** Le sottoattività che si vedono, ognuna seguita da quelle che contiene. */
    fun stepsOf(taskId: String): List<Step> {
        val all = stepsByTask[taskId] ?: return emptyList()
        val levels = stepLevels(taskId)
        if (levels == 0) return emptyList()
        val inside = all.groupBy { it.parentId }
        return inside[null].orEmpty().flatMap { if (levels > 1) listOf(it) + inside[it.id].orEmpty() else listOf(it) }
    }

    /** Anche quelle nascoste dal numero di livelli della lista. */
    fun allStepsOf(taskId: String): List<Step> = stepsByTask[taskId].orEmpty()
    fun tagsOf(taskId: String): List<Tag> = tagsByTask[taskId].orEmpty()

    private val stepsByTask by lazy { steps.sortedBy { it.position }.groupBy { it.taskId } }
    private val tagsByTask by lazy {
        val byId = tags.associateBy { it.id }
        taskTags.groupBy({ it.taskId }, { byId[it.tagId] }).mapValues { (_, v) -> v.filterNotNull().sortedBy { it.name.lowercase() } }
    }

    /** La lista per le attività nuove quando la vista non ne indica una. */
    val defaultList: TaskList? get() = list(settings.defaultListId) ?: lists.minByOrNull { it.position }
}

object DateSerializer : KSerializer<LocalDate> {
    override val descriptor = PrimitiveSerialDescriptor("Date", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDate) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDate = LocalDate.parse(decoder.decodeString())
}

object TimeSerializer : KSerializer<LocalTime> {
    override val descriptor = PrimitiveSerialDescriptor("Time", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalTime) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalTime = LocalTime.parse(decoder.decodeString())
}

object DateTimeSerializer : KSerializer<LocalDateTime> {
    override val descriptor = PrimitiveSerialDescriptor("DateTime", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: LocalDateTime) = encoder.encodeString(value.toString())
    override fun deserialize(decoder: Decoder): LocalDateTime = LocalDateTime.parse(decoder.decodeString())
}
