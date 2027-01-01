package it.clubaudiolibro.taskshelf.core

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class BackupFile(val app: String, val formatVersion: Int, val createdAt: Long, val data: Dataset)

class BackupException(message: String) : Exception(message)

object Backup {
    const val FORMAT_VERSION = 1
    private const val APP = "TaskShelf"

    private val json = Json {
        prettyPrint = true
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    fun encode(data: Dataset, createdAt: Long): String =
        json.encodeToString(BackupFile.serializer(), BackupFile(APP, FORMAT_VERSION, createdAt, data))

    /** Legge e controlla una copia per intero prima che i dati attuali vengano toccati. */
    fun decode(text: String): Dataset {
        val file = try {
            json.decodeFromString(BackupFile.serializer(), text.removePrefix("\uFEFF"))
        } catch (_: Exception) {
            throw BackupException("Il file non è un backup di TaskShelf o è rovinato")
        }
        if (file.app != APP) throw BackupException("Il file non è un backup di TaskShelf")
        if (file.formatVersion > FORMAT_VERSION) {
            throw BackupException("Il backup viene da una versione più nuova: aggiorna l'app")
        }
        validate(file.data)
        return file.data
    }

    private fun validate(data: Dataset) {
        fun check(ok: Boolean) {
            if (!ok) throw BackupException("Il backup è incompleto o rovinato")
        }
        fun ids(all: List<String>): Set<String> = all.toSet().also { check(it.size == all.size) }
        val folders = ids(data.folders.map { it.id })
        val lists = ids(data.lists.map { it.id })
        val tasks = ids(data.tasks.map { it.id })
        val tags = ids(data.tags.map { it.id })
        ids(data.steps.map { it.id })
        check(data.lists.all { it.folderId == null || it.folderId in folders })
        check(data.tasks.all { it.listId in lists })
        check(data.steps.all { it.taskId in tasks })
        // una sottoattività sta solo dentro una di primo livello della stessa attività
        val top = data.steps.filter { it.parentId == null }.associate { it.id to it.taskId }
        check(data.steps.all { it.parentId == null || top[it.parentId] == it.taskId })
        check(data.taskTags.all { it.taskId in tasks && it.tagId in tags })
        check(data.taskTags.toSet().size == data.taskTags.size)
    }
}
