package ch.xlan.android17.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Day(val label: String) {
    Monday("Lundi"),
    Tuesday("Mardi"),
    Wednesday("Mercredi"),
    Thursday("Jeudi"),
    Friday("Vendredi"),
    Saturday("Samedi"),
    Sunday("Dimanche"),
}

@Serializable
data class OpeningPeriod(
    @SerialName("Day") val day: Day,
    @SerialName("Open") val open: String,
    @SerialName("Close") val close: String,
) {
    fun contains(minuteOfDay: Int): Boolean {
        val from = parseMinutes(open) ?: return false
        val to = parseMinutes(close) ?: return false
        return minuteOfDay in from until to
    }
}

data class WeekTime(val day: Day, val minuteOfDay: Int)

fun Business.isOpenAt(time: WeekTime): Boolean =
    openingHours.any { it.day == time.day && it.contains(time.minuteOfDay) }

fun Business.hoursByDay(): List<Pair<Day, String>> = Day.entries.map { day ->
    day to openingHours
        .filter { it.day == day }
        .sortedBy { it.open }
        .joinToString(", ") { "${it.open}–${it.close}" }
        .ifEmpty { "Fermé" }
}

private fun parseMinutes(time: String): Int? {
    val parts = time.split(":")
    if (parts.size != 2) return null
    val hours = parts[0].toIntOrNull() ?: return null
    val minutes = parts[1].toIntOrNull() ?: return null
    return if (hours in 0..24 && minutes in 0..59) hours * 60 + minutes else null
}
