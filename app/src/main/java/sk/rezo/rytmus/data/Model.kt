package sk.rezo.rytmus.data

import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeParseException

@Entity(tableName = "habits")
data class Habit(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val emoji: String,
    /** Index do HabitPalette v ui/theme/Color.kt. */
    val color: Int = 0,
    /** Bitová maska dní: bit 0 = pondelok … bit 6 = nedeľa. */
    val days: Int = ALL_DAYS,
    /** 1 = splnené/nesplnené, viac = počet za deň (napr. 8 pohárov). */
    val target: Int = 1,
    val unit: String = "",
    /** Časy pripomienok "HH:mm" oddelené čiarkou. */
    val reminders: String = "",
    val archived: Boolean = false,
    val createdAt: Long = LocalDate.now().toEpochDay(),
) {
    fun isDue(date: LocalDate) = (days and dayBit(date.dayOfWeek)) != 0

    val reminderTimes: List<LocalTime>
        get() = parseTimes(reminders)

    companion object {
        const val ALL_DAYS = 0b1111111
        const val WEEKDAYS = 0b0011111
        const val WEEKEND = 0b1100000
        const val MAX_REMINDERS = 5
        const val MAX_NAME = 60
        const val MAX_UNIT = 20
        const val MAX_TARGET = 100_000

        fun dayBit(day: DayOfWeek) = 1 shl (day.value - 1)

        fun parseTimes(text: String): List<LocalTime> = text.split(',')
            .mapNotNull { it.trim().takeIf(String::isNotEmpty) }
            .mapNotNull { try { LocalTime.parse(it) } catch (e: DateTimeParseException) { null } }
            .distinct().sorted()

        fun formatTimes(times: List<LocalTime>) =
            times.distinct().sorted().joinToString(",") { String.format(java.util.Locale.ROOT, "%02d:%02d", it.hour, it.minute) }
    }
}

@Entity(
    tableName = "entries",
    primaryKeys = ["habitId", "date"],
    foreignKeys = [ForeignKey(Habit::class, ["id"], ["habitId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("date")],
)
data class Entry(val habitId: Long, val date: Long, val count: Int)

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY id")
    fun habits(): Flow<List<Habit>>

    @Query("SELECT * FROM habits WHERE id = :id")
    fun habit(id: Long): Flow<Habit?>

    @Query("SELECT * FROM habits WHERE id = :id")
    suspend fun getHabit(id: Long): Habit?

    @Query("SELECT * FROM habits")
    suspend fun allHabits(): List<Habit>

    @Insert
    suspend fun insert(habit: Habit): Long

    @Update
    suspend fun update(habit: Habit)

    @Delete
    suspend fun delete(habit: Habit)

    @Query("SELECT * FROM entries")
    fun entries(): Flow<List<Entry>>

    @Query("SELECT * FROM entries")
    suspend fun allEntries(): List<Entry>

    @Query("SELECT count FROM entries WHERE habitId = :habitId AND date = :date")
    suspend fun count(habitId: Long, date: Long): Int?

    @Upsert
    suspend fun upsert(entry: Entry)

    @Query("DELETE FROM entries WHERE habitId = :habitId AND date = :date")
    suspend fun deleteEntry(habitId: Long, date: Long)

    @Query("DELETE FROM habits")
    suspend fun deleteAllHabits()

    @Insert
    suspend fun insertHabits(habits: List<Habit>)

    @Insert
    suspend fun insertEntries(entries: List<Entry>)

    @Transaction
    suspend fun replaceAll(habits: List<Habit>, entries: List<Entry>) {
        deleteAllHabits() // záznamy zmaže CASCADE
        insertHabits(habits)
        insertEntries(entries)
    }
}

@Database(entities = [Habit::class, Entry::class], version = 1)
abstract class RytmusDatabase : RoomDatabase() {
    abstract fun dao(): HabitDao
}
