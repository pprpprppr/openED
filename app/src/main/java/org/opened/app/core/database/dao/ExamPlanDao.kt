package org.opened.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.opened.app.core.database.entity.ExamPlanEntity
import org.opened.app.core.database.entity.StudyPlanTaskEntity

@Dao
interface ExamPlanDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlan(plan: ExamPlanEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertPlanIgnore(plan: ExamPlanEntity): Long

    @Update
    suspend fun updatePlan(plan: ExamPlanEntity)

    @Transaction
    suspend fun upsertPlanSafe(plan: ExamPlanEntity) {
        if (insertPlanIgnore(plan) == -1L) {
            updatePlan(plan)
        }
    }

    @Transaction
    suspend fun upsertPlansSafe(plans: List<ExamPlanEntity>) {
        plans.forEach { upsertPlanSafe(it) }
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlans(plans: List<ExamPlanEntity>)

    @Query("SELECT * FROM exam_plans ORDER BY targetExamDateMillis ASC")
    fun getAllPlansFlow(): Flow<List<ExamPlanEntity>>

    @Query("SELECT * FROM exam_plans ORDER BY targetExamDateMillis ASC")
    suspend fun getAllPlans(): List<ExamPlanEntity>

    @Query("SELECT * FROM exam_plans WHERE id = :id LIMIT 1")
    suspend fun getPlanById(id: String): ExamPlanEntity?

    @Query("DELETE FROM exam_plans WHERE id = :id")
    suspend fun deletePlan(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: StudyPlanTaskEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTasks(tasks: List<StudyPlanTaskEntity>)

    @Query("SELECT * FROM study_plan_tasks WHERE planId = :planId ORDER BY scheduledDateMillis ASC, orderIndex ASC")
    fun getTasksForPlanFlow(planId: String): Flow<List<StudyPlanTaskEntity>>

    @Query("SELECT * FROM study_plan_tasks ORDER BY scheduledDateMillis ASC, orderIndex ASC")
    fun getAllTasksFlow(): Flow<List<StudyPlanTaskEntity>>

    @Query("SELECT * FROM study_plan_tasks ORDER BY scheduledDateMillis ASC, orderIndex ASC")
    suspend fun getAllTasks(): List<StudyPlanTaskEntity>

    @Query("DELETE FROM study_plan_tasks WHERE planId = :planId")
    suspend fun deleteTasksForPlan(planId: String)

    @Query("DELETE FROM study_plan_tasks")
    suspend fun clearAllTasks()

    @Query("DELETE FROM exam_plans")
    suspend fun clearAllPlans()
}
