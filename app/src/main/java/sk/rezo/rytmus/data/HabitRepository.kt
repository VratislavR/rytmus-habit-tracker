package sk.rezo.rytmus.data

import sk.rezo.rytmus.reminders.ReminderScheduler
import java.time.LocalDate

class HabitRepository(private val dao: HabitDao, private val reminders: ReminderScheduler) {
    val habits = dao.habits()
    val entries = dao.entries()

    fun habit(id: Long) = dao.habit(id)
    suspend fun getHabit(id: Long) = dao.getHabit(id)

    suspend fun save(habit: Habit): Long {
        val id = if (habit.id == 0L) dao.insert(habit) else habit.id.also { dao.update(habit) }
        reminders.schedule(habit.copy(id = id))
        return id
    }

    suspend fun setArchived(habit: Habit, archived: Boolean) = save(habit.copy(archived = archived))

    suspend fun delete(habit: Habit) {
        reminders.cancel(habit.id)
        dao.delete(habit)
    }

    suspend fun countOn(habitId: Long, date: LocalDate) = dao.count(habitId, date.toEpochDay()) ?: 0

    suspend fun setCount(habitId: Long, date: LocalDate, count: Int) {
        if (count <= 0) dao.deleteEntry(habitId, date.toEpochDay())
        else dao.upsert(Entry(habitId, date.toEpochDay(), count.coerceAtMost(Habit.MAX_TARGET * 10)))
    }

    suspend fun rescheduleAll() = dao.allHabits().forEach(reminders::schedule)

    suspend fun exportJson() = Backup.toJson(dao.allHabits(), dao.allEntries())
    suspend fun exportCsv() = Backup.toCsv(dao.allHabits(), dao.allEntries())

    /** Nahradí všetky dáta obsahom zálohy (najprv celú zálohu overí). */
    suspend fun importJson(text: String) {
        val (habits, entries) = Backup.fromJson(text)
        dao.allHabits().forEach { reminders.cancel(it.id) }
        dao.replaceAll(habits, entries)
        rescheduleAll()
    }
}
