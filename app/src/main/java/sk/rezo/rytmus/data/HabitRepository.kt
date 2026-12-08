package sk.rezo.rytmus.data

import sk.rezo.rytmus.reminders.ReminderScheduler
import java.time.LocalDate

class HabitRepository(private val dao: HabitDao, private val reminders: ReminderScheduler) {
    val habits = dao.habits()
    val entries = dao.entries()
    val goals = dao.goals()
    val days = dao.days()
    val rewards = dao.rewards()
    val purchases = dao.purchases()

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

    suspend fun countOn(habitId: Long, date: LocalDate) = dao.entry(habitId, date.toEpochDay())?.count ?: 0

    /** Pri zlom návyku je count počet zlyhaní; ustáté nutkania (resisted) zostávajú zachované. */
    suspend fun setCount(habitId: Long, date: LocalDate, count: Int) {
        val day = date.toEpochDay()
        val resisted = dao.entry(habitId, day)?.resisted ?: 0
        val safe = count.coerceIn(0, MAX_COUNT)
        if (safe == 0 && resisted == 0) dao.deleteEntry(habitId, day)
        else dao.upsert(Entry(habitId, day, safe, resisted))
    }

    suspend fun addResisted(habitId: Long, date: LocalDate) {
        val day = date.toEpochDay()
        val old = dao.entry(habitId, day)
        dao.upsert(Entry(habitId, day, old?.count ?: 0, ((old?.resisted ?: 0) + 1).coerceAtMost(MAX_COUNT)))
    }

    suspend fun setDayLevel(date: LocalDate, level: Int) = dao.upsertDay(DayLog(date.toEpochDay(), level))

    suspend fun dayLevel(date: LocalDate) = dao.dayLevel(date.toEpochDay()) ?: DayLog.NORMAL

    suspend fun addReward(reward: Reward) = dao.insertReward(reward)
    suspend fun deleteReward(reward: Reward) = dao.deleteReward(reward)

    suspend fun buy(reward: Reward, today: LocalDate = LocalDate.now()) =
        dao.insertPurchase(Purchase(title = reward.title, emoji = reward.emoji, cost = reward.cost, date = today.toEpochDay()))

    suspend fun undoPurchase(purchase: Purchase) = dao.deletePurchase(purchase)

    suspend fun getGoal(id: Long) = dao.getGoal(id)

    suspend fun saveGoal(goal: Goal): Long =if (goal.id == 0L) dao.insertGoal(goal) else goal.id.also { dao.updateGoal(goal) }

    suspend fun deleteGoal(goal: Goal) {
        dao.unlinkGoal(goal.id)
        dao.deleteGoal(goal)
    }

    /** Pokrok mimo 0..target sa oreže; dosiahnutie cieľa ho označí za splnený (a naopak). */
    suspend fun setGoalProgress(goal: Goal, progress: Int, today: LocalDate = LocalDate.now()) {
        val p = progress.coerceIn(0, goal.target)
        val doneAt = if (p >= goal.target) goal.doneAt ?: today.toEpochDay() else null
        dao.updateGoal(goal.copy(progress = p, doneAt = doneAt))
    }

    suspend fun setGoalDone(goal: Goal, done: Boolean, today: LocalDate = LocalDate.now()) =
        setGoalProgress(goal, if (done) goal.target else minOf(goal.progress, goal.target - 1), today)

    /** Sprievodca: vytvorí ciele aj návyky v jednej transakcii a naplánuje pripomienky. */
    suspend fun createStarter(goals: List<Goal>, habits: List<Pair<Habit, Int?>>) {
        val ids = dao.insertStarter(goals, habits)
        habits.zip(ids).forEach { (pair, id) -> reminders.schedule(pair.first.copy(id = id)) }
    }

    suspend fun rescheduleAll() = dao.allHabits().forEach(reminders::schedule)

    private suspend fun data() =
        Backup.Data(dao.allHabits(), dao.allEntries(), dao.allGoals(), dao.allDays(), dao.allRewards(), dao.allPurchases())

    suspend fun exportJson() = Backup.toJson(data())
    suspend fun exportCsv() = Backup.toCsv(dao.allHabits(), dao.allEntries())

    /** Nahradí všetky dáta obsahom zálohy (najprv celú zálohu overí). */
    suspend fun importJson(text: String) {
        val data = Backup.fromJson(text)
        dao.allHabits().forEach { reminders.cancel(it.id) }
        dao.replaceAll(data)
        rescheduleAll()
    }

    private companion object {
        const val MAX_COUNT = Habit.MAX_TARGET * 10
    }
}
