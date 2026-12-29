package it.clubaudiolibro.taskshelf.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import androidx.core.app.NotificationCompat
import it.clubaudiolibro.taskshelf.MainActivity
import it.clubaudiolibro.taskshelf.R
import it.clubaudiolibro.taskshelf.core.Format
import it.clubaudiolibro.taskshelf.core.Task
import it.clubaudiolibro.taskshelf.data.Effects
import it.clubaudiolibro.taskshelf.data.Store
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Una sola sveglia alla volta, per il promemoria più vicino: quando suona si mostrano
 * quelli arrivati e si imposta la successiva. Un'altra, a mezzanotte, cambia giorno ai widget.
 */
object Reminders {
    private const val CHANNEL = "promemoria"
    private const val NOTIFICATION = 1
    private val mutex = Mutex()

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Promemoria", NotificationManager.IMPORTANCE_HIGH)
        channel.description = "Gli avvisi delle attività all'ora scelta"
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun allowed(context: Context): Boolean =
        context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    suspend fun refresh(context: Context) = mutex.withLock {
        val store = Store.get(context)
        val now = LocalDateTime.now()
        store.takeDueReminders(now).forEach { show(context, it) }
        val data = store.load()
        // via le notifiche di attività fatte, eliminate o con un promemoria nuovo
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.activeNotifications.filter { it.id == NOTIFICATION }.forEach { shown ->
            val task = data.task(shown.tag)
            if (task == null || task.done || !task.reminderShown) manager.cancel(shown.tag, NOTIFICATION)
        }
        val alarms = context.getSystemService(AlarmManager::class.java)
        val reminder = broadcast(context, ReminderReceiver.RING, null)
        val next = data.tasks.mapNotNull { it.nextReminder }.minOrNull()
        if (next == null) alarms.cancel(reminder) else setExact(alarms, next, reminder)
        alarms.set(AlarmManager.RTC, millis(LocalDate.now().plusDays(1).atStartOfDay()), broadcast(context, ReminderReceiver.MIDNIGHT, null))
    }

    // il permesso USE_EXACT_ALARM è nel manifest e Android lo concede da solo
    @SuppressLint("MissingPermission")
    private fun setExact(alarms: AlarmManager, at: LocalDateTime, intent: PendingIntent) {
        if (alarms.canScheduleExactAlarms()) alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(at), intent)
        else alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis(at), intent)
    }

    private fun millis(at: LocalDateTime) = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    private fun broadcast(context: Context, action: String, taskId: String?): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).setAction(action)
        // l'indirizzo rende diverso l'intento di ogni attività
        if (taskId != null) intent.data = Uri.parse("taskshelf://attivita/$taskId")
        return PendingIntent.getBroadcast(context, 0, intent, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    @SuppressLint("MissingPermission")
    private fun show(context: Context, task: Task) {
        if (!allowed(context)) return
        val open = PendingIntent.getActivity(
            context, 0, MainActivity.openTask(context, task.id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val detail = listOfNotNull(
            Format.due(task, LocalDate.now())?.let { "Scadenza: $it" },
            task.note.lines().firstOrNull()?.takeIf { it.isNotBlank() },
        ).joinToString(" · ")
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(task.title)
            .setContentText(detail.ifEmpty { null })
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(open)
            .setAutoCancel(true)
            .addAction(0, "Completa", broadcast(context, ReminderReceiver.COMPLETE, task.id))
            .addAction(0, "Tra 1 ora", broadcast(context, ReminderReceiver.LATER, task.id))
            .addAction(0, "Domani", broadcast(context, ReminderReceiver.TOMORROW, task.id))
            .build()
        context.getSystemService(NotificationManager::class.java).notify(task.id, NOTIFICATION, notification)
    }
}

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                handle(context.applicationContext, intent.action, intent.data?.lastPathSegment)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        const val RING = "it.clubaudiolibro.taskshelf.SUONA"
        const val MIDNIGHT = "it.clubaudiolibro.taskshelf.MEZZANOTTE"
        const val COMPLETE = "it.clubaudiolibro.taskshelf.COMPLETA"
        const val LATER = "it.clubaudiolibro.taskshelf.TRA_UN_ORA"
        const val TOMORROW = "it.clubaudiolibro.taskshelf.DOMANI"

        suspend fun handle(context: Context, action: String?, taskId: String?) {
            val store = Store.get(context)
            val now = LocalDateTime.now().withSecond(0).withNano(0)
            when (action) {
                COMPLETE -> taskId?.let { store.setDone(it, true) }
                LATER -> taskId?.let { store.snooze(it, now.plusHours(1)) }
                TOMORROW -> taskId?.let { id ->
                    // alla stessa ora del promemoria scelto
                    val time = store.load().task(id)?.reminderAt?.toLocalTime() ?: now.toLocalTime()
                    store.snooze(id, now.toLocalDate().plusDays(1).atTime(time))
                }
            }
            // anche dopo un riavvio, un aggiornamento dell'app o un cambio di ora
            Effects.run(context)
        }
    }
}
