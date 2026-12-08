package sk.rezo.rytmus.data

import java.time.LocalDate

/** Atribúty hrdinu; názvy sú v R.array.attribute_names v rovnakom poradí. */
enum class Attribute(val emoji: String) { BODY("💪"), MIND("🧠"), SPIRIT("🧘"), DISCIPLINE("🛡️") }

/** Odznaky; názvy a popisy sú v R.array.achievement_names / achievement_desc v rovnakom poradí. */
enum class Achievement(val emoji: String) {
    FIRST_STEP("👣"), WEEK("🔥"), THREE_WEEKS("⚡"), AUTOMATIC("🤖"), HARD_DAY("🏔️"),
    COMEBACK("🔄"), SURFER("🌊"), CLEAN_MONTH("🧊"), GOAL("🎯"), LONG_GOAL("🏆"), BALANCE("☯️"), BOSS("⚔️"),
}

data class Level(val level: Int, val xpInLevel: Int, val xpForNext: Int) {
    val progress get() = xpInLevel.toFloat() / xpForNext
}

/** Boss týždennej výpravy (pondelok–nedeľa); meno je v R.array.boss_names[index]. */
data class Boss(val weekStart: Long, val index: Int, val hp: Int, val damage: Int) {
    val defeated get() = damage >= hp
    val left get() = (hp - damage).coerceAtLeast(0)
    val emoji get() = Rpg.BOSS_EMOJI[index]
}

data class Hero(
    val totalXp: Int,
    val level: Level,
    val attributes: Map<Attribute, Level>,
    val achievements: Set<Achievement>,
    val boss: Boss? = null,
    val bossesDefeated: Int = 0,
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
    const val XP_BOSS = 100
    val BOSS_EMOJI = listOf("🐉", "🕸️", "🧟", "🍩", "🌪️", "🛋️", "👻", "🦇")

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
    fun pausedDays(days: List<DayLog>) = days.filter { it.level == DayLog.PAUSE }.mapTo(HashSet()) { it.date }

    /** Pondelok týždňa, do ktorého patrí deň (epochDay 0 = štvrtok). */
    fun weekOf(epoch: Long) = epoch - (epoch + 3).mod(7L)

    /** HP bossa = 70 % plánovaných splnení dobrých návykov v týždni (bez pauzy) – jeden-dva vynechané dni nevadia. */
    private fun bossHp(habits: List<Habit>, week: Long, paused: Set<Long>): Int {
        var due = 0
        for (h in habits) {
            if (h.isBad || h.archived) continue
            for (d in maxOf(week, h.createdAt)..week + 6) if (h.dueOn(d, paused)) due++
        }
        return (due * 7 + 9) / 10
    }

    fun compute(habits: List<Habit>, entries: List<Entry>, days: List<DayLog>, goals: List<Goal>, today: LocalDate): Hero {
        val hard = hardDays(days)
        val paused = pausedDays(days)
        val attrXp = IntArray(Attribute.entries.size)
        val got = HashSet<Achievement>()
        val hits = HashMap<Long, Int>() // pondelok týždňa -> zásahy bossa
        var resistedTotal = 0

        for (habit in habits) {
            val done = Stats.doneDays(habit, entries, today, hard, paused)
            val own = entries.filter { it.habitId == habit.id }
            var xp = 0
            if (habit.isBad) {
                xp += done.size * XP_CLEAN_DAY
                own.forEach {
                    val urges = minOf(it.resisted, MAX_URGES_PER_DAY)
                    xp += urges * XP_URGE
                    resistedTotal += it.resisted
                    if (urges > 0) hits.merge(weekOf(it.date), urges) { a, b -> a + b }
                }
                if (Stats.bestStreak(habit, done, paused) >= 30) got += Achievement.CLEAN_MONTH
            } else {
                xp += done.size * XP_DONE
                val counts = own.associate { it.date to it.count }
                for (day in done) {
                    if (day in hard && (counts[day] ?: 0) >= habit.target) xp += XP_HARD_FULL
                    if (day in hard) got += Achievement.HARD_DAY
                    if (isComeback(habit, done, day, paused)) { xp += XP_COMEBACK; got += Achievement.COMEBACK }
                    hits.merge(weekOf(day), 1) { a, b -> a + b }
                }
                if (done.isNotEmpty()) got += Achievement.FIRST_STEP
                val best = Stats.bestStreak(habit, done, paused)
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

        val thisWeek = weekOf(today.toEpochDay())
        var boss: Boss? = null
        var defeated = 0
        val first = habits.minOfOrNull { it.createdAt }
        if (first != null) {
            var week = weekOf(first)
            while (week <= thisWeek) {
                val hp = bossHp(habits, week, paused)
                if (hp > 0) {
                    val b = Boss(week, (week / 7).mod(BOSS_EMOJI.size), hp, hits[week] ?: 0)
                    if (b.defeated) defeated++
                    if (week == thisWeek) boss = b
                }
                week += 7
            }
        }
        if (defeated > 0) got += Achievement.BOSS

        val attributes = Attribute.entries.associateWith { levelFor(attrXp[it.ordinal]) }
        if (attributes.values.all { it.level >= 2 }) got += Achievement.BALANCE
        val total = attrXp.sum() + goalXp + defeated * XP_BOSS
        return Hero(total, levelFor(total), attributes, got, boss, defeated)
    }

    /** Predchádzajúci plánovaný deň (najviac týždeň späť, nie pred vytvorením, pauza sa preskočí) nebol splnený. */
    private fun isComeback(habit: Habit, done: Set<Long>, day: Long, paused: Set<Long>): Boolean {
        for (back in 1L..7L) {
            val prev = day - back
            if (prev < habit.createdAt) return false
            if (habit.dueOn(prev, paused)) return prev !in done
        }
        return false
    }
}
