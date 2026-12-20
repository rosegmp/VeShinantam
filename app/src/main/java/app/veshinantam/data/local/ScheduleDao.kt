package app.veshinantam.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import app.veshinantam.domain.model.ScheduleState
import app.veshinantam.domain.model.TaskType
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

@Dao
interface ScheduleDao {
    @Query("SELECT * FROM schedules ORDER BY createdAt")
    suspend fun getAllSchedules(): List<ScheduleEntity>

    @Query("SELECT * FROM schedule_exclusions ORDER BY scheduleId, date")
    suspend fun getAllExclusions(): List<ScheduleExclusionEntity>

    @Query("SELECT * FROM tasks ORDER BY scheduleId, plannedDate, type, stableKey")
    suspend fun getAllTasks(): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE id > :afterId ORDER BY id LIMIT :limit")
    suspend fun getTasksPage(afterId: String, limit: Int): List<TaskEntity>

    @Query("SELECT * FROM progress_goals ORDER BY kind")
    suspend fun getAllProgressGoals(): List<ProgressGoalEntity>

    @Query("SELECT * FROM schedules ORDER BY createdAt")
    fun observeSchedules(): Flow<List<ScheduleEntity>>

    @Query("SELECT * FROM schedule_exclusions ORDER BY date")
    fun observeExclusions(): Flow<List<ScheduleExclusionEntity>>

    @Query("SELECT * FROM schedules WHERE id = :scheduleId")
    suspend fun getSchedule(scheduleId: String): ScheduleEntity?

    @Query("SELECT * FROM schedules WHERE state = 'ACTIVE' AND missedWorkBehavior = 'SHIFT_FORWARD'")
    suspend fun getActiveShiftForwardSchedules(): List<ScheduleEntity>

    @Query("SELECT * FROM schedule_exclusions WHERE scheduleId = :scheduleId ORDER BY date")
    suspend fun getExclusions(scheduleId: String): List<ScheduleExclusionEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertExclusion(exclusion: ScheduleExclusionEntity)

    @Query("DELETE FROM schedule_exclusions WHERE scheduleId = :scheduleId AND date = :date")
    suspend fun deleteExclusion(scheduleId: String, date: LocalDate)

    @Query("SELECT * FROM tasks WHERE scheduleId = :scheduleId AND type = 'LEARNING' ORDER BY plannedDate, stableKey")
    suspend fun getLearningTasks(scheduleId: String): List<TaskEntity>

    @Query("SELECT * FROM tasks WHERE scheduleId = :scheduleId AND type = 'LEARNING' ORDER BY plannedDate, stableKey")
    fun observeLearningTasks(scheduleId: String): Flow<List<TaskEntity>>

    @Query("SELECT * FROM tasks WHERE scheduleId = :scheduleId ORDER BY plannedDate, type, stableKey")
    suspend fun getTasks(scheduleId: String): List<TaskEntity>

    @Query("UPDATE tasks SET plannedDate = :plannedDate WHERE id = :taskId AND completedAt IS NULL AND type = 'LEARNING'")
    suspend fun updateLearningTaskDate(taskId: String, plannedDate: LocalDate)

    @Query("UPDATE schedules SET targetDate = (SELECT MAX(plannedDate) FROM tasks WHERE scheduleId = :scheduleId AND type = 'LEARNING') WHERE id = :scheduleId")
    suspend fun refreshScheduleTargetDate(scheduleId: String)

    @Transaction
    suspend fun applyLearningDateUpdates(scheduleId: String, updates: List<TaskDateUpdate>) {
        updates.forEach { updateLearningTaskDate(it.taskId, it.plannedDate) }
        if (updates.isNotEmpty()) refreshScheduleTargetDate(scheduleId)
    }

    @Query("UPDATE schedules SET state = :state WHERE id = :scheduleId")
    suspend fun updateScheduleState(scheduleId: String, state: ScheduleState)

    @Query("DELETE FROM schedules WHERE id = :scheduleId")
    suspend fun deleteSchedule(scheduleId: String)

    @Query(
        """
        SELECT * FROM tasks
        WHERE plannedDate <= :today
          AND scheduleId IN (SELECT id FROM schedules WHERE state = 'ACTIVE')
        ORDER BY scheduleId, plannedDate, type, stableKey
        """,
    )
    fun observeTasksThrough(today: LocalDate): Flow<List<TaskEntity>>

    @Query(
        """
        SELECT
          tasks.id AS taskId,
          schedules.id AS scheduleId,
          schedules.nameEnglish AS scheduleNameEnglish,
          schedules.nameHebrew AS scheduleNameHebrew,
          schedules.createdAt AS scheduleCreatedAt,
          tasks.type AS type,
          tasks.labelEnglish AS labelEnglish,
          tasks.labelHebrew AS labelHebrew,
          tasks.materialType AS materialType,
          schedules.presetId AS presetId,
          tasks.plannedDate AS plannedDate,
          tasks.originalLearningDate AS originalLearningDate,
          tasks.completedAt AS completedAt
        FROM tasks
        INNER JOIN schedules ON schedules.id = tasks.scheduleId
        WHERE schedules.state = 'ACTIVE'
          AND tasks.plannedDate <= :today
          AND (
            tasks.plannedDate = :today
            OR tasks.completedAt IS NULL
            OR tasks.completionLocalDate = :today
          )
        ORDER BY schedules.createdAt, tasks.plannedDate, tasks.type, tasks.stableKey
        """,
    )
    fun observeTodayTasks(today: LocalDate): Flow<List<TodayTaskRow>>

    @Query(
        """
        SELECT
          tasks.id AS taskId,
          schedules.id AS scheduleId,
          schedules.nameEnglish AS scheduleNameEnglish,
          schedules.nameHebrew AS scheduleNameHebrew,
          schedules.createdAt AS scheduleCreatedAt,
          tasks.type AS type,
          tasks.labelEnglish AS labelEnglish,
          tasks.labelHebrew AS labelHebrew,
          tasks.materialType AS materialType,
          schedules.presetId AS presetId,
          tasks.plannedDate AS plannedDate,
          tasks.originalLearningDate AS originalLearningDate,
          tasks.completedAt AS completedAt
        FROM tasks
        INNER JOIN schedules ON schedules.id = tasks.scheduleId
        WHERE tasks.plannedDate BETWEEN :fromDate AND :toDate
        ORDER BY tasks.plannedDate, schedules.createdAt, tasks.type, tasks.stableKey
        """,
    )
    fun observeCalendarTasks(fromDate: LocalDate, toDate: LocalDate): Flow<List<TodayTaskRow>>

    @Query(
        """
        SELECT
          tasks.id AS taskId,
          schedules.id AS scheduleId,
          schedules.nameEnglish AS scheduleNameEnglish,
          schedules.nameHebrew AS scheduleNameHebrew,
          schedules.createdAt AS scheduleCreatedAt,
          tasks.type AS type,
          tasks.labelEnglish AS labelEnglish,
          tasks.labelHebrew AS labelHebrew,
          tasks.materialType AS materialType,
          schedules.presetId AS presetId,
          tasks.plannedDate AS plannedDate,
          tasks.originalLearningDate AS originalLearningDate,
          tasks.completedAt AS completedAt
        FROM tasks
        INNER JOIN schedules ON schedules.id = tasks.scheduleId
        WHERE schedules.state = 'ACTIVE'
          AND tasks.plannedDate <= :toDate
          AND (tasks.plannedDate >= :fromDate OR tasks.completedAt IS NULL)
        ORDER BY tasks.plannedDate, schedules.createdAt, tasks.type, tasks.stableKey
        """,
    )
    suspend fun getPrintableTasks(fromDate: LocalDate, toDate: LocalDate): List<TodayTaskRow>

    @Query(
        """
        SELECT
          tasks.id AS taskId,
          schedules.id AS scheduleId,
          schedules.state AS scheduleState,
          tasks.type AS type,
          tasks.quantity AS quantity,
          tasks.plannedDate AS plannedDate,
          tasks.completedAt AS completedAt
        FROM tasks
        INNER JOIN schedules ON schedules.id = tasks.scheduleId
        WHERE schedules.state != 'ARCHIVED'
        ORDER BY tasks.plannedDate, tasks.stableKey
        """,
    )
    fun observeProgressTasks(): Flow<List<ProgressTaskRow>>

    @Query("SELECT * FROM progress_goals ORDER BY kind")
    fun observeProgressGoals(): Flow<List<ProgressGoalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertProgressGoals(goals: List<ProgressGoalEntity>)

    @Query("DELETE FROM progress_goals")
    suspend fun deleteProgressGoals()

    @Transaction
    suspend fun replaceProgressGoals(goals: List<ProgressGoalEntity>) {
        deleteProgressGoals()
        if (goals.isNotEmpty()) insertProgressGoals(goals)
    }

    @Query(
        """
        SELECT
          COALESCE(SUM(CASE WHEN type = 'LEARNING' THEN 1 ELSE 0 END), 0) AS learningCount,
          COALESCE(SUM(CASE WHEN type = 'CHAZARAH' THEN 1 ELSE 0 END), 0) AS chazarahCount
        FROM tasks
        WHERE plannedDate <= :today
          AND completedAt IS NULL
          AND scheduleId IN (SELECT id FROM schedules WHERE state = 'ACTIVE')
        """,
    )
    suspend fun dueCounts(today: LocalDate): DueCounts

    @Query(
        """
        SELECT
          schedules.nameEnglish AS scheduleNameEnglish,
          schedules.nameHebrew AS scheduleNameHebrew,
          tasks.type AS type,
          tasks.labelEnglish AS labelEnglish,
          tasks.labelHebrew AS labelHebrew,
          tasks.plannedDate AS plannedDate
        FROM tasks
        INNER JOIN schedules ON schedules.id = tasks.scheduleId
        WHERE schedules.state = 'ACTIVE'
          AND tasks.plannedDate <= :today
          AND tasks.completedAt IS NULL
        ORDER BY tasks.plannedDate DESC, tasks.type, schedules.createdAt, tasks.stableKey
        """,
    )
    suspend fun widgetTasks(today: LocalDate): List<WidgetTaskRow>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSchedule(schedule: ScheduleEntity)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertTasks(tasks: List<TaskEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertExclusions(exclusions: List<ScheduleExclusionEntity>)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertGoalsForRestore(goals: List<ProgressGoalEntity>)

    @Query("DELETE FROM schedules")
    suspend fun deleteAllSchedules()

    @Query("DELETE FROM progress_goals")
    suspend fun deleteAllGoalsForRestore()

    @Transaction
    suspend fun replaceAllData(
        schedules: List<ScheduleEntity>,
        exclusions: List<ScheduleExclusionEntity>,
        tasks: List<TaskEntity>,
        goals: List<ProgressGoalEntity>,
    ) {
        deleteAllSchedules()
        deleteAllGoalsForRestore()
        schedules.forEach { insertSchedule(it) }
        if (exclusions.isNotEmpty()) insertExclusions(exclusions)
        if (tasks.isNotEmpty()) insertTasks(tasks)
        if (goals.isNotEmpty()) insertGoalsForRestore(goals)
    }

    @Update
    suspend fun updateSchedule(schedule: ScheduleEntity)

    @Query("DELETE FROM tasks WHERE id IN (:taskIds)")
    suspend fun deleteTasks(taskIds: List<String>)

    @Query("""
        SELECT tasks.* FROM tasks INNER JOIN schedules ON tasks.scheduleId = schedules.id
        WHERE schedules.presetId = 'oraysa' AND tasks.type = 'CHAZARAH'
          AND tasks.reviewIdentity IN ('oraysa:daily', 'day:1')
    """)
    suspend fun getOraysaDailyReviews(): List<TaskEntity>

    @Query("DELETE FROM sync_outbox WHERE entityType = 'TASK' AND entityId IN (:taskIds)")
    suspend fun deletePendingTaskMutations(taskIds: List<String>)

    @Transaction
    suspend fun repairOraysaReviews(): Boolean {
        val pairs = getOraysaDailyReviews().oraysaReviewPairs()
        if (pairs.isEmpty()) return false
        for ((official, interval) in pairs) {
            if (official.completedAt == null && interval.completedAt != null) {
                upsertSyncedTask(official.withReviewCompletion(interval))
            }
        }
        pairs.map { it.second.id }.chunked(900).forEach { ids ->
            deletePendingTaskMutations(ids)
            deleteTasks(ids)
        }
        return true
    }

    @Transaction
    suspend fun replaceFuturePlan(
        schedule: ScheduleEntity,
        taskIdsToDelete: List<String>,
        replacementTasks: List<TaskEntity>,
    ) {
        updateSchedule(schedule)
        // SQLite limits the number of bound variables in one statement. A full preset
        // can have tens of thousands of learning and review tasks to replace.
        taskIdsToDelete.chunked(900).forEach { deleteTasks(it) }
        if (replacementTasks.isNotEmpty()) insertTasks(replacementTasks)
    }

    @Query(
        """
        UPDATE tasks
        SET completedAt = :completedAt,
            completionLocalDate = :completionLocalDate,
            completionZoneId = :zoneId
        WHERE id = :taskId
        """,
    )
    suspend fun updateCompletion(
        taskId: String,
        completedAt: Instant?,
        completionLocalDate: LocalDate?,
        zoneId: String?,
    )

    @Query(
        """
        UPDATE tasks
        SET completedAt = :completedAt,
            completionLocalDate = :completionLocalDate,
            completionZoneId = :zoneId
        WHERE scheduleId = :scheduleId
          AND type = :taskType
          AND plannedDate < :today
          AND completedAt IS NULL
        """,
    )
    suspend fun completePastTasks(
        scheduleId: String,
        taskType: TaskType,
        today: LocalDate,
        completedAt: Instant,
        completionLocalDate: LocalDate,
        zoneId: String,
    ): Int

    @Transaction
    suspend fun createSchedule(schedule: ScheduleEntity, tasks: List<TaskEntity>) {
        insertSchedule(schedule)
        insertTasks(tasks)
    }

    @Query("SELECT * FROM sync_outbox ORDER BY createdAt, entityType, entityId")
    suspend fun getSyncOutbox(): List<SyncOutboxEntity>

    @Query("SELECT * FROM sync_outbox WHERE entityType = :entityType AND entityId = :entityId")
    suspend fun getSyncOutbox(entityType: String, entityId: String): SyncOutboxEntity?

    @Query("SELECT * FROM sync_outbox WHERE entityType = :entityType AND entityId IN (:entityIds)")
    suspend fun getSyncOutbox(entityType: String, entityIds: List<String>): List<SyncOutboxEntity>

    @Upsert
    suspend fun upsertSyncOutbox(value: SyncOutboxEntity)

    @Query("DELETE FROM sync_outbox WHERE entityType = :entityType AND entityId = :entityId AND mutationId = :mutationId")
    suspend fun deleteSyncOutbox(entityType: String, entityId: String, mutationId: String): Int

    @Query("DELETE FROM sync_outbox WHERE mutationId IN (:mutationIds)")
    suspend fun deleteSyncOutboxMutations(mutationIds: List<String>): Int

    @Query("UPDATE sync_outbox SET baseRevision = :revision WHERE entityType = :entityType AND entityId = :entityId")
    suspend fun updateSyncOutboxBaseRevision(entityType: String, entityId: String, revision: Long)

    @Query("SELECT * FROM sync_shadow")
    suspend fun getSyncShadows(): List<SyncShadowEntity>

    @Query("SELECT * FROM sync_shadow WHERE entityType = :entityType AND entityId = :entityId")
    suspend fun getSyncShadow(entityType: String, entityId: String): SyncShadowEntity?

    @Query("SELECT * FROM sync_shadow WHERE entityType = :entityType AND entityId IN (:entityIds)")
    suspend fun getSyncShadows(entityType: String, entityIds: List<String>): List<SyncShadowEntity>

    @Query(
        """
        SELECT * FROM sync_shadow AS shadow
        WHERE shadow.deleted = 0 AND (
            (shadow.entityType = 'SCHEDULE' AND NOT EXISTS (
                SELECT 1 FROM schedules WHERE schedules.id = shadow.entityId
            )) OR
            (shadow.entityType = 'TASK' AND NOT EXISTS (
                SELECT 1 FROM tasks WHERE tasks.id = shadow.entityId
            )) OR
            (shadow.entityType = 'EXCLUSION' AND NOT EXISTS (
                SELECT 1 FROM schedule_exclusions
                WHERE schedule_exclusions.scheduleId || ':' || schedule_exclusions.date = shadow.entityId
            )) OR
            (shadow.entityType = 'GOAL' AND NOT EXISTS (
                SELECT 1 FROM progress_goals WHERE progress_goals.kind = shadow.entityId
            ))
        )
        """,
    )
    suspend fun getMissingLocalSyncShadows(): List<SyncShadowEntity>

    @Upsert
    suspend fun upsertSyncShadow(value: SyncShadowEntity)

    @Query("SELECT longValue FROM sync_metadata WHERE `key` = :key")
    suspend fun getSyncMetadata(key: String): Long?

    @Upsert
    suspend fun upsertSyncMetadata(value: SyncMetadataEntity)

    @Query("DELETE FROM sync_outbox")
    suspend fun clearSyncOutbox()

    @Query("DELETE FROM sync_shadow")
    suspend fun clearSyncShadows()

    @Query("DELETE FROM sync_metadata")
    suspend fun clearSyncMetadata()

    @Transaction
    suspend fun clearSyncState() {
        clearSyncOutbox()
        clearSyncShadows()
        clearSyncMetadata()
    }

    @Upsert
    suspend fun upsertSyncedSchedule(value: ScheduleEntity)

    @Upsert
    suspend fun upsertSyncedTask(value: TaskEntity)

    @Query("""
        SELECT tasks.* FROM tasks INNER JOIN schedules ON schedules.id = tasks.scheduleId
        WHERE schedules.presetId = 'oraysa' AND tasks.scheduleId = :scheduleId
          AND tasks.stableKey = :stableKey AND tasks.type = 'CHAZARAH'
    """)
    suspend fun getOraysaReviewByKey(scheduleId: String, stableKey: String): TaskEntity?

    @Transaction
    suspend fun importDailyReview(value: TaskEntity) {
        // Older web refreshes gave both reviews the same key. Keep both IDs until the
        // whole sync has arrived so a later completion or deletion is applied first.
        val existing = getOraysaReviewByKey(value.scheduleId, value.stableKey)
        if (existing != null && existing.id != value.id) {
            val pair = listOf(existing, value).oraysaReviewPairs().singleOrNull()
            if (pair != null) {
                val (official, interval) = pair
                upsertSyncedTask(interval.copy(stableKey = "${interval.stableKey}:duplicate:${interval.id}"))
                if (official.id == value.id) upsertSyncedTask(official)
                return
            }
        }
        upsertSyncedTask(value)
    }

    @Upsert
    suspend fun upsertSyncedExclusion(value: ScheduleExclusionEntity)

    @Upsert
    suspend fun upsertSyncedGoal(value: ProgressGoalEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteSyncedTask(id: String)

    @Query("DELETE FROM schedule_exclusions WHERE scheduleId = :scheduleId AND date = :date")
    suspend fun deleteSyncedExclusion(scheduleId: String, date: LocalDate)

    @Query("DELETE FROM progress_goals WHERE kind = :kind")
    suspend fun deleteSyncedGoal(kind: String)
}
