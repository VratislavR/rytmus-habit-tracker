package sk.rezo.rytmus.data

import java.time.LocalDate

/** Čistá logika sérií a úspešnosti; `done` = epochDay dní, keď bol cieľ splnený. */
object Stats {

    /**
     * Dobrý návyk: deň, keď počet dosiahol cieľ (v náročný deň stačí minimum).
     * Zlý návyk: každý deň od vytvorenia po dnešok bez zaznamenaného zlyhania.
     */
    fun doneDays(habit: Habit, entries: List<Entry>, today: LocalDate, hardDays: Set<Long> = emptySet()): Set<Long> {
        val own = entries.filter { it.habitId == habit.id }
        if (!habit.isBad) {
            return own.filter { it.count >= habit.targetOn(it.date in hardDays) }.mapTo(HashSet()) { it.date }
        }
        val slips = own.filter { it.count > 0 }.mapTo(HashSet()) { it.date }
        return (habit.createdAt..today.toEpochDay()).filterTo(HashSet()) { it !in slips }
    }

    /** Nesplnený dnešok sériu nepreruší – deň ešte neskončil. */
    fun currentStreak(habit: Habit, done: Set<Long>, today: LocalDate): Int {
        val first = done.minOrNull() ?: return 0
        var day = if (today.toEpochDay() in done) today else today.minusDays(1)
        var streak = 0
        while (day.toEpochDay() >= first) {
            if (habit.isDue(day)) {
                if (day.toEpochDay() in done) streak++ else break
            }
            day = day.minusDays(1)
        }
        return streak
    }

    fun bestStreak(habit: Habit, done: Set<Long>): Int {
        val first = done.minOrNull() ?: return 0
        val last = done.max()
        var best = 0
        var run = 0
        for (epoch in first..last) {
            if (!habit.isDue(LocalDate.ofEpochDay(epoch))) continue
            if (epoch in done) { run++; best = maxOf(best, run) } else run = 0
        }
        return best
    }

    /** Podiel splnených plánovaných dní v intervale (0..1), null ak nebol žiadny plánovaný deň. */
    fun completionRate(habit: Habit, done: Set<Long>, from: LocalDate, today: LocalDate, to: LocalDate = today): Float? {
        val start = maxOf(from.toEpochDay(), minOf(habit.createdAt, done.minOrNull() ?: habit.createdAt))
        val end = when {
            to.isBefore(today) -> to.toEpochDay()
            today.toEpochDay() in done -> today.toEpochDay()
            else -> today.toEpochDay() - 1 // nesplnený dnešok ešte nepočítaj
        }
        var due = 0
        var hit = 0
        for (epoch in start..end) {
            if (!habit.isDue(LocalDate.ofEpochDay(epoch))) continue
            due++
            if (epoch in done) hit++
        }
        return if (due == 0) null else hit.toFloat() / due
    }

    /** „Nevynechaj dvakrát“: včera bol plánovaný deň a nesplnil sa, dnes ešte nie. */
    fun missedYesterday(habit: Habit, done: Set<Long>, today: LocalDate): Boolean {
        val yesterday = today.minusDays(1)
        return !habit.isBad && yesterday.toEpochDay() >= habit.createdAt && habit.isDue(yesterday) &&
            yesterday.toEpochDay() !in done && today.toEpochDay() !in done
    }
}
