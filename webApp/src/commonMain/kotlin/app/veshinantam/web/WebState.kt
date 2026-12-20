package app.veshinantam.web

import app.veshinantam.shared.LearningSchedule
import app.veshinantam.shared.LearningTask
import app.veshinantam.shared.LearningTaskType
import app.veshinantam.shared.OraysaReviewKey
import app.veshinantam.shared.findOraysaReviewPairs
import app.veshinantam.shared.reviewInterval
import app.veshinantam.shared.text.SefariaTextRequest
import app.veshinantam.shared.IsoDate
import app.veshinantam.shared.GregorianCalendar
import app.veshinantam.shared.CanonicalDataSet
import app.veshinantam.shared.CanonicalDataCodec
import app.veshinantam.shared.CanonicalDataValidator
import app.veshinantam.shared.CanonicalExclusion
import app.veshinantam.shared.CanonicalGoal
import app.veshinantam.shared.CanonicalMaterialType
import app.veshinantam.shared.CanonicalMissedWorkBehavior
import app.veshinantam.shared.CanonicalPreferences
import app.veshinantam.shared.CanonicalPrimaryCalendar
import app.veshinantam.shared.CanonicalSchedule
import app.veshinantam.shared.CanonicalScheduleKind
import app.veshinantam.shared.CanonicalScheduleState
import app.veshinantam.shared.CanonicalSefarimLanguage
import app.veshinantam.shared.text.HebrewReferenceFormatter
import app.veshinantam.shared.CanonicalTask
import app.veshinantam.shared.CanonicalTaskType
import app.veshinantam.shared.SharedMaterialUnit
import app.veshinantam.shared.SharedPlannedTask
import app.veshinantam.shared.SharedScheduleEngine
import app.veshinantam.shared.SharedScheduleRules
import app.veshinantam.shared.preset.SharedPresetProgram
import app.veshinantam.shared.text.SefariaReferenceMapper
import app.veshinantam.shared.text.SefariaTextLookup
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

private val WebBackupJson = Json { ignoreUnknownKeys = true }

@Serializable
data class StoredSchedule(
    val id: String,
    val name: String,
    val material: String,
    val pace: Int,
    val weekdays: Set<Int> = (0..6).toSet(),
    val chazarahOffsets: List<Int> = listOf(1, 7),
    val active: Boolean = true,
    val archived: Boolean = false,
    val nameHebrew: String = "",
    val presetId: String? = null,
    val startDate: String? = null,
    val targetDate: String? = null,
    val missedWorkBehavior: String = "KEEP_FIXED_OVERDUE",
    val repeatsAnnually: Boolean = false,
    val officialOraysaChazarah: Boolean = false,
    val generationRevision: Int = 1,
    val createdAt: String? = null,
    val updatedAt: String? = null,
    val revision: Long = 0,
    val sourceType: String = material,
    val materialType: String = material,
) {
    fun domain() = LearningSchedule(id, name, material, pace.coerceAtLeast(1), weekdays, chazarahOffsets, active, archived)
}

fun renameStoredSchedule(state: WebAppState, scheduleId: String, name: String, updatedAt: String): WebAppState {
    val trimmed = name.trim()
    require(trimmed.isNotEmpty())
    return state.copy(schedules = state.schedules.map { schedule ->
        if (schedule.id == scheduleId) schedule.copy(name = trimmed, nameHebrew = trimmed, updatedAt = updatedAt) else schedule
    })
}

@Serializable
data class StoredTask(
    val id: String,
    val scheduleId: String,
    val referenceEnglish: String,
    val referenceHebrew: String,
    val dueDate: String,
    val type: String,
    val completed: Boolean = false,
    val stableKey: String = id,
    val materialType: String = "CUSTOM_UNIT",
    val quantity: Double = 1.0,
    val originalLearningDate: String = dueDate,
    val reviewIdentity: String? = null,
    val generationRevision: Int = 1,
    val completedAt: String? = null,
    val completionLocalDate: String? = null,
    val completionZoneId: String? = null,
    val updatedAt: String? = null,
    val revision: Long = 0,
) {
    fun domain() = LearningTask(
        id, scheduleId, referenceEnglish, referenceHebrew, dueDate,
        LearningTaskType.valueOf(type), completed,
    )
}

@Serializable
data class StoredExclusion(
    val scheduleId: String,
    val date: String,
    val updatedAt: String? = null,
    val revision: Long = 0,
    val id: String = "$scheduleId:$date",
)

@Serializable
data class StoredGoal(
    val kind: String,
    val target: Double,
    val updatedAt: String? = null,
    val revision: Long = 0,
    val id: String = kind,
)

@Serializable
data class WebTodayExpansionState(
    val schedules: Map<String, Boolean> = emptyMap(),
    val sections: Map<String, Boolean> = emptyMap(),
) {
    companion object {
        fun fromLegacy(state: WebAppState) = WebTodayExpansionState(
            schedules = state.todayExpandedSchedules,
            sections = state.todayExpandedSections,
        )
    }
}

@Serializable
data class WebAppState(
    val schedules: List<StoredSchedule> = emptyList(),
    val tasks: List<StoredTask> = emptyList(),
    val exclusions: List<StoredExclusion> = emptyList(),
    val goals: List<StoredGoal> = emptyList(),
    val language: String = "en",
    val sefarimLanguage: String = "BOTH",
    val primaryCalendar: String = "GREGORIAN",
    val defaultChazarahOffsets: List<Int> = listOf(1, 7, 30, 90),
    val reminderEnabled: Boolean = false,
    val reminderHour: Int = 20,
    val reminderMinute: Int = 0,
    val todaySortOrder: String = "SCHEDULED_FIRST",
    val todayGroupBy: String = "SCHEDULE",
    val todayAutoCollapseCompleted: Boolean = false,
    val todayExpandedSchedules: Map<String, Boolean> = emptyMap(),
    val todayExpandedSections: Map<String, Boolean> = emptyMap(),
    val automaticPresetUpdates: Boolean = false,
    val preferencesRevision: Long = 0,
) {
    companion object {
        fun sample(today: String) = WebAppState(
            schedules = listOf(
                StoredSchedule("daf-yomi", "Daf Yomi Bavli", "Gemara", 1),
                StoredSchedule("mishnah", "Mishnah Yomis", "Mishnah", 2),
            ),
            tasks = listOf(
                StoredTask("daf-today", "daf-yomi", "Berachos 18", "ברכות דף י״ח", today, "LEARNING"),
                StoredTask("daf-review", "daf-yomi", "Berachos 17", "ברכות דף י״ז", today, "CHAZARAH"),
                StoredTask("mishnah-today", "mishnah", "Peah 2:3–4", "פאה ב׳:ג׳–ד׳", today, "LEARNING"),
                StoredTask("mishnah-review", "mishnah", "Peah 2:1–2", "פאה ב׳:א׳–ב׳", today, "CHAZARAH", true),
            ),
        )
    }
}

fun dueBadgeCount(state: WebAppState, today: String): Int {
    val activeScheduleIds = state.schedules.filter { it.active && !it.archived }.map { it.id }.toSet()
    return state.tasks.count { task ->
        task.scheduleId in activeScheduleIds && task.dueDate <= today && !task.completed
    }
}

data class WebFutureScheduleEdit(
    val startDate: String,
    val dailyQuantity: Int,
    val targetCompletionDate: String? = null,
    val selectedWeekdays: Set<Int>,
    val includeWeekendChazarah: Boolean = false,
)

@Serializable
data class WebBackup(
    val version: Int = 2,
    val state: WebAppState,
    val canonical: CanonicalDataSet? = null,
)

sealed interface BackupImportResult {
    data object None : BackupImportResult
    data object Invalid : BackupImportResult
    data class Ready(val state: WebAppState) : BackupImportResult
}

fun WebAppState.repairOraysaReviews(): WebAppState {
    val oraysa = schedules.filter { it.presetId == "oraysa" }.mapTo(mutableSetOf()) { it.id }
    if (oraysa.isEmpty()) return this
    val reviews = tasks.filter { it.scheduleId in oraysa && it.type == "CHAZARAH" }
    val pairs = findOraysaReviewPairs(reviews, StoredTask::reviewIdentity) {
        OraysaReviewKey(it.scheduleId, it.originalLearningDate, it.dueDate, it.referenceEnglish, it.referenceHebrew)
    }
    if (pairs.isEmpty()) return this
    val duplicates = pairs.mapTo(mutableSetOf()) { it.second.id }
    val updated = mutableMapOf<String, StoredTask>()
    for ((official, interval) in pairs) {
        if (!official.completed && interval.completed) {
            updated[official.id] = official.copy(
                completed = true, completedAt = interval.completedAt,
                completionLocalDate = interval.completionLocalDate, completionZoneId = interval.completionZoneId,
                updatedAt = interval.updatedAt,
            )
        }
    }
    return copy(tasks = tasks.mapNotNull { if (it.id in duplicates) null else updated[it.id] ?: it })
}

fun decodeImportedBackup(raw: String, now: String, today: String): WebAppState? {
    runCatching { CanonicalDataCodec.decode(raw).toWebState() }.getOrNull()?.let { return it }
    runCatching { WebBackupJson.decodeFromString<WebBackup>(raw).validStateOrNull() }.getOrNull()?.let { return it }
    return runCatching {
        val legacy = WebBackupJson.decodeFromString<LegacyAndroidBackup>(raw)
        legacy.toCanonical(now, today).toWebState()
    }.getOrNull()
}

fun CanonicalDataSet.toWebState(): WebAppState {
    require(CanonicalDataValidator.validate(this).isEmpty())
    val schedulesById = schedules.filterNot { it.deleted }.associateBy { it.id }
    return WebAppState(
        schedules = schedulesById.values.map { schedule ->
            StoredSchedule(
                id = schedule.id,
                name = schedule.nameEnglish.ifBlank { schedule.nameHebrew },
                material = schedule.materialType.webLabel(),
                pace = schedule.dailyQuantity,
                weekdays = schedule.selectedWeekdays,
                chazarahOffsets = schedule.chazarahDayOffsets,
                active = schedule.state == CanonicalScheduleState.ACTIVE,
                archived = schedule.state == CanonicalScheduleState.ARCHIVED,
                nameHebrew = schedule.nameHebrew,
                presetId = schedule.presetId,
                startDate = schedule.startDate,
                targetDate = schedule.targetDate,
                missedWorkBehavior = schedule.missedWorkBehavior.name,
                repeatsAnnually = schedule.repeatsAnnually,
                officialOraysaChazarah = schedule.officialOraysaChazarah,
                generationRevision = schedule.generationRevision,
                createdAt = schedule.createdAt,
                updatedAt = schedule.updatedAt,
                revision = schedule.revision,
                sourceType = schedule.sourceType,
                materialType = schedule.materialType.name,
            )
        },
        tasks = tasks.filter { !it.deleted && it.scheduleId in schedulesById }.map { task ->
            StoredTask(
                id = task.id,
                scheduleId = task.scheduleId,
                referenceEnglish = task.labelEnglish,
                referenceHebrew = task.labelHebrew,
                dueDate = task.plannedDate,
                type = task.type.name,
                completed = task.completedAt != null,
                stableKey = task.stableKey,
                materialType = task.materialType.name,
                quantity = task.quantity,
                originalLearningDate = task.originalLearningDate,
                reviewIdentity = task.reviewIdentity,
                generationRevision = task.generationRevision,
                completedAt = task.completedAt,
                completionLocalDate = task.completionLocalDate,
                completionZoneId = task.completionZoneId,
                updatedAt = task.updatedAt,
                revision = task.revision,
            )
        },
        exclusions = exclusions.filter { !it.deleted && it.scheduleId in schedulesById }.map { exclusion ->
            StoredExclusion(exclusion.scheduleId, exclusion.date, exclusion.updatedAt, exclusion.revision)
        },
        goals = goals.filterNot { it.deleted }.map { goal ->
            StoredGoal(goal.kind, goal.target, goal.updatedAt, goal.revision, goal.id)
        },
        language = preferences.appLanguage,
        sefarimLanguage = preferences.sefarimLanguage.name,
        primaryCalendar = preferences.primaryCalendar.name,
        defaultChazarahOffsets = preferences.defaultChazarahOffsets,
        reminderEnabled = preferences.reminderEnabled,
        reminderHour = preferences.reminderHour,
        reminderMinute = preferences.reminderMinute,
        todaySortOrder = preferences.todaySortOrder.takeIf { it in WebTodaySortOrder.entries.map { entry -> entry.name } }
            ?: WebTodaySortOrder.SCHEDULED_FIRST.name,
        automaticPresetUpdates = preferences.automaticPresetUpdates,
        preferencesRevision = preferences.revision,
    )
}

private fun CanonicalMaterialType.webLabel(): String = when (this) {
    CanonicalMaterialType.DAF, CanonicalMaterialType.AMUD -> "Gemara"
    CanonicalMaterialType.MISHNAH, CanonicalMaterialType.PEREK -> "Mishnah"
    CanonicalMaterialType.PAGE, CanonicalMaterialType.SEIF -> "Mishnah Berurah"
    CanonicalMaterialType.SIMAN -> "Kitzur Shulchan Aruch"
    CanonicalMaterialType.CUSTOM_UNIT -> "Other"
}

@Serializable
private data class LegacyAndroidBackup(
    val format: String,
    val version: Int,
    val createdAt: String,
    val schedules: List<LegacyAndroidSchedule> = emptyList(),
    val exclusions: List<LegacyAndroidExclusion> = emptyList(),
    val tasks: List<LegacyAndroidTask> = emptyList(),
    val goals: List<LegacyAndroidGoal> = emptyList(),
    val preferences: LegacyAndroidPreferences,
) {
    fun toCanonical(now: String, today: String): CanonicalDataSet {
        require(format == "app.veshinantam.backup" && version in 1..2)
        val canonical = CanonicalDataSet(
            schedules = schedules.map { it.canonical(now, today) },
            tasks = tasks.map { it.canonical(now) },
            exclusions = exclusions.map { CanonicalExclusion(it.scheduleId, it.date, now) },
            goals = goals.map { CanonicalGoal(it.kind, kind = it.kind, target = it.target, updatedAt = now) },
            preferences = CanonicalPreferences(
                appLanguage = if (preferences.appLanguage == "HEBREW") "he" else "en",
                sefarimLanguage = CanonicalSefarimLanguage.valueOf(preferences.sefarimLanguage),
                primaryCalendar = CanonicalPrimaryCalendar.valueOf(preferences.primaryCalendar),
                defaultChazarahOffsets = preferences.defaultChazarahOffsets,
                reminderEnabled = preferences.reminderEnabled,
                reminderHour = preferences.reminderHour,
                reminderMinute = preferences.reminderMinute,
                todaySortOrder = preferences.todaySortOrder,
                automaticPresetUpdates = preferences.automaticPresetUpdates,
                updatedAt = now,
            ),
        )
        require(CanonicalDataValidator.validate(canonical).isEmpty())
        return canonical
    }
}

@Serializable
private data class LegacyAndroidSchedule(
    val id: String,
    val nameEnglish: String,
    val nameHebrew: String = "",
    val kind: String,
    val sourceType: String,
    val materialType: String,
    val presetId: String? = null,
    val startDate: String,
    val targetDate: String? = null,
    val dailyQuantity: Int,
    val selectedWeekdays: String,
    val chazarahDayOffsets: String,
    val repeatsAnnually: Boolean,
    val officialOraysaChazarah: Boolean = false,
    val missedWorkBehavior: String,
    val state: String,
    val generationRevision: Int,
    val createdAt: String,
) {
    fun canonical(now: String, today: String) = CanonicalSchedule(
        id = id,
        nameEnglish = nameEnglish,
        nameHebrew = nameHebrew,
        kind = CanonicalScheduleKind.valueOf(kind),
        sourceType = sourceType,
        materialType = CanonicalMaterialType.valueOf(materialType),
        presetId = presetId,
        startDate = startDate.ifBlank { today },
        targetDate = targetDate,
        dailyQuantity = dailyQuantity,
        selectedWeekdays = selectedWeekdays.split(',').map { weekday -> legacyWeekday(weekday.trim()) }.toSet(),
        chazarahDayOffsets = chazarahDayOffsets.split(',').filter(String::isNotBlank).map { it.trim().toInt() },
        repeatsAnnually = repeatsAnnually,
        officialOraysaChazarah = officialOraysaChazarah,
        missedWorkBehavior = CanonicalMissedWorkBehavior.valueOf(missedWorkBehavior),
        state = CanonicalScheduleState.valueOf(state),
        generationRevision = generationRevision,
        createdAt = createdAt,
        updatedAt = now,
    )
}

@Serializable
private data class LegacyAndroidTask(
    val id: String,
    val stableKey: String,
    val scheduleId: String,
    val type: String,
    val labelEnglish: String,
    val labelHebrew: String = "",
    val materialType: String,
    val quantity: Double,
    val plannedDate: String,
    val originalLearningDate: String,
    val reviewIdentity: String? = null,
    val generationRevision: Int,
    val completedAt: String? = null,
    val completionLocalDate: String? = null,
    val completionZoneId: String? = null,
) {
    fun canonical(now: String) = CanonicalTask(
        id = id,
        stableKey = stableKey,
        scheduleId = scheduleId,
        type = CanonicalTaskType.valueOf(type),
        labelEnglish = labelEnglish,
        labelHebrew = labelHebrew,
        materialType = CanonicalMaterialType.valueOf(materialType),
        quantity = quantity,
        plannedDate = plannedDate,
        originalLearningDate = originalLearningDate,
        reviewIdentity = reviewIdentity,
        generationRevision = generationRevision,
        completedAt = completedAt,
        completionLocalDate = completionLocalDate,
        completionZoneId = completionZoneId,
        updatedAt = completedAt ?: now,
    )
}

@Serializable
private data class LegacyAndroidExclusion(val scheduleId: String, val date: String)

@Serializable
private data class LegacyAndroidGoal(val kind: String, val target: Double)

@Serializable
private data class LegacyAndroidPreferences(
    val appLanguage: String,
    val sefarimLanguage: String,
    val primaryCalendar: String,
    val defaultChazarahOffsets: List<Int>,
    val reminderEnabled: Boolean,
    val reminderHour: Int,
    val reminderMinute: Int,
    val todaySortOrder: String,
    val automaticPresetUpdates: Boolean = false,
)

private fun legacyWeekday(value: String): Int = when (value) {
    "SUNDAY" -> 0
    "MONDAY" -> 1
    "TUESDAY" -> 2
    "WEDNESDAY" -> 3
    "THURSDAY" -> 4
    "FRIDAY" -> 5
    "SATURDAY" -> 6
    else -> error("Unknown weekday")
}

fun WebBackup.validStateOrNull(): WebAppState? {
    if (version !in 1..2 || state.language !in setOf("en", "he")) return null
    if (state.sefarimLanguage !in CanonicalSefarimLanguage.entries.map { it.name } ||
        state.primaryCalendar !in CanonicalPrimaryCalendar.entries.map { it.name } ||
        state.todaySortOrder !in WebTodaySortOrder.entries.map { it.name } ||
        state.defaultChazarahOffsets.isEmpty() || state.defaultChazarahOffsets.any { it !in 1..3650 } ||
        state.defaultChazarahOffsets.distinct().size != state.defaultChazarahOffsets.size ||
        state.reminderHour !in 0..23 || state.reminderMinute !in 0..59
    ) return null
    if (version >= 2 && (canonical == null || CanonicalDataValidator.validate(canonical).isNotEmpty())) return null
    if (state.schedules.size > 500 || state.tasks.size > 50_000 || state.exclusions.size > 10_000 || state.goals.size > 20) return null
    val scheduleIds = state.schedules.map { it.id }
    if (scheduleIds.any { it.isBlank() } || scheduleIds.distinct().size != scheduleIds.size) return null
    if (state.schedules.any { schedule ->
            schedule.name.isBlank() || schedule.material.isBlank() || schedule.pace !in 0..20 ||
                schedule.weekdays.isEmpty() || schedule.weekdays.any { it !in 0..6 } ||
                schedule.chazarahOffsets.any { it !in 1..3650 }
        }
    ) return null
    val taskIds = state.tasks.map { it.id }
    if (taskIds.any { it.isBlank() } || taskIds.distinct().size != taskIds.size) return null
    val knownSchedules = scheduleIds.toSet()
    if (state.tasks.any { task ->
            task.scheduleId !in knownSchedules || task.referenceEnglish.length > 500 || task.referenceHebrew.length > 500 ||
                task.type !in LearningTaskType.entries.map { it.name } || IsoDate.parse(task.dueDate) == null
        }
    ) return null
    if (state.exclusions.any { exclusion ->
            exclusion.scheduleId !in knownSchedules || IsoDate.parse(exclusion.date) == null ||
                exclusion.id != "${exclusion.scheduleId}:${exclusion.date}"
        } || state.exclusions.map { it.id }.distinct().size != state.exclusions.size
    ) return null
    if (state.goals.any { goal ->
            goal.kind !in setOf("COMPLETION", "STREAK", "LEARNING_UNITS") || goal.id != goal.kind ||
                !goal.target.isFinite() || goal.target <= 0 || goal.kind == "COMPLETION" && goal.target > 100
        } || state.goals.map { it.id }.distinct().size != state.goals.size
    ) return null
    if (version >= 2 && canonical?.let { value ->
            value.schedules.map { it.id }.toSet() != scheduleIds.toSet() ||
                value.tasks.map { it.id }.toSet() != taskIds.toSet() ||
                state.exclusions.isNotEmpty() && value.exclusions.map { it.id }.toSet() != state.exclusions.map { it.id }.toSet() ||
                state.goals.isNotEmpty() && value.goals.map { it.id }.toSet() != state.goals.map { it.id }.toSet()
        } == true
    ) return null
    val recoveredExclusions = if (state.exclusions.isEmpty() && canonical?.exclusions?.isNotEmpty() == true) {
        canonical.exclusions.map { exclusion ->
            StoredExclusion(
                scheduleId = exclusion.scheduleId,
                date = exclusion.date,
                updatedAt = exclusion.updatedAt,
                revision = exclusion.revision,
            )
        }
    } else state.exclusions
    val recoveredGoals = if (state.goals.isEmpty() && canonical?.goals?.isNotEmpty() == true) {
        canonical.goals.map { goal -> StoredGoal(goal.kind, goal.target, goal.updatedAt, goal.revision) }
    } else state.goals
    val canonicalPreferences = canonical?.preferences
    return state.copy(
        exclusions = recoveredExclusions,
        goals = recoveredGoals,
        language = canonicalPreferences?.appLanguage ?: state.language,
        sefarimLanguage = canonicalPreferences?.sefarimLanguage?.name ?: state.sefarimLanguage,
        primaryCalendar = canonicalPreferences?.primaryCalendar?.name ?: state.primaryCalendar,
        defaultChazarahOffsets = canonicalPreferences?.defaultChazarahOffsets ?: state.defaultChazarahOffsets,
        reminderEnabled = canonicalPreferences?.reminderEnabled ?: state.reminderEnabled,
        reminderHour = canonicalPreferences?.reminderHour ?: state.reminderHour,
        reminderMinute = canonicalPreferences?.reminderMinute ?: state.reminderMinute,
        todaySortOrder = canonicalPreferences?.todaySortOrder?.takeIf { it in WebTodaySortOrder.entries.map { entry -> entry.name } }
            ?: state.todaySortOrder,
        automaticPresetUpdates = canonicalPreferences?.automaticPresetUpdates ?: state.automaticPresetUpdates,
        preferencesRevision = canonicalPreferences?.revision ?: state.preferencesRevision,
    )
}

fun WebAppState.toCanonical(now: String, today: String): CanonicalDataSet {
    val tasksBySchedule = tasks.groupBy { it.scheduleId }
    return CanonicalDataSet(
        schedules = schedules.map { schedule ->
            val scheduleTasks = tasksBySchedule[schedule.id].orEmpty()
            CanonicalSchedule(
                id = schedule.id,
                nameEnglish = schedule.name,
                nameHebrew = schedule.nameHebrew,
                kind = if (schedule.presetId == null) CanonicalScheduleKind.CUSTOM else CanonicalScheduleKind.PRESET,
                sourceType = schedule.sourceType,
                materialType = canonicalMaterialType(schedule.materialType),
                presetId = schedule.presetId,
                startDate = schedule.startDate ?: scheduleTasks.minOfOrNull { it.dueDate } ?: today,
                targetDate = schedule.targetDate ?: scheduleTasks.filter { it.type == "LEARNING" }.maxOfOrNull { it.dueDate },
                dailyQuantity = schedule.pace,
                selectedWeekdays = schedule.weekdays,
                chazarahDayOffsets = schedule.chazarahOffsets,
                repeatsAnnually = schedule.repeatsAnnually,
                officialOraysaChazarah = schedule.officialOraysaChazarah,
                missedWorkBehavior = runCatching { CanonicalMissedWorkBehavior.valueOf(schedule.missedWorkBehavior) }
                    .getOrDefault(CanonicalMissedWorkBehavior.KEEP_FIXED_OVERDUE),
                state = when {
                    schedule.archived -> CanonicalScheduleState.ARCHIVED
                    schedule.active -> CanonicalScheduleState.ACTIVE
                    else -> CanonicalScheduleState.PAUSED
                },
                generationRevision = schedule.generationRevision,
                createdAt = schedule.createdAt ?: now,
                updatedAt = schedule.updatedAt ?: now,
                revision = schedule.revision,
            )
        },
        tasks = tasks.map { task ->
            val completionDate = task.completionLocalDate ?: task.dueDate.takeIf { task.completed }
            CanonicalTask(
                id = task.id,
                stableKey = task.stableKey,
                scheduleId = task.scheduleId,
                type = runCatching { CanonicalTaskType.valueOf(task.type) }.getOrDefault(CanonicalTaskType.LEARNING),
                labelEnglish = task.referenceEnglish,
                labelHebrew = task.referenceHebrew,
                materialType = runCatching { CanonicalMaterialType.valueOf(task.materialType) }
                    .getOrDefault(CanonicalMaterialType.CUSTOM_UNIT),
                quantity = task.quantity,
                plannedDate = task.dueDate,
                originalLearningDate = task.originalLearningDate,
                reviewIdentity = task.reviewIdentity,
                generationRevision = task.generationRevision,
                completedAt = task.completedAt ?: now.takeIf { task.completed },
                completionLocalDate = completionDate,
                completionZoneId = task.completionZoneId ?: "browser-local".takeIf { task.completed },
                updatedAt = task.updatedAt ?: now,
                revision = task.revision,
            )
        },
        exclusions = exclusions.map { exclusion ->
            CanonicalExclusion(
                scheduleId = exclusion.scheduleId,
                date = exclusion.date,
                updatedAt = exclusion.updatedAt ?: now,
                revision = exclusion.revision,
            )
        },
        goals = goals.map { goal ->
            CanonicalGoal(
                id = goal.id,
                kind = goal.kind,
                target = goal.target,
                updatedAt = goal.updatedAt ?: now,
                revision = goal.revision,
            )
        },
        preferences = CanonicalPreferences(
            appLanguage = language,
            sefarimLanguage = runCatching { CanonicalSefarimLanguage.valueOf(sefarimLanguage) }
                .getOrDefault(CanonicalSefarimLanguage.BOTH),
            primaryCalendar = runCatching { CanonicalPrimaryCalendar.valueOf(primaryCalendar) }
                .getOrDefault(CanonicalPrimaryCalendar.GREGORIAN),
            defaultChazarahOffsets = defaultChazarahOffsets,
            reminderEnabled = reminderEnabled,
            reminderHour = reminderHour,
            reminderMinute = reminderMinute,
            todaySortOrder = todaySortOrder,
            automaticPresetUpdates = automaticPresetUpdates,
            updatedAt = now,
            revision = preferencesRevision,
        ),
    )
}

fun isWebTodayScheduleExpanded(manualOverride: Boolean?, tasks: List<StoredTask>, autoCollapseCompleted: Boolean): Boolean =
    manualOverride ?: !(autoCollapseCompleted && tasks.isNotEmpty() && tasks.all { it.completed })

enum class WebTodaySection { NEW_LEARNING, CHAZARAH_TODAY, OVERDUE_LEARNING, OVERDUE_CHAZARAH, COMPLETED_TODAY }

enum class WebTodayGroupBy { SCHEDULE, LEARNING_STATUS, COMPLETED_STATUS }

data class WebTodayGroup(val key: String, val section: WebTodaySection?, val completed: Boolean?, val tasks: List<WebTodayTask>)

fun groupWebTodayTasks(tasks: List<WebTodayTask>, groupBy: WebTodayGroupBy): List<WebTodayGroup> = when (groupBy) {
    WebTodayGroupBy.SCHEDULE -> emptyList()
    WebTodayGroupBy.LEARNING_STATUS -> WebTodaySection.entries.map { section ->
        WebTodayGroup("status-$section", section, null, tasks.filter { it.section == section })
    }.filter { it.tasks.isNotEmpty() }
    WebTodayGroupBy.COMPLETED_STATUS -> listOf(false, true).map { completed ->
        WebTodayGroup("completion-$completed", null, completed, tasks.filter { it.task.completed == completed })
    }.filter { it.tasks.isNotEmpty() }
}

enum class WebTodaySortOrder { SCHEDULED_FIRST, NEWEST_DUE_FIRST, REFERENCE_ASCENDING, REFERENCE_DESCENDING }

enum class WebCalendarDayStatus { NONE, INCOMPLETE, PARTIAL, COMPLETE }

data class WebCalendarDaySummary(
    val date: String,
    val completedCount: Int,
    val taskCount: Int,
    val status: WebCalendarDayStatus,
)

@Serializable
data class WebCalendarPeriod(val startDate: String, val endDate: String, val title: String)

data class WebCalendarCell(val isoDate: String?, val gregorianDay: Int?)

data class WebTodayTask(val task: StoredTask, val section: WebTodaySection)

data class WebReaderTaskNeighbors(val previous: StoredTask?, val next: StoredTask?)

fun readerTaskNeighbors(tasks: List<StoredTask>, current: StoredTask): WebReaderTaskNeighbors {
    val learningTasks = tasks.asSequence()
        .filter { it.scheduleId == current.scheduleId && it.type == LearningTaskType.LEARNING.name }
        .sortedWith(compareBy<StoredTask>({ it.originalLearningDate }, { it.stableKey }, { it.id }))
        .toList()
    val currentIndex = learningTasks.indexOfFirst { it.id == current.id }.takeIf { it >= 0 }
        ?: learningTasks.indexOfFirst {
            it.originalLearningDate == current.originalLearningDate &&
                it.referenceEnglish == current.referenceEnglish && it.referenceHebrew == current.referenceHebrew
        }.takeIf { it >= 0 }
        ?: learningTasks.indexOfFirst {
            it.referenceEnglish == current.referenceEnglish && it.referenceHebrew == current.referenceHebrew
        }.takeIf { it >= 0 }
        ?: return WebReaderTaskNeighbors(null, null)
    return WebReaderTaskNeighbors(
        previous = learningTasks.getOrNull(currentIndex - 1),
        next = learningTasks.getOrNull(currentIndex + 1),
    )
}

fun todayTasks(tasks: List<StoredTask>, today: String, sortOrder: String, preferHebrew: Boolean): List<WebTodayTask> {
    val order = runCatching { WebTodaySortOrder.valueOf(sortOrder) }.getOrDefault(WebTodaySortOrder.SCHEDULED_FIRST)
    return tasks.asSequence()
        .filter { task ->
            task.dueDate <= today &&
                (task.dueDate == today || !task.completed || task.completionLocalDate == today)
        }
        .map { task ->
            WebTodayTask(
                task = task,
                section = when {
                    task.dueDate == today && task.type == LearningTaskType.LEARNING.name -> WebTodaySection.NEW_LEARNING
                    task.dueDate == today -> WebTodaySection.CHAZARAH_TODAY
                    task.completed -> WebTodaySection.COMPLETED_TODAY
                    task.type == LearningTaskType.LEARNING.name -> WebTodaySection.OVERDUE_LEARNING
                    else -> WebTodaySection.OVERDUE_CHAZARAH
                },
            )
        }
        .sortedWith(compareBy<WebTodayTask> { it.section.ordinal }.thenComparator { left, right ->
            compareTodayTasks(left.task, right.task, order, preferHebrew)
        })
        .toList()
}

private fun compareTodayTasks(left: StoredTask, right: StoredTask, order: WebTodaySortOrder, preferHebrew: Boolean): Int {
    val result = when (order) {
        WebTodaySortOrder.SCHEDULED_FIRST -> left.dueDate.compareTo(right.dueDate)
        WebTodaySortOrder.NEWEST_DUE_FIRST -> right.dueDate.compareTo(left.dueDate)
        WebTodaySortOrder.REFERENCE_ASCENDING,
        WebTodaySortOrder.REFERENCE_DESCENDING,
        -> compareReferenceLabels(left, right, preferHebrew)
    }
    val directed = if (order == WebTodaySortOrder.REFERENCE_DESCENDING) -result else result
    return directed.takeIf { it != 0 } ?: left.id.compareTo(right.id)
}

fun normalizedHebrewReference(english: String, hebrew: String): String =
    HebrewReferenceFormatter.normalize(english, hebrew)

private fun displayedReference(task: StoredTask, preferHebrew: Boolean): String =
    if (preferHebrew) normalizedHebrewReference(task.referenceEnglish, task.referenceHebrew).ifBlank { task.referenceEnglish }
    else task.referenceEnglish.ifBlank { task.referenceHebrew }

private fun compareReferenceLabels(left: StoredTask, right: StoredTask, preferHebrew: Boolean): Int {
    val leftDisplayed = displayedReference(left, preferHebrew)
    val rightDisplayed = displayedReference(right, preferHebrew)
    referenceTitle(leftDisplayed).compareTo(referenceTitle(rightDisplayed), ignoreCase = true).takeIf { it != 0 }?.let { return it }
    compareIntegerLists(NUMBER.findAll(left.referenceEnglish).map { it.value.toInt() }.toList(), NUMBER.findAll(right.referenceEnglish).map { it.value.toInt() }.toList())
        .takeIf { it != 0 }?.let { return it }
    compareIntegerLists(AMUD_SIDE.findAll(left.referenceEnglish).map { if (it.groupValues[1].equals("a", true)) 0 else 1 }.toList(), AMUD_SIDE.findAll(right.referenceEnglish).map { if (it.groupValues[1].equals("a", true)) 0 else 1 }.toList())
        .takeIf { it != 0 }?.let { return it }
    return naturalTextCompare(leftDisplayed, rightDisplayed)
}

private fun referenceTitle(label: String): String {
    val marker = REFERENCE_LOCATION_MARKER.find(label)?.range?.first ?: label.length
    return label.substring(0, marker).trim().trimEnd(',', '–', '-')
}

private fun compareIntegerLists(left: List<Int>, right: List<Int>): Int {
    repeat(minOf(left.size, right.size)) { index -> left[index].compareTo(right[index]).takeIf { it != 0 }?.let { return it } }
    return left.size.compareTo(right.size)
}

private fun naturalTextCompare(left: String, right: String): Int {
    val leftParts = NATURAL_PART.findAll(left.lowercase()).map { it.value }.toList()
    val rightParts = NATURAL_PART.findAll(right.lowercase()).map { it.value }.toList()
    repeat(minOf(leftParts.size, rightParts.size)) { index ->
        val leftPart = leftParts[index]
        val rightPart = rightParts[index]
        val comparison = if (leftPart.all(Char::isDigit) && rightPart.all(Char::isDigit)) leftPart.toLong().compareTo(rightPart.toLong()) else leftPart.compareTo(rightPart)
        if (comparison != 0) return comparison
    }
    return leftParts.size.compareTo(rightParts.size)
}

private val NUMBER = Regex("\\d+")
private val AMUD_SIDE = Regex("\\d+([ab])", RegexOption.IGNORE_CASE)
private val NATURAL_PART = Regex("\\d+|\\D+")
private val REFERENCE_LOCATION_MARKER = Regex(
    "(?i)\\s+(?:daf|page|perek|mishnah|siman|seif|chelek|דף|עמוד|פרק|משנה|סימן|סעיף|חלק)\\s+|\\s+\\d",
)

fun calendarDaySummaries(
    tasks: List<StoredTask>,
    scheduleId: String? = null,
    taskType: String? = null,
): Map<String, WebCalendarDaySummary> = tasks.asSequence()
    .filter { scheduleId == null || it.scheduleId == scheduleId }
    .filter { taskType == null || it.type == taskType }
    .groupBy { it.dueDate }
    .mapValues { (date, dateTasks) ->
        val completed = dateTasks.count { it.completed }
        WebCalendarDaySummary(
            date = date,
            completedCount = completed,
            taskCount = dateTasks.size,
            status = when {
                completed == 0 -> WebCalendarDayStatus.INCOMPLETE
                completed == dateTasks.size -> WebCalendarDayStatus.COMPLETE
                else -> WebCalendarDayStatus.PARTIAL
            },
        )
    }

fun calendarRangeCells(startDate: String, endDate: String): List<WebCalendarCell> {
    val start = requireNotNull(IsoDate.parse(startDate))
    val end = requireNotNull(IsoDate.parse(endDate))
    require(start <= end)
    val cells = MutableList(GregorianCalendar.dayOfWeek(start.year, start.month, start.day)) { WebCalendarCell(null, null) }
    var date = start
    while (date <= end) {
        cells += WebCalendarCell(date.toString(), date.day)
        date = date.plusDays(1)
    }
    while (cells.size % 7 != 0) cells += WebCalendarCell(null, null)
    return cells
}

fun completePastTasks(
    state: WebAppState,
    scheduleId: String,
    taskType: String,
    today: String,
    completedAt: String,
    zoneId: String,
): WebAppState = state.copy(
    tasks = state.tasks.map { task ->
        if (task.scheduleId == scheduleId && task.type == taskType && task.dueDate < today && !task.completed) {
            task.copy(
                completed = true,
                completedAt = completedAt,
                completionLocalDate = today,
                completionZoneId = zoneId,
                updatedAt = completedAt,
            )
        } else {
            task
        }
    },
)

/**
 * Regenerates only unfinished work scheduled for today or later. Completed and historical tasks
 * are immutable, matching Android's future-edit contract.
 */
fun editFutureSchedule(
    state: WebAppState,
    scheduleId: String,
    today: String,
    edit: WebFutureScheduleEdit,
    updatedAt: String,
): WebAppState {
    val todayDate = requireNotNull(IsoDate.parse(today))
    val startDate = requireNotNull(IsoDate.parse(edit.startDate))
    val targetDate = edit.targetCompletionDate?.let { requireNotNull(IsoDate.parse(it)) }
    require(startDate >= todayDate) { "Future start date cannot precede today" }
    require(targetDate == null || targetDate >= startDate) { "Completion date cannot precede the future start date" }
    require(targetDate != null || edit.dailyQuantity > 0) { "Daily quantity must be positive" }
    require(edit.selectedWeekdays.isNotEmpty() && edit.selectedWeekdays.all { it in 0..6 }) {
        "At least one valid weekday must be selected"
    }

    val schedule = requireNotNull(state.schedules.firstOrNull { it.id == scheduleId })
    val scheduleTasks = state.tasks.filter { it.scheduleId == scheduleId }
    val editableLearning = scheduleTasks.filter { task ->
        task.type == LearningTaskType.LEARNING.name && !task.completed && task.dueDate >= today
    }
    if (editableLearning.isEmpty()) return state

    val editableStableKeys = editableLearning.mapTo(mutableSetOf()) { it.stableKey }
    val editableReviewSources = editableLearning.mapTo(mutableSetOf()) {
        listOf(it.originalLearningDate, it.referenceEnglish, it.referenceHebrew)
    }
    val affectedWeeks = editableLearning.mapTo(mutableSetOf()) { task ->
        val learningDate = requireNotNull(IsoDate.parse(task.originalLearningDate))
        learningDate.minusDays(GregorianCalendar.dayOfWeek(learningDate.year, learningDate.month, learningDate.day))
    }
    val reviewsToReplace = scheduleTasks.filter { task ->
        if (task.type != LearningTaskType.CHAZARAH.name || task.completed || task.dueDate < today) {
            false
        } else if (
            task.reviewIdentity?.startsWith("oraysa:weekly") == true ||
            task.reviewIdentity?.startsWith("weekend:weekly") == true
        ) {
            val learningDate = requireNotNull(IsoDate.parse(task.originalLearningDate))
            learningDate.minusDays(GregorianCalendar.dayOfWeek(learningDate.year, learningDate.month, learningDate.day)) in affectedWeeks
        } else {
            editableStableKeys.any { learningKey -> task.stableKey.startsWith("review:$learningKey:") } ||
                listOf(task.originalLearningDate, task.referenceEnglish, task.referenceHebrew) in editableReviewSources
        }
    }

    val revision = schedule.generationRevision + 1
    val excludedDates = state.exclusions.asSequence()
        .filter { it.scheduleId == scheduleId }
        .mapNotNull { IsoDate.parse(it.date) }
        .toSet()
    val rules = SharedScheduleRules(edit.selectedWeekdays, excludedDates)
    val material = editableLearning.mapIndexed { index, task ->
        SharedMaterialUnit(
            id = "$scheduleId-edit-$revision-unit-$index",
            ordinal = index,
            labelEnglish = task.referenceEnglish,
            labelHebrew = task.referenceHebrew,
            quantity = task.quantity,
        )
    }
    val engine = SharedScheduleEngine()
    val learning = targetDate?.let { engine.generateByCompletionDate(material, startDate, it, rules) }
        ?: engine.generateByDailyQuantity(material, startDate, edit.dailyQuantity, rules)
    val additionalReviews = engine.generateChazarah(
        learningTasks = learning,
        dayOffsets = schedule.chazarahOffsets,
        repeatsAnnually = schedule.repeatsAnnually,
        rules = rules,
        annualReviewsThroughYear = startDate.year + if (schedule.repeatsAnnually) 10 else 0,
    )
    val weekendReviews = if (edit.includeWeekendChazarah) {
        if (schedule.presetId == "oraysa") engine.generateOfficialOraysaChazarah(learning, rules)
        else engine.generateWeekendChazarah(learning)
    } else {
        emptyList()
    }
    val replacements = (learning + weekendReviews + additionalReviews)
        .distinctBy { task ->
            listOf(task.type.name, task.originalLearningDate.toString(), task.plannedDate.toString(), task.material.labelEnglish)
        }
        .mapIndexed { index, task ->
            StoredTask(
                id = "$scheduleId-edit-$revision-${task.type.name.lowercase()}-${index + 1}",
                scheduleId = scheduleId,
                referenceEnglish = task.material.labelEnglish,
                referenceHebrew = task.material.labelHebrew,
                dueDate = task.plannedDate.toString(),
                type = task.type.name,
                stableKey = task.stableKey,
                materialType = schedule.materialType,
                quantity = task.material.quantity,
                originalLearningDate = task.originalLearningDate.toString(),
                reviewIdentity = task.reviewIdentity,
                generationRevision = revision,
                updatedAt = updatedAt,
            )
        }
    val removedIds = (editableLearning + reviewsToReplace).mapTo(mutableSetOf()) { it.id }
    val preservedTasks = state.tasks.filterNot { it.id in removedIds }
    val target = (preservedTasks.asSequence()
        .filter { it.scheduleId == scheduleId && it.type == LearningTaskType.LEARNING.name }
        .map { it.dueDate } + learning.asSequence().map { it.plannedDate.toString() })
        .maxOrNull()
    val updatedSchedule = schedule.copy(
        pace = if (targetDate == null) edit.dailyQuantity.coerceAtLeast(1) else 0,
        weekdays = edit.selectedWeekdays,
        startDate = edit.startDate,
        targetDate = target,
        officialOraysaChazarah = edit.includeWeekendChazarah,
        generationRevision = revision,
        updatedAt = updatedAt,
    )
    return state.copy(
        schedules = state.schedules.map { if (it.id == scheduleId) updatedSchedule else it },
        tasks = preservedTasks + replacements,
    )
}

data class WebPresetCatalogRefresh(
    val state: WebAppState,
    val scheduleId: String,
    val catalogVersion: String,
    val previousRevision: Int,
    val learningCount: Int,
    val reviewCount: Int,
    val firstChangedDate: String?,
    val previousReference: String?,
    val updatedReference: String?,
)

/** Rebuilds unfinished future preset work while keeping completed and historical tasks. */
fun previewPresetCatalogRefresh(
    state: WebAppState,
    scheduleId: String,
    today: String,
    updatedAt: String,
    program: SharedPresetProgram = requireNotNull(WebPresetCatalog.programs.firstOrNull { it.id == state.schedules.firstOrNull { schedule -> schedule.id == scheduleId }?.presetId }),
    catalogVersion: String = WebPresetCatalog.version,
): WebPresetCatalogRefresh {
    val todayDate = requireNotNull(IsoDate.parse(today))
    val schedule = requireNotNull(state.schedules.firstOrNull { it.id == scheduleId })
    require(!schedule.archived && schedule.presetId == program.id)
    val savedSequence = schedule.sourceType.removePrefix("PRESET:").substringAfterLast('-').toLongOrNull()
    val latestSequence = catalogVersion.substringAfterLast('-').toLongOrNull()
    require(savedSequence != null && latestSequence != null && latestSequence > savedSequence) {
        "This schedule has no newer catalog to apply"
    }
    val scheduleTasks = state.tasks.filter { it.scheduleId == scheduleId }
    require(scheduleTasks.none { it.dueDate >= today && it.completed }) {
        "Completed future tasks must be resolved before this schedule can be updated"
    }
    val oldLearning = scheduleTasks.filter { it.type == LearningTaskType.LEARNING.name }
        .sortedWith(compareBy({ it.dueDate }, { it.stableKey }))
    val futureLearning = oldLearning.filter { it.dueDate >= today }
    require(futureLearning.isNotEmpty()) { "This schedule has no unfinished future learning" }
    val lastHistorical = oldLearning.lastOrNull { it.dueDate < today }
    fun comparable(reference: String): String =
        (SefariaReferenceMapper.lookup(reference, schedule.materialType, schedule.presetId)
            as? SefariaTextLookup.Available)?.request?.reference ?: reference
    fun catalogIndex(reference: String): Int = program.units.indexOfFirst {
        it.english == reference || comparable(it.english) == comparable(reference)
    }
    val anchorIndex = catalogIndex(lastHistorical?.referenceEnglish ?: futureLearning.first().referenceEnglish)
    require(anchorIndex >= 0) { "The saved position cannot be matched to the current catalog" }
    val startIndex = anchorIndex + if (lastHistorical == null) 0 else 1
    require(startIndex in program.units.indices) { "The saved position cannot be matched to the current catalog" }
    val revision = schedule.generationRevision + 1
    val startDate = requireNotNull(IsoDate.parse(futureLearning.first().dueDate))
    val exclusions = state.exclusions.asSequence().filter { it.scheduleId == scheduleId }
        .mapNotNull { IsoDate.parse(it.date) }.toSet() + program.excludedDates
    val rules = SharedScheduleRules(schedule.weekdays, exclusions)
    val material = program.units.subList(startIndex, program.units.size).mapIndexed { index, unit ->
        SharedMaterialUnit("$scheduleId-catalog-$revision-unit-$index", index, unit.english, unit.hebrew)
    }
    val engine = SharedScheduleEngine()
    val learning = if (schedule.pace > 0) engine.generateByDailyQuantity(material, startDate, schedule.pace, rules)
    else {
        val target = requireNotNull(schedule.targetDate?.let(IsoDate::parse)) { "This schedule has no completion date" }
        require(target >= startDate) { "The completion date has passed" }
        engine.generateByCompletionDate(material, startDate, target, rules)
    }
    val additional = engine.generateChazarah(learning, schedule.chazarahOffsets,
        schedule.repeatsAnnually, rules, startDate.year + 10)
    fun week(date: IsoDate) = date.minusDays(GregorianCalendar.dayOfWeek(date.year, date.month, date.day))
    val firstWeek = week(startDate)
    val historicalInFirstWeek = oldLearning.filter { it.dueDate < today &&
        IsoDate.parse(it.dueDate)?.let(::week) == firstWeek
    }.mapIndexed { index, task ->
        val date = requireNotNull(IsoDate.parse(task.dueDate))
        SharedPlannedTask(task.stableKey, SharedMaterialUnit(task.stableKey, index,
            task.referenceEnglish, task.referenceHebrew, task.quantity), LearningTaskType.LEARNING,
            date, date)
    }
    val weekend = if (schedule.officialOraysaChazarah) {
        engine.generateWeekendChazarah(historicalInFirstWeek + learning).filter { it.plannedDate >= todayDate }
    } else emptyList()
    val daily = if (schedule.officialOraysaChazarah && schedule.presetId == "oraysa") {
        engine.generateOfficialOraysaChazarah(learning, rules).filterNot {
            it.reviewIdentity?.startsWith("weekend:weekly") == true
        }
    } else emptyList()
    val affectedWeeks = futureLearning.mapNotNullTo(mutableSetOf()) { IsoDate.parse(it.originalLearningDate)?.let(::week) }
    val futureLearningDates = futureLearning.mapTo(mutableSetOf()) { it.originalLearningDate }
    val reviewsToReplace = scheduleTasks.filter { task ->
        task.type == LearningTaskType.CHAZARAH.name && !task.completed && task.dueDate >= today && (
            ((task.reviewIdentity?.startsWith("weekend:weekly") == true ||
                task.reviewIdentity?.startsWith("oraysa:weekly") == true) &&
                IsoDate.parse(task.originalLearningDate)?.let(::week) in affectedWeeks) ||
                task.originalLearningDate in futureLearningDates
            )
    }
    val removedIds = (futureLearning + reviewsToReplace).mapTo(mutableSetOf()) { it.id }
    val preserved = state.tasks.filterNot { it.id in removedIds }
    val preservedKeys = preserved.asSequence().filter { it.scheduleId == scheduleId }.mapTo(mutableSetOf()) { it.stableKey }
    val replacements = (learning + daily + weekend + additional).distinctBy {
        listOf(it.type, it.originalLearningDate, it.plannedDate, it.material.labelEnglish, it.material.labelHebrew, it.reviewIdentity.reviewInterval())
    }.mapIndexed { index, planned ->
        StoredTask(
            id = "$scheduleId-catalog-$revision-${planned.type.name.lowercase()}-${index + 1}",
            scheduleId = scheduleId,
            referenceEnglish = planned.material.labelEnglish,
            referenceHebrew = planned.material.labelHebrew,
            dueDate = planned.plannedDate.toString(),
            type = planned.type.name,
            stableKey = planned.stableKey.let { if (it in preservedKeys) "$it:revision:$revision" else it },
            materialType = schedule.materialType,
            quantity = planned.material.quantity,
            originalLearningDate = planned.originalLearningDate.toString(),
            reviewIdentity = planned.reviewIdentity,
            generationRevision = revision,
            updatedAt = updatedAt,
        )
    }
    val oldByDate = futureLearning.groupBy { it.dueDate }
    val newByDate = learning.groupBy { it.plannedDate.toString() }
    val changedDate = (oldByDate.keys + newByDate.keys).sorted().firstOrNull { date ->
        oldByDate[date].orEmpty().map { comparable(it.referenceEnglish) } !=
            newByDate[date].orEmpty().map { comparable(it.material.labelEnglish) }
    }
    val target = (oldLearning.asSequence().filter { it.dueDate < today }.map { it.dueDate } +
        learning.asSequence().map { it.plannedDate.toString() }).maxOrNull()
    val updatedSchedule = schedule.copy(sourceType = "PRESET:$catalogVersion", targetDate = target,
        generationRevision = revision, updatedAt = updatedAt)
    val result = state.copy(schedules = state.schedules.map { if (it.id == scheduleId) updatedSchedule else it },
        tasks = preserved + replacements)
    return WebPresetCatalogRefresh(result, scheduleId, catalogVersion, schedule.generationRevision, learning.size,
        replacements.count { it.type == LearningTaskType.CHAZARAH.name }, changedDate,
        changedDate?.let { oldByDate[it]?.firstOrNull()?.referenceEnglish },
        changedDate?.let { newByDate[it]?.firstOrNull()?.material?.labelEnglish })
}

private fun canonicalMaterialType(value: String): CanonicalMaterialType = when (value.lowercase()) {
    "gemara", "daf" -> CanonicalMaterialType.DAF
    "amud" -> CanonicalMaterialType.AMUD
    "mishnah", "mishnayos" -> CanonicalMaterialType.MISHNAH
    "perek", "perakim" -> CanonicalMaterialType.PEREK
    "page" -> CanonicalMaterialType.PAGE
    "seif" -> CanonicalMaterialType.SEIF
    "siman", "kitzur" -> CanonicalMaterialType.SIMAN
    else -> CanonicalMaterialType.CUSTOM_UNIT
}

interface BrowserStore {
    fun load(): WebAppState
    fun save(state: WebAppState)
    fun loadTodayExpansion(fallback: WebTodayExpansionState): WebTodayExpansionState
    fun saveTodayExpansion(state: WebTodayExpansionState)
    fun currentLocalDate(): String
    fun hebrewDateLabel(date: String, hebrewUi: Boolean): String
    fun hebrewDayLabel(date: String, hebrewUi: Boolean): String
    fun hebrewCalendarPeriod(date: String, hebrewUi: Boolean): WebCalendarPeriod
    fun currentInstant(): String
    fun currentZoneId(): String
    fun exportBackup(state: WebAppState)
    fun requestBackupImport()
    fun consumeBackupImport(): BackupImportResult
    fun printSchedule(state: WebAppState, dayCount: Int)
    fun updateDueBadge(state: WebAppState, today: String)
    fun requestReminderPermission()
    fun updateBrowserReminder(state: WebAppState, today: String)
    fun refreshPresetCatalog()
    fun readCachedText(cacheKey: String): String?
    fun cacheText(cacheKey: String, raw: String)
    suspend fun fetchSefariaText(request: SefariaTextRequest): String
    fun readMishnahBerurahScan(chelek: Int): LocalPdfScan? = null
    fun chooseMishnahBerurahScan(chelek: Int, ordinal: Int) = Unit
    fun alignMishnahBerurahScan(chelek: Int, ordinal: Int, pdfPage: Int) = Unit
    fun openMishnahBerurahScan(chelek: Int, pdfPage: Int) = Unit
}

@Serializable
data class LocalPdfScan(
    val fileName: String,
    val anchorOrdinal: Int,
    val anchorPdfPage: Int = 0,
    val calibrated: Boolean = false,
) {
    fun resolvedPage(ordinal: Int): Int = (anchorPdfPage + ordinal - anchorOrdinal).coerceAtLeast(0)
}

@Serializable
data class CloudAccountState(
    val configured: Boolean,
    val email: String? = null,
    val status: String? = null,
    val conflict: Boolean = false,
    val syncing: Boolean = false,
)

interface CloudAccount {
    fun state(): CloudAccountState
    fun signIn(email: String, password: String)
    fun createAccount(email: String, password: String)
    fun sync(state: WebAppState)
    fun useCloudCopy()
    fun replaceCloudCopy(state: WebAppState)
    fun signOut()
}
