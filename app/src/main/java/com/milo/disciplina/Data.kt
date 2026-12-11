package com.milo.disciplina

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate

data class Block(
    val id: Int,
    val name: String,
    val hour: Int,
    val minute: Int,
    val duration: Int,
    val days: Int,
    val enabled: Boolean = true,
) {
    val startMin: Int get() = hour * 60 + minute
    val endMin: Int get() = startMin + duration
    fun on(day: DayOfWeek): Boolean = (days and (1 shl (day.value - 1))) != 0
}

enum class Status { DONE, SKIP }

class Repo private constructor(context: Context) {
    private val prefs = context.getSharedPreferences("disciplina", Context.MODE_PRIVATE)

    private val _blocks = MutableStateFlow(loadBlocks())
    val blocks: StateFlow<List<Block>> = _blocks

    private val _logs = MutableStateFlow(loadLogs())
    val logs: StateFlow<Map<String, Map<Int, Status>>> = _logs

    init {
        if (!prefs.getBoolean("seeded", false)) {
            if (_blocks.value.isEmpty()) DefaultSchedule.blocks.forEach { upsert(it) }
            prefs.edit().putString("start_date", DefaultSchedule.START.toString()).apply()
            prefs.edit().putBoolean("seeded", true).apply()
        }
    }

    /** Día en que arranca el horario. Antes de esa fecha no hay avisos. */
    val startDate: LocalDate
        get() = prefs.getString("start_date", null)?.let { LocalDate.parse(it) } ?: LocalDate.MIN

    fun block(id: Int): Block? = _blocks.value.firstOrNull { it.id == id }

    @Synchronized
    fun upsert(b: Block): Block {
        val real = if (b.id == 0) b.copy(id = nextId()) else b
        _blocks.value = (_blocks.value.filter { it.id != real.id } + real).sortedBy { it.startMin }
        saveBlocks()
        return real
    }

    @Synchronized
    fun delete(id: Int) {
        _blocks.value = _blocks.value.filter { it.id != id }
        saveBlocks()
    }

    fun status(date: LocalDate, id: Int): Status? = _logs.value[date.toString()]?.get(id)

    @Synchronized
    fun setStatus(date: LocalDate, id: Int, status: Status?) {
        val key = date.toString()
        val day = (_logs.value[key] ?: emptyMap()).toMutableMap()
        if (status == null) day.remove(id) else day[id] = status
        val all = _logs.value.toMutableMap()
        all[key] = day
        val cutoff = LocalDate.now().minusDays(400).toString()
        _logs.value = all.filterKeys { it >= cutoff }
        saveLogs()
    }

    /** (hechos, programados) para una fecha con los bloques actuales. */
    fun dayResult(date: LocalDate): Pair<Int, Int> {
        val list = _blocks.value.filter { it.enabled && it.on(date.dayOfWeek) }
        val st = _logs.value[date.toString()] ?: emptyMap()
        return list.count { st[it.id] == Status.DONE } to list.size
    }

    private fun complete(date: LocalDate): Boolean {
        val (done, total) = dayResult(date)
        return total > 0 && done * 100 >= total * 80
    }

    /** Días seguidos cumpliendo al menos el 80% de los bloques. Hoy suma solo si ya se cumplió. */
    fun streak(today: LocalDate): Int {
        var count = if (complete(today)) 1 else 0
        var d = today.minusDays(1)
        repeat(365) {
            if (d.isBefore(startDate)) return count
            val (_, total) = dayResult(d)
            if (total > 0) {
                if (complete(d)) count++ else return count
            }
            d = d.minusDays(1)
        }
        return count
    }

    private fun nextId(): Int {
        val n = prefs.getInt("next_id", 1)
        prefs.edit().putInt("next_id", n + 1).apply()
        return n
    }

    private fun loadBlocks(): List<Block> = try {
        val arr = JSONArray(prefs.getString("blocks", "[]"))
        (0 until arr.length()).map { i ->
            val o = arr.getJSONObject(i)
            Block(
                id = o.getInt("id"),
                name = o.getString("name"),
                hour = o.getInt("hour"),
                minute = o.getInt("minute"),
                duration = o.getInt("duration"),
                days = o.getInt("days"),
                enabled = o.optBoolean("enabled", true),
            )
        }.sortedBy { it.startMin }
    } catch (e: Exception) {
        emptyList()
    }

    private fun saveBlocks() {
        val arr = JSONArray()
        _blocks.value.forEach { b ->
            arr.put(
                JSONObject()
                    .put("id", b.id).put("name", b.name)
                    .put("hour", b.hour).put("minute", b.minute)
                    .put("duration", b.duration).put("days", b.days)
                    .put("enabled", b.enabled)
            )
        }
        prefs.edit().putString("blocks", arr.toString()).apply()
    }

    private fun loadLogs(): Map<String, Map<Int, Status>> = try {
        val o = JSONObject(prefs.getString("logs", "{}") ?: "{}")
        val out = mutableMapOf<String, Map<Int, Status>>()
        o.keys().forEach { date ->
            val d = o.getJSONObject(date)
            val m = mutableMapOf<Int, Status>()
            d.keys().forEach { k -> m[k.toInt()] = Status.valueOf(d.getString(k)) }
            out[date] = m
        }
        out
    } catch (e: Exception) {
        emptyMap()
    }

    private fun saveLogs() {
        val o = JSONObject()
        _logs.value.forEach { (date, m) ->
            val d = JSONObject()
            m.forEach { (id, s) -> d.put(id.toString(), s.name) }
            o.put(date, d)
        }
        prefs.edit().putString("logs", o.toString()).apply()
    }

    companion object {
        @Volatile
        private var instance: Repo? = null

        fun get(context: Context): Repo = instance ?: synchronized(this) {
            instance ?: Repo(context.applicationContext).also { instance = it }
        }
    }
}

object Fmt {
    fun time(h: Int, m: Int): String {
        val h12 = if (h % 12 == 0) 12 else h % 12
        return "%d:%02d".format(h12, m)
    }

    fun ampm(h: Int): String = if (h < 12) "am" else "pm"

    fun full(h: Int, m: Int): String = "${time(h, m)} ${ampm(h)}"

    fun fromMin(total: Int): String {
        val t = ((total % 1440) + 1440) % 1440
        return full(t / 60, t % 60)
    }

    fun dur(min: Int): String {
        if (min < 60) return "$min min"
        val h = min / 60
        val m = min % 60
        return if (m == 0) "$h h" else "$h h $m min"
    }

    val dayLetters = listOf("L", "M", "X", "J", "V", "S", "D")
}

/** Horario inicial de Milo. Días: L=1, M=2, X=4, J=8, V=16, S=32, D=64. */
object DefaultSchedule {
    val START: LocalDate = LocalDate.of(2026, 12, 12)
    private const val ALL = 127
    private const val LV = 31
    private const val LS = 63

    val blocks = listOf(
        Block(0, "Despertar y cepillarse", 6, 30, 15, ALL),
        Block(0, "Ejercicio en casa", 6, 45, 30, ALL),
        Block(0, "Desayuno / cocinar", 7, 15, 45, ALL),
        Block(0, "Estudiar (U)", 8, 0, 120, LV),
        Block(0, "Descanso", 10, 0, 15, LV),
        Block(0, "Programación", 10, 15, 120, LS),
        Block(0, "Almuerzo", 12, 15, 45, ALL),
        Block(0, "Cosas de la casa", 13, 0, 45, ALL),
        Block(0, "Inglés", 13, 45, 45, LS),
        Block(0, "Grabar / editar videos", 14, 30, 90, LS),
        Block(0, "Descanso", 16, 0, 30, 1 or 2 or 4 or 16),
        Block(0, "Cancha", 16, 30, 90, 2),
        Block(0, "Ver a mi novia", 16, 0, 240, 8 or 32),
        Block(0, "Programación: proyecto propio", 18, 0, 90, 1 or 4 or 16),
        Block(0, "Leer", 21, 45, 30, ALL),
        Block(0, "Apagar todo y dormir", 22, 15, 15, ALL),
    )
}
