package ru.gpt.raspisanie

import java.time.LocalTime

data class Bell(val start: LocalTime, val end: LocalTime) {
    val label get() = "$start – $end"
}

/** Расписание звонков, введённое вручную: строка на пару, например 08:30-10:00. */
object Bells {
    private val rx = Regex("(\\d{1,2})[:.](\\d{2})\\s*[-–—]\\s*(\\d{1,2})[:.](\\d{2})")

    fun parse(text: String): Map<Int, Bell> = text.lines().filter { it.isNotBlank() }.mapIndexedNotNull { i, line ->
        val m = rx.find(line) ?: return@mapIndexedNotNull null
        val (h1, m1, h2, m2) = m.destructured
        runCatching { i + 1 to Bell(LocalTime.of(h1.toInt(), m1.toInt()), LocalTime.of(h2.toInt(), m2.toInt())) }.getOrNull()
    }.toMap()
}
