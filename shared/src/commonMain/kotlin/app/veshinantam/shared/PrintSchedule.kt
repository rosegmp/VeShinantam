package app.veshinantam.shared

val printDayPresets = listOf(7, 14, 30, 60, 90)

fun parsePrintDays(value: String): Int? = value.trim().toIntOrNull()?.takeIf { it > 0 }
