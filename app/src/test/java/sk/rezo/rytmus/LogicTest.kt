package sk.rezo.rytmus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sk.rezo.rytmus.data.Achievement
import sk.rezo.rytmus.data.Backup
import sk.rezo.rytmus.data.DayLog
import sk.rezo.rytmus.data.Entry
import sk.rezo.rytmus.data.Goal
import sk.rezo.rytmus.data.Habit
import sk.rezo.rytmus.data.Level
import sk.rezo.rytmus.data.Purchase
import sk.rezo.rytmus.data.Reward
import sk.rezo.rytmus.data.Rpg
import sk.rezo.rytmus.data.Stats
import sk.rezo.rytmus.reminders.ReminderScheduler
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class LogicTest {
    // 2026-12-04 = piatok, 12-06 = nedeľa, 12-08 = utorok
    private val tue = LocalDate.of(2026, 12, 8)
    private val daily = Habit(id = 1, name = "Voda", emoji = "💧", createdAt = tue.minusDays(30).toEpochDay())
    private val weekdays = daily.copy(id = 2, days = Habit.WEEKDAYS)
    private val bad = Habit(id = 3, name = "Sladkosti", emoji = "🍬", kind = Habit.BAD, createdAt = tue.minusDays(9).toEpochDay())

    private fun days(vararg back: Long) = back.map { tue.minusDays(it).toEpochDay() }.toSet()

    @Test fun dueDaysFollowMask() {
        assertTrue(weekdays.isDue(LocalDate.of(2026, 12, 4)))
        assertFalse(weekdays.isDue(LocalDate.of(2026, 12, 6)))
    }

    @Test fun unfinishedTodayKeepsStreak() {
        assertEquals(3, Stats.currentStreak(daily, days(1, 2, 3), tue))
        assertEquals(4, Stats.currentStreak(daily, days(0, 1, 2, 3), tue))
        assertEquals(1, Stats.currentStreak(daily, days(1, 3), tue))
        assertEquals(0, Stats.currentStreak(daily, emptySet(), tue))
    }

    @Test fun weekendDoesNotBreakWeekdayStreak() {
        // pondelok (1) a piatok (4) splnené, víkend mimo plánu
        assertEquals(2, Stats.currentStreak(weekdays, days(1, 4), tue))
    }

    @Test fun bestStreakAndRate() {
        assertEquals(3, Stats.bestStreak(daily, days(1, 2, 3, 5, 6)))
        // posledných 10 dní (bez nesplneného dneška): 5 z 9 splnených
        val rate = Stats.completionRate(daily, days(1, 2, 3, 5, 6), tue.minusDays(9), tue)!!
        assertEquals(5f / 9f, rate, 0.0001f)
        assertNull(Stats.completionRate(daily, emptySet(), tue.plusDays(5), tue))
    }

    @Test fun nextReminderSkipsDaysOutsidePlan() {
        val eight = LocalTime.of(8, 0)
        val fridayEvening = LocalDateTime.of(2026, 12, 4, 20, 0)
        assertEquals(LocalDateTime.of(2026, 12, 7, 8, 0), ReminderScheduler.nextTrigger(weekdays, eight, fridayEvening))
        assertEquals(LocalDateTime.of(2026, 12, 5, 8, 0), ReminderScheduler.nextTrigger(daily, eight, fridayEvening))
        assertEquals(LocalDateTime.of(2026, 12, 4, 21, 0), ReminderScheduler.nextTrigger(daily, LocalTime.of(21, 0), fridayEvening))
        assertNull(ReminderScheduler.nextTrigger(daily.copy(days = 0), eight, fridayEvening))
    }

    @Test fun reminderTimesAreNormalized() {
        assertEquals("07:05,20:00", Habit.formatTimes(Habit.parseTimes("20:00, 07:05,bad,20:00")))
    }

    @Test fun backupRoundTrip() {
        val goal = Goal(id = 1, title = "Kniha", emoji = "📚", longTerm = true, deadline = tue.plusMonths(6).toEpochDay(), why = "pokoj", target = 12, progress = 3)
        val habits = listOf(
            daily.copy(reminders = "07:30", cue = "Po káve", plan = "1 pohár", identity = "pije vodu", attribute = 1),
            weekdays.copy(target = 8, unit = "pohárov", minTarget = 2, goalId = 1),
            bad,
        )
        val entries = listOf(Entry(1, tue.toEpochDay(), 1), Entry(2, tue.toEpochDay(), 5), Entry(3, tue.toEpochDay(), 0, 2))
        val data = Backup.Data(
            habits, entries, listOf(goal),
            listOf(DayLog(tue.toEpochDay(), DayLog.HARD), DayLog(tue.minusDays(1).toEpochDay(), DayLog.PAUSE)),
            listOf(Reward(1, "Epizóda seriálu", "📺", 150)),
            listOf(Purchase(1, "Káva", "☕", 80, tue.toEpochDay())),
        )
        assertEquals(data, Backup.fromJson(Backup.toJson(data)))
    }

    @Test fun backupV1StillImports() {
        val v1 = """{"format":"rytmus-backup","version":1,"habits":[{"id":1,"name":"Voda","emoji":"💧","color":0,"days":127,""" +
            """"target":8,"unit":"","reminders":"","archived":false,"createdAt":20000}],"entries":[{"habitId":1,"date":20001,"count":3}]}"""
        val data = Backup.fromJson(v1)
        assertEquals(Habit.GOOD, data.habits.single().kind)
        assertEquals(1, data.habits.single().minTarget)
        assertEquals(Entry(1, 20001, 3, 0), data.entries.single())
        assertTrue(data.goals.isEmpty() && data.days.isEmpty())
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsForeignFile() {
        Backup.fromJson("""{"format":"other","version":1,"habits":[],"entries":[]}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsOrphanEntry() {
        Backup.fromJson(Backup.toJson(Backup.Data(listOf(daily), listOf(Entry(99, tue.toEpochDay(), 1)))))
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsUnknownGoal() {
        Backup.fromJson(Backup.toJson(Backup.Data(listOf(daily.copy(goalId = 7)), emptyList())))
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsIdOutsideIntRange() {
        Backup.fromJson(Backup.toJson(Backup.Data(listOf(daily.copy(id = Long.MAX_VALUE)), emptyList())))
    }

    @Test fun badHabitCountsCleanDaysSinceCreation() {
        // vytvorený pred 9 dňami (10 dní vrátane dneška), zlyhanie pred 3 dňami
        val done = Stats.doneDays(bad, listOf(Entry(3, tue.minusDays(3).toEpochDay(), 1)), tue)
        assertEquals(9, done.size)
        assertEquals(3, Stats.currentStreak(bad, done, tue))
        assertTrue(bad.isDue(LocalDate.of(2026, 12, 6))) // zlý návyk aj mimo masky dní
    }

    @Test fun hardDayNeedsOnlyMinimum() {
        val water = daily.copy(target = 8, minTarget = 2)
        val entries = listOf(Entry(1, tue.minusDays(1).toEpochDay(), 2), Entry(1, tue.minusDays(2).toEpochDay(), 2))
        val hard = setOf(tue.minusDays(1).toEpochDay())
        assertEquals(setOf(tue.minusDays(1).toEpochDay()), Stats.doneDays(water, entries, tue, hard))
        assertEquals(8, water.targetOn(false))
        assertEquals(1, daily.copy(minTarget = 5).targetOn(true)) // minimum nikdy nad cieľ
    }

    @Test fun neverMissTwiceHint() {
        assertTrue(Stats.missedYesterday(daily, days(2), tue))
        assertFalse(Stats.missedYesterday(daily, days(1), tue))
        assertFalse(Stats.missedYesterday(daily, days(0), tue))
        assertFalse(Stats.missedYesterday(bad, emptySet(), tue))
    }

    @Test fun levelCurve() {
        assertEquals(Level(1, 0, 100), Rpg.levelFor(0))
        assertEquals(Level(2, 0, 150), Rpg.levelFor(100))
        assertEquals(Level(2, 149, 150), Rpg.levelFor(249))
        assertEquals(Level(3, 0, 200), Rpg.levelFor(250))
    }

    @Test fun heroXpAndAchievements() {
        val runner = daily.copy(createdAt = tue.minusDays(7).toEpochDay())
        val entries = (1L..7L).map { Entry(1, tue.minusDays(it).toEpochDay(), 1) } +
            Entry(3, tue.minusDays(3).toEpochDay(), 1) + // zlyhanie
            Entry(3, tue.minusDays(2).toEpochDay(), 0, 7) // 7 ustátych, započíta sa max. 5
        val goal = Goal(id = 1, title = "Kniha", emoji = "📚", longTerm = false, doneAt = tue.toEpochDay())
        val hero = Rpg.compute(listOf(runner, bad), entries, emptyList(), listOf(goal), tue)
        // 7 × 10 + 9 čistých dní × 5 + 5 × 3 + cieľ 50 + boss minulého týždňa 100
        // minulý týždeň (po 30. 11.): 6 plánovaných dní → HP 5; zásahy 6 splnení + 5 nutkaní = porazený
        assertEquals(70 + 45 + 15 + 50 + 100, hero.totalXp)
        assertEquals(Level(3, 30, 200), hero.level)
        assertEquals(setOf(Achievement.FIRST_STEP, Achievement.WEEK, Achievement.GOAL, Achievement.BOSS), hero.achievements)
        assertEquals(1, hero.bossesDefeated)
        // tento týždeň (po 7. 12.): 7 plánovaných dní → HP 5, zatiaľ 1 zásah (pondelok)
        val boss = hero.boss!!
        assertEquals(tue.minusDays(1).toEpochDay(), boss.weekStart)
        assertEquals(5, boss.hp)
        assertEquals(1, boss.damage)
        assertFalse(boss.defeated)
    }

    @Test fun weekStartsOnMonday() {
        assertEquals(tue.minusDays(1).toEpochDay(), Rpg.weekOf(tue.toEpochDay()))
        assertEquals(tue.minusDays(1).toEpochDay(), Rpg.weekOf(tue.minusDays(1).toEpochDay()))
        assertEquals(tue.minusDays(8).toEpochDay(), Rpg.weekOf(tue.minusDays(2).toEpochDay())) // nedeľa patrí k predošlému
    }

    @Test fun pauseFreezesStreak() {
        val paused = days(2)
        // vynechaná pauza neprerušila sériu: 1 a 3 splnené, 2 = pauza
        assertEquals(2, Stats.currentStreak(daily, days(1, 3), tue, paused))
        assertEquals(1, Stats.currentStreak(daily, days(1, 3), tue))
        assertEquals(2, Stats.bestStreak(daily, days(1, 3), paused))
        // pauzu nepočítaj do úspešnosti: z dní 1..3 sú plánované len 1 a 3
        assertEquals(1f, Stats.completionRate(daily, days(1, 3), tue.minusDays(3), tue, paused = paused)!!, 0.0001f)
        // včera pauza → žiadna výzva „nevynechaj dvakrát“
        assertFalse(Stats.missedYesterday(daily, days(2), tue, days(1)))
        // zlý návyk: deň pauzy nie je čistý deň
        assertFalse(tue.minusDays(2).toEpochDay() in Stats.doneDays(bad, emptyList(), tue, paused = paused))
    }

    @Test fun pausedWeekHasNoBoss() {
        val runner = daily.copy(createdAt = tue.minusDays(1).toEpochDay())
        val pause = (0L..6L).map { DayLog(tue.minusDays(1).plusDays(it).toEpochDay(), DayLog.PAUSE) }
        assertNull(Rpg.compute(listOf(runner), emptyList(), pause, emptyList(), tue).boss)
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsFreeReward() {
        Backup.fromJson(Backup.toJson(Backup.Data(emptyList(), emptyList(), rewards = listOf(Reward(1, "Zadarmo", "🎁", 0)))))
    }

    @Test fun hardDayFullTargetGivesBonus() {
        val water = daily.copy(target = 8, minTarget = 2, createdAt = tue.minusDays(1).toEpochDay())
        val entries = listOf(Entry(1, tue.minusDays(1).toEpochDay(), 2), Entry(1, tue.toEpochDay(), 8))
        val days = listOf(DayLog(tue.minusDays(1).toEpochDay(), DayLog.HARD), DayLog(tue.toEpochDay(), DayLog.HARD))
        val hero = Rpg.compute(listOf(water), entries, days, emptyList(), tue)
        assertEquals(2 * Rpg.XP_DONE + Rpg.XP_HARD_FULL, hero.totalXp)
        assertTrue(Achievement.HARD_DAY in hero.achievements)
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsGarbage() {
        Backup.fromJson("not json")
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsHugeFile() {
        Backup.readLimited(ByteArray(Backup.MAX_BYTES + 1).inputStream())
    }

    @Test fun csvNeutralizesFormulas() {
        assertEquals("\"'=HYPERLINK(\"\"x\"\")\"", Backup.csvCell("=HYPERLINK(\"x\")"))
        assertEquals("\"Voda\"", Backup.csvCell("Voda"))
    }
}
