package ch.xlan.android17.time

import ch.xlan.android17.model.WeekTime

expect fun formatTime(unixTimeStamp: Long): String

expect fun formatDate(unixTimeStamp: Long): String

/** Jour et minute de la journée en heure locale, pour comparer aux horaires d'ouverture. */
expect fun weekTime(unixTimeStamp: Long): WeekTime
