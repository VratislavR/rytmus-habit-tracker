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
    private const val VERSION = 1
    const val MAX_BYTES = 5 * 1024 * 1024
    private const val MAX_HABITS = 500
    private const val MAX_COUNT = Habit.MAX_TARGET * 10
    // id * MAX_REMINDERS + index musí ostať v Int (requestCode alarmu, id notifikácie) a nezahltiť AUTOINCREMENT
    const val MAX_ID = (Int.MAX_VALUE / Habit.MAX_REMINDERS - 1).toLong()
    private val MIN_DATE = LocalDate.of(2000, 1, 1).toEpochDay()
    private val MAX_DATE = LocalDate.of(2200, 1, 1).toEpochDay()

    fun toJson(habits: List<Habit>, entries: List<Entry>): String = JSONObject()
        .put("format", FORMAT)
        .put("version", VERSION)
        .put("habits", JSONArray(habits.map {
            JSONObject().put("id", it.id).put("name", it.name).put("emoji", it.emoji)
                .put("color", it.color).put("days", it.days).put("target", it.target)
                .put("unit", it.unit).put("reminders", it.reminders)
                .put("archived", it.archived).put("createdAt", it.createdAt)
        }))
        .put("entries", JSONArray(entries.map {
            JSONObject().put("habitId", it.habitId).put("date", it.date).put("count", it.count)
        }))
        .toString(2)

    /** Súbor od používateľa je nedôveryhodný: všetko overiť, inak IllegalArgumentException. */
    fun fromJson(text: String): Pair<List<Habit>, List<Entry>> {
        try {
            val root = JSONObject(text)
            require(root.optString("format") == FORMAT) { "Nie je to záloha Rytmus" }
            require(root.optInt("version") in 1..VERSION) { "Nepodporovaná verzia zálohy" }
            val habitsJson = root.getJSONArray("habits")
            require(habitsJson.length() <= MAX_HABITS) { "Príliš veľa návykov" }
            val habits = (0 until habitsJson.length()).map { i ->
                val o = habitsJson.getJSONObject(i)
                val name = o.getString("name").trim()
                require(name.isNotEmpty() && name.length <= Habit.MAX_NAME) { "Neplatný názov návyku" }
                val emoji = o.getString("emoji")
                require(emoji.isNotEmpty() && emoji.length <= 16) { "Neplatná ikona" }
                val days = o.getInt("days")
                require(days in 1..Habit.ALL_DAYS) { "Neplatné dni" }
                val target = o.getInt("target")
                require(target in 1..Habit.MAX_TARGET) { "Neplatný cieľ" }
                val unit = o.optString("unit").trim()
                require(unit.length <= Habit.MAX_UNIT) { "Neplatná jednotka" }
                val createdAt = o.getLong("createdAt")
                require(createdAt in MIN_DATE..MAX_DATE) { "Neplatný dátum" }
                Habit(
                    id = o.getLong("id").also { require(it in 1..MAX_ID) { "Neplatné id" } },
                    name = name,
                    emoji = emoji,
                    color = o.optInt("color").coerceAtLeast(0),
                    days = days,
                    target = target,
                    unit = unit,
                    reminders = Habit.formatTimes(Habit.parseTimes(o.optString("reminders")).take(Habit.MAX_REMINDERS)),
                    archived = o.optBoolean("archived"),
                    createdAt = createdAt,
                )
            }
            val ids = habits.map { it.id }.toSet()
            require(ids.size == habits.size) { "Duplicitné id návykov" }
            val entriesJson = root.getJSONArray("entries")
            val entries = (0 until entriesJson.length()).map { i ->
                val o = entriesJson.getJSONObject(i)
                Entry(o.getLong("habitId"), o.getLong("date"), o.getInt("count")).also {
                    require(it.habitId in ids) { "Záznam patrí neznámemu návyku" }
                    require(it.date in MIN_DATE..MAX_DATE) { "Neplatný dátum" }
                    require(it.count in 1..MAX_COUNT) { "Neplatný počet" }
                }
            }.distinctBy { it.habitId to it.date }
            return habits to entries
        } catch (e: JSONException) {
            throw IllegalArgumentException("Poškodený súbor zálohy", e)
        }
    }

    fun toCsv(habits: List<Habit>, entries: List<Entry>): String {
        val byId = habits.associateBy { it.id }
        return buildString {
            appendLine("datum,navyk,pocet,ciel,jednotka,splnene")
            entries.sortedWith(compareBy({ it.date }, { it.habitId })).forEach { e ->
                val h = byId[e.habitId] ?: return@forEach
                appendLine(
                    listOf(
                        LocalDate.ofEpochDay(e.date).toString(), csvCell(h.name), e.count.toString(),
                        h.target.toString(), csvCell(h.unit), if (e.count >= h.target) "1" else "0",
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
