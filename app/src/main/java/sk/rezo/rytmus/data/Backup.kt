package sk.rezo.rytmus.data

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.time.LocalDate

/** Záloha do JSON (obnoviteľná) a export do CSV (pre Excel / Google Sheets). */
object Backup {
    private const val FORMAT = "rytmus-backup"
    private const val VERSION = 3 // v1 = Rytmus 1.0.0, v2 bez odmien – staršie sa dajú stále importovať
    const val MAX_BYTES = 5 * 1024 * 1024
    private const val MAX_HABITS = 500
    private const val MAX_GOALS = 500
    private const val MAX_DAYS = 100_000
    private const val MAX_REWARDS = 500
    private const val MAX_PURCHASES = 100_000
    private const val MAX_COUNT = Habit.MAX_TARGET * 10
    // id * MAX_REMINDERS + index musí ostať v Int (requestCode alarmu, id notifikácie) a nezahltiť AUTOINCREMENT
    const val MAX_ID = (Int.MAX_VALUE / Habit.MAX_REMINDERS - 1).toLong()
    private val MIN_DATE = LocalDate.of(2000, 1, 1).toEpochDay()
    private val MAX_DATE = LocalDate.of(2200, 1, 1).toEpochDay()

    data class Data(
        val habits: List<Habit>,
        val entries: List<Entry>,
        val goals: List<Goal> = emptyList(),
        val days: List<DayLog> = emptyList(),
        val rewards: List<Reward> = emptyList(),
        val purchases: List<Purchase> = emptyList(),
    )

    fun toJson(data: Data): String = JSONObject()
        .put("format", FORMAT)
        .put("version", VERSION)
        .put("habits", JSONArray(data.habits.map {
            JSONObject().put("id", it.id).put("name", it.name).put("emoji", it.emoji)
                .put("color", it.color).put("days", it.days).put("target", it.target)
                .put("unit", it.unit).put("reminders", it.reminders)
                .put("archived", it.archived).put("createdAt", it.createdAt)
                .put("kind", it.kind).put("attribute", it.attribute).put("minTarget", it.minTarget)
                .put("cue", it.cue).put("plan", it.plan).put("identity", it.identity)
                .put("goalId", it.goalId ?: JSONObject.NULL)
        }))
        .put("entries", JSONArray(data.entries.map {
            JSONObject().put("habitId", it.habitId).put("date", it.date).put("count", it.count).put("resisted", it.resisted)
        }))
        .put("goals", JSONArray(data.goals.map {
            JSONObject().put("id", it.id).put("title", it.title).put("emoji", it.emoji).put("longTerm", it.longTerm)
                .put("deadline", it.deadline ?: JSONObject.NULL).put("why", it.why).put("obstacle", it.obstacle)
                .put("plan", it.plan).put("target", it.target).put("progress", it.progress)
                .put("doneAt", it.doneAt ?: JSONObject.NULL).put("createdAt", it.createdAt)
        }))
        .put("days", JSONArray(data.days.map { JSONObject().put("date", it.date).put("level", it.level) }))
        .put("rewards", JSONArray(data.rewards.map {
            JSONObject().put("id", it.id).put("title", it.title).put("emoji", it.emoji).put("cost", it.cost)
        }))
        .put("purchases", JSONArray(data.purchases.map {
            JSONObject().put("id", it.id).put("title", it.title).put("emoji", it.emoji).put("cost", it.cost).put("date", it.date)
        }))
        .toString(2)

    /** Súbor od používateľa je nedôveryhodný: všetko overiť, inak IllegalArgumentException. */
    fun fromJson(text: String): Data {
        try {
            val root = JSONObject(text)
            require(root.optString("format") == FORMAT) { "Nie je to záloha Rytmus" }
            require(root.optInt("version") in 1..VERSION) { "Nepodporovaná verzia zálohy" }

            val goalsJson = root.optJSONArray("goals") ?: JSONArray()
            require(goalsJson.length() <= MAX_GOALS) { "Príliš veľa cieľov" }
            val goals = (0 until goalsJson.length()).map { i ->
                val o = goalsJson.getJSONObject(i)
                val target = o.getInt("target")
                require(target in 1..Habit.MAX_TARGET) { "Neplatný cieľ" }
                Goal(
                    id = id(o),
                    title = name(o, "title"),
                    emoji = emoji(o),
                    longTerm = o.getBoolean("longTerm"),
                    deadline = optDate(o, "deadline"),
                    why = text(o, "why"),
                    obstacle = text(o, "obstacle"),
                    plan = text(o, "plan"),
                    target = target,
                    progress = o.optInt("progress").also { require(it in 0..MAX_COUNT) { "Neplatný pokrok" } },
                    doneAt = optDate(o, "doneAt"),
                    createdAt = date(o.getLong("createdAt")),
                )
            }
            val goalIds = goals.map { it.id }.toSet()
            require(goalIds.size == goals.size) { "Duplicitné id cieľov" }

            val habitsJson = root.getJSONArray("habits")
            require(habitsJson.length() <= MAX_HABITS) { "Príliš veľa návykov" }
            val habits = (0 until habitsJson.length()).map { i ->
                val o = habitsJson.getJSONObject(i)
                val days = o.getInt("days")
                require(days in 1..Habit.ALL_DAYS) { "Neplatné dni" }
                val target = o.getInt("target")
                require(target in 1..Habit.MAX_TARGET) { "Neplatný cieľ" }
                val unit = o.optString("unit").trim()
                require(unit.length <= Habit.MAX_UNIT) { "Neplatná jednotka" }
                val kind = o.optInt("kind", Habit.GOOD)
                require(kind == Habit.GOOD || kind == Habit.BAD) { "Neplatný typ návyku" }
                val goalId = if (o.isNull("goalId")) null else o.getLong("goalId")
                require(goalId == null || goalId in goalIds) { "Návyk patrí neznámemu cieľu" }
                Habit(
                    id = id(o),
                    name = name(o, "name"),
                    emoji = emoji(o),
                    color = o.optInt("color").coerceAtLeast(0),
                    days = days,
                    target = target,
                    unit = unit,
                    reminders = Habit.formatTimes(Habit.parseTimes(o.optString("reminders")).take(Habit.MAX_REMINDERS)),
                    archived = o.optBoolean("archived"),
                    createdAt = date(o.getLong("createdAt")),
                    kind = kind,
                    attribute = o.optInt("attribute").coerceIn(0, Attribute.entries.lastIndex),
                    minTarget = o.optInt("minTarget", 1).coerceIn(1, target),
                    cue = text(o, "cue"),
                    plan = text(o, "plan"),
                    identity = text(o, "identity"),
                    goalId = goalId,
                )
            }
            val ids = habits.map { it.id }.toSet()
            require(ids.size == habits.size) { "Duplicitné id návykov" }

            val entriesJson = root.getJSONArray("entries")
            val entries = (0 until entriesJson.length()).map { i ->
                val o = entriesJson.getJSONObject(i)
                Entry(o.getLong("habitId"), date(o.getLong("date")), o.getInt("count"), o.optInt("resisted")).also {
                    require(it.habitId in ids) { "Záznam patrí neznámemu návyku" }
                    require(it.count in 0..MAX_COUNT && it.resisted in 0..MAX_COUNT) { "Neplatný počet" }
                    require(it.count > 0 || it.resisted > 0) { "Prázdny záznam" }
                }
            }.distinctBy { it.habitId to it.date }

            val daysJson = root.optJSONArray("days") ?: JSONArray()
            require(daysJson.length() <= MAX_DAYS) { "Príliš veľa dní" }
            val dayLogs = (0 until daysJson.length()).map { i ->
                val o = daysJson.getJSONObject(i)
                DayLog(date(o.getLong("date")), o.getInt("level").also { require(it in DayLog.EASY..DayLog.PAUSE) { "Neplatná náročnosť" } })
            }.distinctBy { it.date }

            val rewardsJson = root.optJSONArray("rewards") ?: JSONArray()
            require(rewardsJson.length() <= MAX_REWARDS) { "Príliš veľa odmien" }
            val rewards = (0 until rewardsJson.length()).map { i ->
                val o = rewardsJson.getJSONObject(i)
                Reward(id(o), name(o, "title"), emoji(o), cost(o))
            }
            require(rewards.map { it.id }.toSet().size == rewards.size) { "Duplicitné id odmien" }

            val purchasesJson = root.optJSONArray("purchases") ?: JSONArray()
            require(purchasesJson.length() <= MAX_PURCHASES) { "Príliš veľa uplatnených odmien" }
            val purchases = (0 until purchasesJson.length()).map { i ->
                val o = purchasesJson.getJSONObject(i)
                Purchase(id(o), name(o, "title"), emoji(o), cost(o), date(o.getLong("date")))
            }
            require(purchases.map { it.id }.toSet().size == purchases.size) { "Duplicitné id uplatnených odmien" }

            return Data(habits, entries, goals, dayLogs, rewards, purchases)
        } catch (e: JSONException) {
            throw IllegalArgumentException("Poškodený súbor zálohy", e)
        }
    }

    private fun id(o: JSONObject) = o.getLong("id").also { require(it in 1..MAX_ID) { "Neplatné id" } }

    private fun name(o: JSONObject, key: String) = o.getString(key).trim().also {
        require(it.isNotEmpty() && it.length <= Habit.MAX_NAME) { "Neplatný názov" }
    }

    private fun emoji(o: JSONObject) = o.getString("emoji").also { require(it.isNotEmpty() && it.length <= 16) { "Neplatná ikona" } }

    private fun text(o: JSONObject, key: String) = o.optString(key).trim().also { require(it.length <= Habit.MAX_TEXT) { "Príliš dlhý text" } }

    private fun date(epochDay: Long) = epochDay.also { require(it in MIN_DATE..MAX_DATE) { "Neplatný dátum" } }

    private fun cost(o: JSONObject) = o.getInt("cost").also { require(it in 1..Reward.MAX_COST) { "Neplatná cena" } }

    private fun optDate(o: JSONObject, key: String) = if (o.isNull(key)) null else date(o.getLong(key))

    fun toCsv(habits: List<Habit>, entries: List<Entry>): String {
        val byId = habits.associateBy { it.id }
        return buildString {
            appendLine("datum,navyk,typ,pocet,ciel,jednotka,splnene,ustate_nutkania")
            entries.sortedWith(compareBy({ it.date }, { it.habitId })).forEach { e ->
                val h = byId[e.habitId] ?: return@forEach
                val done = if (h.isBad) e.count == 0 else e.count >= h.target
                appendLine(
                    listOf(
                        LocalDate.ofEpochDay(e.date).toString(), csvCell(h.name), if (h.isBad) "zly" else "dobry",
                        e.count.toString(), h.target.toString(), csvCell(h.unit), if (done) "1" else "0", e.resisted.toString(),
                    ).joinToString(",")
                )
            }
        }
    }

    /** Úvodzovky + ochrana pred CSV/formula injection v tabuľkových editoroch. */
    fun csvCell(value: String): String {
        val safe = if (value.firstOrNull() in setOf('=', '+', '-', '@', '\t', '\r')) "'$value" else value
        return "\"" + safe.replace("\"", "\"\"") + "\""
    }

    fun readLimited(input: InputStream): String {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(8 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            require(out.size() <= MAX_BYTES) { "Súbor je príliš veľký" }
        }
        return out.toString(Charsets.UTF_8.name())
    }
}
