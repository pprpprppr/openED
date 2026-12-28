package org.opened.app.core.database.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import org.opened.app.core.database.entity.StudyPathEntity
import org.opened.app.core.database.model.StudyPathSummary
import org.opened.app.core.database.model.StudyPathWithModules

@Dao
interface StudyPathDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(path: StudyPathEntity)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(path: StudyPathEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(paths: List<StudyPathEntity>)

    @Update
    suspend fun update(path: StudyPathEntity)

    @Transaction
    suspend fun upsertSafe(path: StudyPathEntity) {
        if (insertIgnore(path) == -1L) {
            update(path)
        }
    }

    @Transaction
    suspend fun upsertAllSafe(paths: List<StudyPathEntity>) {
        paths.forEach { upsertSafe(it) }
    }

    @Delete
    suspend fun delete(path: StudyPathEntity)

    @Query("DELETE FROM study_paths WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT * FROM study_paths ORDER BY updatedAt DESC")
    fun getAllPathsFlow(): Flow<List<StudyPathEntity>>

    @Query("""
        SELECT s.*,
               COUNT(DISTINCT m.id) AS totalModules,
               COUNT(DISTINCT c.id) AS totalChapters,
               COALESCE(COUNT(DISTINCT CASE WHEN c.status = 'COMPLETED' THEN c.id END), 0) AS completedChapters
        FROM study_paths s
        LEFT JOIN modules m ON m.pathId = s.id
        LEFT JOIN chapters c ON c.pathId = s.id
        GROUP BY s.id
        ORDER BY s.updatedAt DESC
    """)
    fun getStudyPathSummariesFlow(): Flow<List<StudyPathSummary>>

    @Query("""
        SELECT s.*,
               COUNT(DISTINCT m.id) AS totalModules,
               COUNT(DISTINCT c.id) AS totalChapters,
               COALESCE(COUNT(DISTINCT CASE WHEN c.status = 'COMPLETED' THEN c.id END), 0) AS completedChapters
        FROM study_paths s
        LEFT JOIN modules m ON m.pathId = s.id
        LEFT JOIN chapters c ON c.pathId = s.id
        GROUP BY s.id
        ORDER BY s.updatedAt DESC
    """)
    suspend fun getStudyPathSummaries(): List<StudyPathSummary>

    @Transaction
    @Query("SELECT * FROM study_paths ORDER BY updatedAt DESC")
    fun getAllPathsWithModulesFlow(): Flow<List<StudyPathWithModules>>

    @Transaction
    @Query("SELECT * FROM study_paths WHERE id = :pathId")
    fun getPathWithModulesFlow(pathId: String): Flow<StudyPathWithModules?>

    @Transaction
    @Query("SELECT * FROM study_paths WHERE id = :pathId")
    suspend fun getPathWithModules(pathId: String): StudyPathWithModules?

    @Query("SELECT * FROM study_paths WHERE id = :pathId")
    suspend fun getById(pathId: String): StudyPathEntity?

    @Query("UPDATE study_paths SET progress = :progress, updatedAt = :updatedAt WHERE id = :pathId")
    suspend fun updateProgress(pathId: String, progress: Float, updatedAt: Long = System.currentTimeMillis())

    @Query("SELECT * FROM study_paths")
    suspend fun getAllForExport(): List<StudyPathEntity>

    @Query("DELETE FROM study_paths")
    suspend fun clearAll()
}
