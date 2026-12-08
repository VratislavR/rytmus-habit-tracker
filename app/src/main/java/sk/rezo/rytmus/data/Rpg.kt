package sk.rezo.rytmus.data

import java.time.LocalDate

/** Atribúty hrdinu; názvy sú v R.array.attribute_names v rovnakom poradí. */
enum class Attribute(val emoji: String) { BODY("💪"), MIND("🧠"), SPIRIT("🧘"), DISCIPLINE("🛡️") }

/** Odznaky; názvy a popisy sú v R.array.achievement_names / achievement_desc v rovnakom poradí. */
enum class Achievement(val emoji: String) {
    FIRST_STEP("👣"), WEEK("🔥"), THREE_WEEKS("⚡"), AUTOMATIC("🤖"), HARD_DAY("🏔️"),
    COMEBACK("🔄"), SURFER("🌊"), CLEAN_MONTH("🧊"), GOAL("🎯"), LONG_GOAL("🏆"), BALANCE("☯️"),
}

data class Level(val level: Int, val xpInLevel: Int, val xpForNext: Int) {
    val progress get() = xpInLevel.toFloat() / xpForNext
}

data class Hero(
    val totalXp: Int,
    val level: Level,
    val attributes: Map<Attribute, Level>,
    val achievements: Set<Achievement>,
) {
    /** Index do R.array.ranks: Učeň, Pútnik, Bojovník, Majster, Mudrc, Legenda. */
    val rank get() = RANK_FROM.indexOfLast { level.level >= it }

    companion object {
        val RANK_FROM = listOf(1, 3, 6, 10, 15, 20)
        val RANK_EMOJI = listOf("🌱", "🧭", "⚔️", "🛡️", "🧙", "👑")
    }
}

/**
 * XP sú spätná väzba o pokroku, nie trest: nič sa neodpočítava (Deci, Koestner & Ryan 1999).
 * Všetko sa počíta z uložených dát, takže záloha, import aj úprava minulých dní dávajú rovnaký výsledok.
 */
object Rpg {
    const val XP_DONE = 10
    const val XP_HARD_FULL = 5 // celý cieľ aj v náročný deň
    const val XP_COMEBACK = 5 // „nevynechaj dvakrát“ – návrat po vynechanom dni
    const val XP_CLEAN_DAY = 5
    const val XP_URGE = 3
    const val MAX_URGES_PER_DAY = 5 // proti „farmeniu“ bodov
    const val XP_GOAL = 50
    const val XP_LONG_GOAL = 200

    /** XP potrebné na postup z úrovne L na L+1. */
    fun xpForNext(level: Int) = 100 + 50 * (level - 1)

    fun levelFor(xp: Int): Level {
        var level = 1
        var rest = xp
        while (rest >= xpForNext(level)) {
            rest -= xpForNext(level)
            level++
        }
        return Level(level, rest, xpForNext(level))
    }

    fun hardDays(days: List<DayLog>) = days.filter { it.level == DayLog.HARD }.mapTo(HashSet()) { it.date }

    fun compute(habits: List<Habit>, entries: List<Entry>, days: List<DayLog>, goals: List<Goal>, today: LocalDate): Hero {
        val hard = hardDays(days)
        val attrXp = IntArray(Attribute.entries.size)
        val got = HashSet<Achievement>()
        var resistedTotal = 0

        for (habit in habits) {
            val done = Stats.doneDays(habit, entries, today, hard)
            val own = entries.filter { it.habitId == habit.id }
            var xp = 0
            if (habit.isBad) {
                xp += done.size * XP_CLEAN_DAY
                own.forEach { xp += minOf(it.resisted, MAX_URGES_PER_DAY) * XP_URGE; resistedTotal += it.resisted }
                if (Stats.bestStreak(habit, done) >= 30) got += Achievement.CLEAN_MONTH
            } else {
                xp += done.size * XP_DONE
                val counts = own.associate { it.date to it.count }
                for (day in done) {
                    if (day in hard && (counts[day] ?: 0) >= habit.target) xp += XP_HARD_FULL
                    if (day in hard) got += Achievement.HARD_DAY
                    if (isComeback(habit, done, day)) { xp += XP_COMEBACK; got += Achievement.COMEBACK }
                }
                if (done.isNotEmpty()) got += Achievement.FIRST_STEP
                val best = Stats.bestStreak(habit, done)
                if (best >= 7) got += Achievement.WEEK
                if (best >= 21) got += Achievement.THREE_WEEKS
                if (done.size >= 66) got += Achievement.AUTOMATIC
            }
            attrXp[habit.attribute.coerceIn(0, attrXp.lastIndex)] += xp
        }
        if (resistedTotal >= 10) got += Achievement.SURFER

        var goalXp = 0
        goals.filter(Goal::done).forEach {
            goalXp += if (it.longTerm) XP_LONG_GOAL else XP_GOAL
            got += if (it.longTerm) Achievement.LONG_GOAL else Achievement.GOAL
        }

        val attributes = Attribute.entries.associateWith { levelFor(attrXp[it.ordinal]) }
        if (attributes.values.all { it.level >= 2 }) got += Achievement.BALANCE
        val total = attrXp.sum() + goalXp
        return Hero(total, levelFor(total), attributes, got)
    }

    /** Predchádzajúci plánovaný deň (najviac týždeň späť, nie pred vytvorením) nebol splnený. */
    private fun isComeback(habit: Habit, done: Set<Long>, day: Long): Boolean {
        for (back in 1L..7L) {
            val prev = day - back
            if (prev < habit.createdAt) return false
            if (habit.isDue(LocalDate.ofEpochDay(prev))) return prev !in done
        }
        return false
    }
}
