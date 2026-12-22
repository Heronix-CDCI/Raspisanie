package ru.gpt.raspisanie

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

enum class Mark { NONE, NEW, CHANGED }

data class Day(val pairs: List<Para>, val mark: Mark, val fetched: LocalDate, val changed: Set<Int> = emptySet()) {
    val published get() = pairs.any { it.lessons.isNotEmpty() }
    val count get() = countedPairs(pairs)
}

class Store private constructor(context: Context) {
    private val p: SharedPreferences = context.getSharedPreferences("data", Context.MODE_PRIVATE)

    /** Растёт при каждом изменении, по нему обновляется экран. */
    val version = MutableStateFlow(0)

    private fun edit(block: SharedPreferences.Editor.() -> Unit) {
        p.edit().apply(block).apply()
        version.value++
    }

    var group: Group?
        get() = p.getString("groupId", null)?.let { Group(p.getString("groupName", "") ?: "", it) }
        set(g) {
            val old = group
            edit {
                if (g?.id != old?.id) {
                    p.all.keys.filter { it.startsWith("day:") }.forEach { remove(it) }
                    remove("initialized"); remove("lastFull"); remove("lastSync"); remove("lastAttempt"); remove("error")
                }
                putString("groupId", g?.id); putString("groupName", g?.name)
            }
        }

    var notify: Boolean
        get() = p.getBoolean("notify", true)
        set(v) = edit { putBoolean("notify", v) }
    var interval: Int
        get() = p.getInt("interval", 15).let { if (it == 20) 15 else it }
        set(v) = edit { putInt("interval", v) }
    var theme: Int // 0 системная, 1 светлая, 2 тёмная
        get() = p.getInt("theme", 0)
        set(v) = edit { putInt("theme", v) }
    var style: Int // 0 новый, 1 классический
        get() = p.getInt("style", 0)
        set(v) = edit { putInt("style", v) }
    var quietFrom: Int // в получасах от полуночи, 0..47
        get() = p.getInt("quietFrom", 0)
        set(v) = edit { putInt("quietFrom", v) }
    var quietTo: Int // 0..48
        get() = p.getInt("quietTo", 12)
        set(v) = edit { putInt("quietTo", v) }

    /** Сейчас тихие часы: фоновая проверка пропускается. Работает и через полночь (например с 23:00 до 6:00). */
    fun quietNow(): Boolean {
        if (!nightPause) return false
        val m = java.time.LocalTime.now().let { it.hour * 60 + it.minute }
        val a = quietFrom * 30
        val b = quietTo * 30
        return when {
            a == b -> false
            a < b -> m in a until b
            else -> m >= a || m < b
        }
    }

    var nightPause: Boolean
        get() = p.getBoolean("nightPause", true)
        set(v) = edit { putBoolean("nightPause", v) }
    var bells: String
        get() = p.getString("bells", null) ?: "08:30-10:00\n10:20-11:50\n12:00-13:30\n13:40-15:10"
        set(v) = edit { putString("bells", v) }
    var hue: Int // оттенок акцентного цвета, 0..359
        get() = p.getInt("hue", 232)
        set(v) = edit { putInt("hue", v) }
    var wallpaperColors: Boolean
        get() = false // функцию убрали
        set(v) = edit { putBoolean("wallpaper", v) }
    var black: Boolean
        get() = p.getBoolean("black", false)
        set(v) = edit { putBoolean("black", v) }

    fun note(date: LocalDate, pair: Int): String = p.getString("note:${group?.id}:$date:$pair", "") ?: ""
    fun setNote(date: LocalDate, pair: Int, text: String) = edit {
        val key = "note:${group?.id}:$date:$pair"
        if (text.isBlank()) remove(key) else putString(key, text.trim())
    }

    var bgLast: Long // последний запуск проверки системой в фоне
        get() = p.getLong("bgLast", 0)
        set(v) = edit { putLong("bgLast", v) }
    var bgCount: Int
        get() = p.getInt("bgCount", 0)
        set(v) = edit { putInt("bgCount", v) }
    var failStreak: Int
        get() = p.getInt("failStreak", 0)
        set(v) = edit { putInt("failStreak", v) }

    var updateVersion: String
        get() = p.getString("updateVersion", "") ?: ""
        set(v) = edit { putString("updateVersion", v) }
    var updateUrl: String
        get() = p.getString("updateUrl", "") ?: ""
        set(v) = edit { putString("updateUrl", v) }
    var lastUpdateCheck: Long
        get() = p.getLong("lastUpdateCheck", 0)
        set(v) = edit { putLong("lastUpdateCheck", v) }

    var teacherForm: String
        get() = p.getString("teacherForm", "") ?: ""
        set(v) = edit { putString("teacherForm", v) }
    var mergeRules: String
        get() = p.getString("mergeRules", null) ?: "Интернет вещей + 3D моделирование"
        set(v) = edit { putString("mergeRules", v) }
    var updateError: String
        get() = p.getString("updateError", "") ?: ""
        set(v) = edit { putString("updateError", v) }
    var teacherVariant: Int
        get() = p.getInt("teacherVariant", -1)
        set(v) = edit { putInt("teacherVariant", v) }

    private var statAliasesRaw: String
        get() = p.getString("statAliases", "{}") ?: "{}"
        set(v) = edit { putString("statAliases", v) }

    /** Объединения предметов в статистике: название -> название, которое осталось. */
    fun aliases(): Map<String, String> = runCatching {
        val o = JSONObject(statAliasesRaw)
        o.keys().asSequence().associateWith { o.getString(it) }
    }.getOrDefault(emptyMap())

    fun hiddenStats(): Set<String> = runCatching {
        val a = JSONArray(p.getString("statHidden", "[]") ?: "[]")
        (0 until a.length()).map { a.getString(it) }.toSet()
    }.getOrDefault(emptySet())

    /** Складывает предметы a и b в один с названием keep. */
    fun mergeStats(a: String, b: String, keep: String) {
        val m = aliases().toMutableMap()
        for (k in m.keys.toList()) if (m[k] == a || m[k] == b) m[k] = keep
        if (a != keep) m[a] = keep
        if (b != keep) m[b] = keep
        m.remove(keep)
        val hidden = hiddenStats() - a - b
        edit {
            putString("statAliases", JSONObject(m as Map<*, *>).toString())
            putString("statHidden", JSONArray(hidden.toList()).toString())
        }
    }

    fun hideStat(name: String) = edit { putString("statHidden", JSONArray((hiddenStats() + name).toList()).toString()) }

    fun resetStatEdits() = edit { putString("statAliases", "{}"); putString("statHidden", "[]") }

    var holidayMode: Int // 0 выключен, 1 всегда, 2 по датам
        get() = p.getInt("holidayMode", 0)
        set(v) = edit { putInt("holidayMode", v) }

    private fun seasonYear() = LocalDate.now().let { if (it.monthValue >= 7) it.year else it.year - 1 }

    var holidayFrom: Long
        get() = p.getLong("holidayFrom", LocalDate.of(seasonYear(), 12, 15).toEpochDay())
        set(v) = edit { putLong("holidayFrom", v) }
    var holidayTo: Long
        get() = p.getLong("holidayTo", LocalDate.of(seasonYear() + 1, 1, 15).toEpochDay())
        set(v) = edit { putLong("holidayTo", v) }

    fun holidayActive(): Boolean = when (holidayMode) {
        1 -> true
        2 -> LocalDate.now().toEpochDay() in holidayFrom..holidayTo
        else -> false
    }

    var downloadedVersion: String
        get() = p.getString("downloadedVersion", "") ?: ""
        set(v) = edit { putString("downloadedVersion", v) }

    var lastFull: Long
        get() = p.getLong("lastFull", 0)
        set(v) = edit { putLong("lastFull", v) }
    var initialized: Boolean
        get() = p.getBoolean("initialized", false)
        set(v) = edit { putBoolean("initialized", v) }
    var lastSync: Long
        get() = p.getLong("lastSync", 0)
        set(v) = edit { putLong("lastSync", v) }
    var lastAttempt: Long
        get() = p.getLong("lastAttempt", 0)
        set(v) = edit { putLong("lastAttempt", v) }
    var error: String
        get() = p.getString("error", "") ?: ""
        set(v) = edit { putString("error", v) }
    var sample: String // последний ответ сайта, для диагностики
        get() = p.getString("sample", "") ?: ""
        set(v) = edit { putString("sample", v) }
    var format: String?
        get() = p.getString("format", null)
        set(v) = edit { putString("format", v) }

    fun day(date: LocalDate): Day? = p.getString("day:$date", null)?.let { raw ->
        runCatching {
            val o = JSONObject(raw)
            val changed = o.optJSONArray("changed")?.let { a -> (0 until a.length()).map { a.getInt(it) }.toSet() }
            Day(pairsFrom(o.getJSONArray("pairs")), Mark.valueOf(o.getString("mark")), LocalDate.parse(o.getString("fetched")),
                changed ?: emptySet())
        }.getOrNull()
    }

    fun put(date: LocalDate, day: Day) = edit {
        val o = JSONObject().put("pairs", json(day.pairs)).put("mark", day.mark.name).put("fetched", day.fetched.toString())
            .put("changed", JSONArray(day.changed.toList()))
        putString("day:$date", o.toString())
    }

    private fun json(pairs: List<Para>) = JSONArray(pairs.map { pair ->
        JSONObject().put("n", pair.number).put("l", JSONArray(pair.lessons.map {
            JSONObject().put("s", it.subject).put("r", it.room).put("t", it.teacher)
        }))
    })

    private fun pairsFrom(a: JSONArray) = (0 until a.length()).map { i ->
        val o = a.getJSONObject(i)
        val l = o.getJSONArray("l")
        Para(o.getInt("n"), (0 until l.length()).map { j ->
            val x = l.getJSONObject(j)
            Lesson(x.getString("s"), x.getString("r"), x.getString("t"))
        }.filterNot { isTalk(it.subject) })
    }

    companion object {
        @Volatile private var instance: Store? = null
        fun get(context: Context) = instance ?: synchronized(this) {
            instance ?: Store(context.applicationContext).also { instance = it }
        }
    }
}
