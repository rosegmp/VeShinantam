package app.veshinantam.data.local

import app.veshinantam.domain.model.TaskType
import app.veshinantam.shared.OraysaReviewKey
import app.veshinantam.shared.findOraysaReviewPairs

internal fun List<TaskEntity>.oraysaReviewPairs() =
    findOraysaReviewPairs(this, TaskEntity::reviewIdentity) {
        OraysaReviewKey(
            it.scheduleId, it.originalLearningDate.toString(), it.plannedDate.toString(),
            it.labelEnglish, it.labelHebrew,
        )
    }

internal fun TaskEntity.withReviewCompletion(interval: TaskEntity) = copy(
    completedAt = interval.completedAt,
    completionLocalDate = interval.completionLocalDate,
    completionZoneId = interval.completionZoneId,
)

// Old web backups may give the pair identical stable keys. Merge before Room validates uniqueness.
internal fun List<TaskEntity>.repairOraysaReviews(schedules: List<ScheduleEntity>): List<TaskEntity> {
    val oraysa = schedules.filter { it.presetId == "oraysa" }.mapTo(mutableSetOf()) { it.id }
    if (oraysa.isEmpty()) return this
    val pairs = filter { it.scheduleId in oraysa && it.type == TaskType.CHAZARAH }.oraysaReviewPairs()
    if (pairs.isEmpty()) return this
    val duplicates = pairs.mapTo(mutableSetOf()) { it.second.id }
    val updated = pairs.filter { (official, interval) -> official.completedAt == null && interval.completedAt != null }
        .associate { (official, interval) -> official.id to official.withReviewCompletion(interval) }
    return mapNotNull { if (it.id in duplicates) null else updated[it.id] ?: it }
}
