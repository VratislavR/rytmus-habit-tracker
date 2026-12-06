package sk.rezo.rytmus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import sk.rezo.rytmus.data.Backup
import sk.rezo.rytmus.data.Entry
import sk.rezo.rytmus.data.Habit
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
        val habits = listOf(daily.copy(reminders = "07:30"), weekdays.copy(target = 8, unit = "pohárov"))
        val entries = listOf(Entry(1, tue.toEpochDay(), 1), Entry(2, tue.toEpochDay(), 5))
        val (h, e) = Backup.fromJson(Backup.toJson(habits, entries))
        assertEquals(habits, h)
        assertEquals(entries, e)
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsForeignFile() {
        Backup.fromJson("""{"format":"other","version":1,"habits":[],"entries":[]}""")
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsOrphanEntry() {
        Backup.fromJson(Backup.toJson(listOf(daily), listOf(Entry(99, tue.toEpochDay(), 1))))
    }

    @Test(expected = IllegalArgumentException::class)
    fun backupRejectsIdOutsideIntRange() {
        Backup.fromJson(Backup.toJson(listOf(daily.copy(id = Long.MAX_VALUE)), emptyList()))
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
