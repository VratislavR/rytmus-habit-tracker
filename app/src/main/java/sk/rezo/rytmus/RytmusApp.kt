package sk.rezo.rytmus

import android.app.Application
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import androidx.room.Room
import sk.rezo.rytmus.data.HabitRepository
import sk.rezo.rytmus.data.RytmusDatabase
import sk.rezo.rytmus.reminders.Notifications
import sk.rezo.rytmus.reminders.ReminderScheduler

/** Jednoduchý ručný DI kontajner – pre jeden modul stačí, Hilt by bol navyše. */
class RytmusApp : Application() {
    private val database by lazy {
        Room.databaseBuilder(this, RytmusDatabase::class.java, "rytmus.db")
            .addMigrations(RytmusDatabase.MIGRATION_1_2, RytmusDatabase.MIGRATION_2_3)
            .build()
    }
    val reminders by lazy { ReminderScheduler(this) }
    val repository by lazy { HabitRepository(database.dao(), reminders) }

    override fun onCreate() {
        super.onCreate()
        Notifications.createChannel(this)
    }
}

val CreationExtras.app get() = this[APPLICATION_KEY] as RytmusApp
