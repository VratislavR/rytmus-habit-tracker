package sk.rezo.rytmus.data

import java.time.LocalDate

/**
 * Čistá logika sérií a úspešnosti; `done` = epochDay dní, keď bol cieľ splnený.
 * `paused` = dni pauzy (choroba, dovolenka): nie sú plánované, takže sériu neprerušia ani nezlepšia.
 */
object Stats {

    /**
     * Dobrý návyk: deň, keď počet dosiahol cieľ (v náročný deň stačí minimum).
     * Zlý návyk: každý deň od vytvorenia po dnešok bez zaznamenaného zlyhania (okrem dní pauzy).
     */
    fun doneDays(
        habit: Habit, entries: List<Entry>, today: LocalDate,
        hardDays: Set<Long> = emptySet(), paused: Set<Long> = emptySet(),
    ): Set<Long> {
        val own = entries.filter { it.habitId == habit.id }
        if (!habit.isBad) {
            return own.filter { it.count >= habit.targetOn(it.date in hardDays) }.mapTo(HashSet()) { it.date }
        }
        val slips = own.filter { it.count > 0 }.mapTo(HashSet()) { it.date }
        return (habit.createdAt..today.toEpochDay()).filterTo(HashSet()) { it !in slips && it !in paused }
    }

    /** Nesplnený dnešok sériu nepreruší – deň ešte neskončil. */
    fun currentStreak(habit: Habit, done: Set<Long>, today: LocalDate, paused: Set<Long> = emptySet()): Int {
        val first = done.minOrNull() ?: return 0
        var day = if (today.toEpochDay() in done) today.toEpochDay() else today.toEpochDay() - 1
        var streak = 0
        while (day >= first) {
            if (habit.dueOn(day, paused)) {
                if (day in done) streak++ else break
            }
            day--
        }
        return streak
    }

    fun bestStreak(habit: Habit, done: Set<Long>, paused: Set<Long> = emptySet()): Int {
        val first = done.minOrNull() ?: return 0
        val last = done.max()
        var best = 0
        var run = 0
        for (epoch in first..last) {
            if (!habit.dueOn(epoch, paused)) continue
            if (epoch in done) { run++; best = maxOf(best, run) } else run = 0
        }
        return best
    }

    /** Podiel splnených plánovaných dní v intervale (0..1), null ak nebol žiadny plánovaný deň. */
    fun completionRate(
        habit: Habit, done: Set<Long>, from: LocalDate, today: LocalDate,
        to: LocalDate = today, paused: Set<Long> = emptySet(),
    ): Float? {
        val start = maxOf(from.toEpochDay(), minOf(habit.createdAt, done.minOrNull() ?: habit.createdAt))
        val end = when {
            to.isBefore(today) -> to.toEpochDay()
            today.toEpochDay() in done -> today.toEpochDay()
            else -> today.toEpochDay() - 1 // nesplnený dnešok ešte nepočítaj
        }
        var due = 0
        var hit = 0
        for (epoch in start..end) {
            if (!habit.dueOn(epoch, paused)) continue
            due++
            if (epoch in done) hit++
        }
        return if (due == 0) null else hit.toFloat() / due
    }

    /** „Nevynechaj dvakrát“: včera bol plánovaný deň (nie pauza) a nesplnil sa, dnes ešte nie a dnes nie je pauza. */
    fun missedYesterday(habit: Habit, done: Set<Long>, today: LocalDate, paused: Set<Long> = emptySet()): Boolean {
        val y = today.toEpochDay() - 1
        return !habit.isBad && y >= habit.createdAt && habit.dueOn(y, paused) && today.toEpochDay() !in paused &&
            y !in done && today.toEpochDay() !in done
    }
}

/** Plánovaný deň, ktorý nie je pauzou. */
internal fun Habit.dueOn(epoch: Long, paused: Set<Long>) = epoch !in paused && isDue(LocalDate.ofEpochDay(epoch))
