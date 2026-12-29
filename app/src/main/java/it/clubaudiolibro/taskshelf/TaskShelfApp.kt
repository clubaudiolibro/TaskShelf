package it.clubaudiolibro.taskshelf

import android.app.Application
import it.clubaudiolibro.taskshelf.data.DriveBackup
import it.clubaudiolibro.taskshelf.data.Effects
import it.clubaudiolibro.taskshelf.reminders.Reminders
import java.util.Locale

class TaskShelfApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Locale.setDefault(Locale.ITALY)
        Reminders.createChannel(this)
        if (DriveBackup(this).enabled) DriveBackup.schedule(this)
        // la sveglia dei promemoria si reimposta anche dopo una chiusura forzata
        Effects.request(this)
    }
}
