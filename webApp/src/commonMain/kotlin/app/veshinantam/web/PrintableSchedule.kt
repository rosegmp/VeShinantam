package app.veshinantam.web

import app.veshinantam.shared.IsoDate

data class PrintableScheduleRow(
    val date: String,
    val scheduleName: String,
    val taskType: String,
    val reference: String,
    val completed: Boolean,
)

data class PrintableSchedule(
    val startDate: String,
    val endDate: String,
    val dayCount: Int,
    val rows: List<PrintableScheduleRow>,
)

fun buildPrintableSchedule(state: WebAppState, startDate: String, dayCount: Int): PrintableSchedule {
    require(dayCount > 0)
    val start = requireNotNull(IsoDate.parse(startDate))
    // Skip complete Gregorian cycles so large inputs cannot block the browser.
    val days = dayCount - 1
    val cycles = days / 146_097
    val end = start.copy(year = start.year + cycles * 400).plusDays(days % 146_097)
    val firstDate = start.toString()
    val lastDate = end.toString()
    val scheduleOrder = state.schedules.withIndex().associate { it.value.id to it.index }
    val activeSchedules = state.schedules.filter { it.active && !it.archived }.associateBy { it.id }
    val rows = state.tasks
        .asSequence()
        .filter { task ->
            task.scheduleId in activeSchedules && (end.year > 9999 || task.dueDate <= lastDate) &&
                (task.dueDate >= firstDate || !task.completed)
        }
        .sortedWith(compareBy<StoredTask>(
            { it.dueDate },
            { activeSchedules[it.scheduleId]?.createdAt.orEmpty() },
            { scheduleOrder[it.scheduleId] ?: Int.MAX_VALUE },
            { it.type },
            { it.stableKey },
        ))
        .map { task ->
            val schedule = requireNotNull(activeSchedules[task.scheduleId])
            val hebrewReference = normalizedHebrewReference(task.referenceEnglish, task.referenceHebrew)
            val overdue = task.dueDate < firstDate
            PrintableScheduleRow(
                date = task.dueDate,
                scheduleName = if (state.language == "he") schedule.nameHebrew.ifBlank { schedule.name } else schedule.name.ifBlank { schedule.nameHebrew },
                taskType = when {
                    overdue && task.type == "LEARNING" -> if (state.language == "he") "לימוד באיחור" else "Overdue Learning"
                    overdue -> if (state.language == "he") "חזרה באיחור" else "Overdue Chazarah"
                    task.type == "LEARNING" -> if (state.language == "he") "לימוד חדש" else "New learning"
                    else -> if (state.language == "he") "חזרה" else "Chazarah"
                },
                reference = when (state.sefarimLanguage) {
                    "ENGLISH" -> task.referenceEnglish.ifBlank { task.referenceHebrew }
                    "HEBREW" -> hebrewReference.ifBlank { task.referenceEnglish }
                    else -> listOf(task.referenceEnglish, hebrewReference).filter { it.isNotBlank() }.distinct().joinToString(" · ")
                },
                completed = task.completed,
            )
        }
        .toList()
    return PrintableSchedule(firstDate, lastDate, dayCount, rows)
}
