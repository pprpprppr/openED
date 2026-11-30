package org.opened.app.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow
import org.opened.app.core.database.entity.AiUsageLogEntity

@Dao
interface AiUsageDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: AiUsageLogEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(logs: List<AiUsageLogEntity>)

    @Query("SELECT * FROM ai_usage_logs ORDER BY timestamp DESC")
    fun getAllLogsFlow(): Flow<List<AiUsageLogEntity>>

    @Query("SELECT * FROM ai_usage_logs ORDER BY timestamp DESC")
    suspend fun getAllLogs(): List<AiUsageLogEntity>

    @Query("SELECT * FROM ai_usage_logs WHERE testId = :testId ORDER BY timestamp DESC")
    fun getLogsForTestFlow(testId: String): Flow<List<AiUsageLogEntity>>

    @Query("DELETE FROM ai_usage_logs")
    suspend fun clearAll()
}
