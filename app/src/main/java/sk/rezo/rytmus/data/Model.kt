package sk.rezo.rytmus.data

import androidx.room.ColumnInfo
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
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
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
    /** Bitová maska dní: bit 0 = pondelok … bit 6 = nedeľa. Zlý návyk sleduje vždy všetky dni. */
    val days: Int = ALL_DAYS,
    /** 1 = splnené/nesplnené, viac = počet za deň (napr. 8 pohárov). Pri zlom návyku nepoužité. */
    val target: Int = 1,
    val unit: String = "",
    /** Časy pripomienok "HH:mm" oddelené čiarkou. */
    val reminders: String = "",
    val archived: Boolean = false,
    val createdAt: Long = LocalDate.now().toEpochDay(),
    /** GOOD = budujem, BAD = zbavujem sa (záznam count = počet zlyhaní, resisted = ustáté nutkania). */
    @ColumnInfo(defaultValue = "0") val kind: Int = GOOD,
    /** Atribút hrdinu (Attribute.ordinal), ktorý návyk posilňuje. */
    @ColumnInfo(defaultValue = "0") val attribute: Int = 0,
    /** Minimum v náročný deň (pravidlo 2 minút): deň sa počíta ako splnený už pri tomto počte. */
    @ColumnInfo(defaultValue = "1") val minTarget: Int = 1,
    /** Dobrý návyk: kotva „Po tom, čo…“ / Zlý návyk: spúšťač „Kedy to prichádza“. */
    @ColumnInfo(defaultValue = "''") val cue: String = "",
    /** Dobrý návyk: 2-minútová verzia / Zlý návyk: náhradná činnosť a trenie. */
    @ColumnInfo(defaultValue = "''") val plan: String = "",
    /** „Som človek, ktorý…“ */
    @ColumnInfo(defaultValue = "''") val identity: String = "",
    val goalId: Long? = null,
) {
    val isBad get() = kind == BAD

    fun isDue(date: LocalDate) = isBad || (days and dayBit(date.dayOfWeek)) != 0

    /** Koľko treba v daný deň: v náročný deň stačí minimum. */
    fun targetOn(hard: Boolean) = if (hard) minTarget.coerceIn(1, target) else target

    val reminderTimes: List<LocalTime>
        get() = parseTimes(reminders)

    companion object {
        const val GOOD = 0
        const val BAD = 1
        const val ALL_DAYS = 0b1111111
        const val WEEKDAYS = 0b0011111
        const val WEEKEND = 0b1100000
        const val MAX_REMINDERS = 5
        const val MAX_NAME = 60
        const val MAX_UNIT = 20
        const val MAX_TEXT = 140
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
data class Entry(
    val habitId: Long,
    val date: Long,
    val count: Int,
    /** Zlý návyk: koľkokrát v ten deň používateľ ustál nutkanie. */
    @ColumnInfo(defaultValue = "0") val resisted: Int = 0,
)

/** Krátkodobý alebo dlhodobý cieľ vo forme WOOP (prianie, výsledok, prekážka, plán). */
@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val emoji: String,
    val longTerm: Boolean,
    val deadline: Long? = null,
    /** Výsledok – prečo to chcem. */
    val why: String = "",
    /** Prekážka v mne. */
    val obstacle: String = "",
    /** Keď [prekážka], tak [plán]. */
    val plan: String = "",
    /** Merateľný cieľ (napr. 12 kníh); 1 = splnené/nesplnené. */
    val target: Int = 1,
    val progress: Int = 0,
    val doneAt: Long? = null,
    val createdAt: Long = LocalDate.now().toEpochDay(),
) {
    val done get() = doneAt != null
}

/** Náročnosť dňa, ako ju zvolil používateľ. Chýbajúci záznam = bežný deň. */
@Entity(tableName = "days")
data class DayLog(@PrimaryKey val date: Long, val level: Int) {
    companion object {
        const val EASY = 0
        const val NORMAL = 1
        const val HARD = 2
        /** Choroba, dovolenka: deň sa nepočíta do sérií ani úspešnosti a pripomienky mlčia. */
        const val PAUSE = 3
    }
}

/** Odmena, ktorú si používateľ sám určil a kupuje za mince (1 XP = 1 minca). */
@Entity(tableName = "rewards")
data class Reward(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String, val emoji: String, val cost: Int) {
    companion object {
        const val MAX_COST = 100_000
    }
}

/** Uplatnená odmena; kópia názvu a ceny, aby história prežila zmazanie odmeny. */
@Entity(tableName = "purchases")
data class Purchase(@PrimaryKey(autoGenerate = true) val id: Long = 0, val title: String, val emoji: String, val cost: Int, val date: Long)

@Dao
interface HabitDao {
    @Query("SELECT * FROM habits ORDER BY kind, id")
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

    @Query("SELECT * FROM entries WHERE habitId = :habitId AND date = :date")
    suspend fun entry(habitId: Long, date: Long): Entry?

    @Upsert
    suspend fun upsert(entry: Entry)

    @Query("DELETE FROM entries WHERE habitId = :habitId AND date = :date")
    suspend fun deleteEntry(habitId: Long, date: Long)

    @Query("SELECT * FROM goals ORDER BY doneAt IS NOT NULL, longTerm, id")
    fun goals(): Flow<List<Goal>>

    @Query("SELECT * FROM goals")
    suspend fun allGoals(): List<Goal>

    @Query("SELECT * FROM goals WHERE id = :id")
    suspend fun getGoal(id: Long): Goal?

    @Insert
    suspend fun insertGoal(goal: Goal): Long

    @Update
    suspend fun updateGoal(goal: Goal)

    @Delete
    suspend fun deleteGoal(goal: Goal)

    @Query("UPDATE habits SET goalId = NULL WHERE goalId = :goalId")
    suspend fun unlinkGoal(goalId: Long)

    @Query("SELECT * FROM days")
    fun days(): Flow<List<DayLog>>

    @Query("SELECT * FROM days")
    suspend fun allDays(): List<DayLog>

    @Upsert
    suspend fun upsertDay(day: DayLog)

    @Query("SELECT level FROM days WHERE date = :date")
    suspend fun dayLevel(date: Long): Int?

    @Query("SELECT * FROM rewards ORDER BY cost, id")
    fun rewards(): Flow<List<Reward>>

    @Query("SELECT * FROM rewards")
    suspend fun allRewards(): List<Reward>

    @Insert
    suspend fun insertReward(reward: Reward): Long

    @Delete
    suspend fun deleteReward(reward: Reward)

    @Query("SELECT * FROM purchases ORDER BY date DESC, id DESC")
    fun purchases(): Flow<List<Purchase>>

    @Query("SELECT * FROM purchases")
    suspend fun allPurchases(): List<Purchase>

    @Insert
    suspend fun insertPurchase(purchase: Purchase): Long

    @Delete
    suspend fun deletePurchase(purchase: Purchase)

    @Query("DELETE FROM rewards")
    suspend fun deleteAllRewards()

    @Query("DELETE FROM purchases")
    suspend fun deleteAllPurchases()

    @Insert
    suspend fun insertRewards(rewards: List<Reward>)

    @Insert
    suspend fun insertPurchases(purchases: List<Purchase>)

    @Query("DELETE FROM habits")
    suspend fun deleteAllHabits()

    @Query("DELETE FROM goals")
    suspend fun deleteAllGoals()

    @Query("DELETE FROM days")
    suspend fun deleteAllDays()

    @Insert
    suspend fun insertHabits(habits: List<Habit>)

    @Insert
    suspend fun insertEntries(entries: List<Entry>)

    @Insert
    suspend fun insertGoals(goals: List<Goal>)

    @Insert
    suspend fun insertDays(days: List<DayLog>)

    @Transaction
    suspend fun replaceAll(data: Backup.Data) {
        deleteAllHabits() // záznamy zmaže CASCADE
        deleteAllGoals()
        deleteAllDays()
        deleteAllRewards()
        deleteAllPurchases()
        insertGoals(data.goals)
        insertHabits(data.habits)
        insertEntries(data.entries)
        insertDays(data.days)
        insertRewards(data.rewards)
        insertPurchases(data.purchases)
    }

    /** Sprievodca: ciele a k nim návyky naraz; goalIndex odkazuje do zoznamu goals. */
    @Transaction
    suspend fun insertStarter(goals: List<Goal>, habits: List<Pair<Habit, Int?>>): List<Long> {
        val goalIds = goals.map { insertGoal(it) }
        return habits.map { (habit, goalIndex) -> insert(habit.copy(goalId = goalIndex?.let(goalIds::getOrNull))) }
    }
}

@Database(entities = [Habit::class, Entry::class, Goal::class, DayLog::class, Reward::class, Purchase::class], version = 3)
abstract class RytmusDatabase : RoomDatabase() {
    abstract fun dao(): HabitDao

    companion object {
        /** v1.0.0 → RPG, zlé návyky, ciele a náročnosť dňa; existujúce dáta zostanú. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf(
                    "ALTER TABLE habits ADD COLUMN kind INTEGER NOT NULL DEFAULT 0",
                    "ALTER TABLE habits ADD COLUMN attribute INTEGER NOT NULL DEFAULT 0",
                    "ALTER TABLE habits ADD COLUMN minTarget INTEGER NOT NULL DEFAULT 1",
                    "ALTER TABLE habits ADD COLUMN cue TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE habits ADD COLUMN plan TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE habits ADD COLUMN identity TEXT NOT NULL DEFAULT ''",
                    "ALTER TABLE habits ADD COLUMN goalId INTEGER",
                    "ALTER TABLE entries ADD COLUMN resisted INTEGER NOT NULL DEFAULT 0",
                    "CREATE TABLE IF NOT EXISTS `goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, `emoji` TEXT NOT NULL, `longTerm` INTEGER NOT NULL, `deadline` INTEGER, " +
                        "`why` TEXT NOT NULL, `obstacle` TEXT NOT NULL, `plan` TEXT NOT NULL, `target` INTEGER NOT NULL, " +
                        "`progress` INTEGER NOT NULL, `doneAt` INTEGER, `createdAt` INTEGER NOT NULL)",
                    "CREATE TABLE IF NOT EXISTS `days` (`date` INTEGER NOT NULL, `level` INTEGER NOT NULL, PRIMARY KEY(`date`))",
                ).forEach(db::execSQL)
            }
        }

        /** Vlastné odmeny a ich uplatnenie. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf(
                    "CREATE TABLE IF NOT EXISTS `rewards` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, `emoji` TEXT NOT NULL, `cost` INTEGER NOT NULL)",
                    "CREATE TABLE IF NOT EXISTS `purchases` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`title` TEXT NOT NULL, `emoji` TEXT NOT NULL, `cost` INTEGER NOT NULL, `date` INTEGER NOT NULL)",
                ).forEach(db::execSQL)
            }
        }
    }
}
