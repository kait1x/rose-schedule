package ru.shadechat.roseschedule

import com.google.gson.GsonBuilder
import com.google.gson.JsonArray
import com.google.gson.JsonElement
import com.google.gson.JsonObject
import com.google.gson.Strictness
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

object ScheduleJson {
    const val MAX_BYTES = 256 * 1024
    internal val gson = GsonBuilder().setStrictness(Strictness.STRICT).setPrettyPrinting().create()
    private val datePattern = Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")
    private val timePattern = Regex("([01][0-9]|2[0-3]):[0-5][0-9]")
    private val dayPattern = Regex("[0-6]")
    private val indexPattern = Regex("0|[1-9][0-9]?")

    fun parse(body: String): Schedule {
        require(body.length in 1..MAX_BYTES) { "Размер JSON вне допустимого диапазона" }
        val root = gson.fromJson(body, JsonObject::class.java) ?: error("Нужен JSON-объект")
        val times = root.getAsJsonArray("times").items(12).map { value ->
            val values = value.asJsonArray.items(2)
            require(values.size == 2) { "У звонка должны быть начало и конец" }
            val (start, end) = values.map {
                val time = string(it, 5)
                require(timePattern.matches(time)) { "Некорректное время" }
                LocalTime.parse(time)
            }
            require(start < end) { "Конец урока должен быть позже начала" }
            Bell(start, end)
        }
        require(times.isNotEmpty() && times.zipWithNext().all { (a, b) -> a.end <= b.start }) {
            "Звонки должны идти по порядку и не пересекаться"
        }

        fun subjects(value: JsonElement) = value.asJsonArray.items(times.size).map {
            if (it.isJsonNull) null else string(it, 150)
        }

        fun notes(value: JsonElement, limit: Int) = value.asJsonObject.entries(times.size).associate { (index, note) ->
            require(indexPattern.matches(index) && index.toInt() < times.size)
            index.toInt() to string(note, limit)
        }

        val week = root.getAsJsonObject("week").entries(7).associate { (key, value) -> day(key) to subjects(value) }
        require(week.isNotEmpty()) { "Отсутствуют дни недели" }
        return Schedule(
            times,
            week,
            root.optionalObject("rooms").entries(7).associate { (key, value) -> day(key) to notes(value, 80) },
            root.optionalObject("overrides").entries(3660).associate { (key, value) -> date(key) to subjects(value) },
            root.optionalObject("homework").entries(3660).associate { (key, value) -> date(key) to notes(value, 4000) },
            (if (root.has("holidays")) root.getAsJsonArray("holidays") else JsonArray())
                .items(3660).map { date(string(it, 10)) }.toSet(),
        )
    }

    fun encode(schedule: Schedule): String {
        fun weekday(day: DayOfWeek) = (day.value % 7).toString()
        fun notes(entries: Map<Int, String>) = entries.mapKeys { it.key.toString() }
        return gson.toJson(linkedMapOf(
            "times" to schedule.times.map { listOf(it.start.toString(), it.end.toString()) },
            "week" to schedule.week.mapKeys { weekday(it.key) },
            "rooms" to schedule.rooms.mapKeys { weekday(it.key) }.mapValues { notes(it.value) },
            "overrides" to schedule.overrides.mapKeys { it.key.toString() },
            "homework" to schedule.homework.mapKeys { it.key.toString() }.mapValues { notes(it.value) },
            "holidays" to schedule.holidays.sorted().map { it.toString() },
        ))
    }

    private fun JsonObject.optionalObject(key: String) = if (has(key)) getAsJsonObject(key) else JsonObject()
    private fun JsonObject.entries(limit: Int): Set<Map.Entry<String, JsonElement>> {
        require(size() <= limit)
        return entrySet()
    }

    private fun JsonArray.items(limit: Int): List<JsonElement> {
        require(size() <= limit)
        return asList()
    }

    private fun day(value: String): DayOfWeek {
        require(dayPattern.matches(value))
        return DayOfWeek.of(if (value == "0") 7 else value.toInt())
    }

    private fun date(value: String): LocalDate {
        require(datePattern.matches(value))
        return LocalDate.parse(value)
    }

    private fun string(value: JsonElement, limit: Int): String {
        require(value.isJsonPrimitive && value.asJsonPrimitive.isString)
        return value.asString.also { require(it.isNotBlank() && it.length <= limit) }
    }
}
