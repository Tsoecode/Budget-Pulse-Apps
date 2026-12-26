package com.arb.listener.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CapturedLogDao {

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(log: CapturedLogEntity): Long

    @Query("SELECT * FROM captured_notification_logs ORDER BY post_time DESC, id DESC")
    fun observeAll(): Flow<List<CapturedLogEntity>>

    @Query("SELECT * FROM captured_notification_logs WHERE processed_by_host = 0 ORDER BY post_time ASC, id ASC")
    fun observeUnprocessed(): Flow<List<CapturedLogEntity>>

    @Query("SELECT * FROM captured_notification_logs WHERE processed_by_host = 0 ORDER BY post_time ASC, id ASC")
    suspend fun getUnprocessed(): List<CapturedLogEntity>

    @Query("SELECT * FROM captured_notification_logs WHERE processed_by_host = 1 ORDER BY post_time DESC, id DESC LIMIT :limit")
    suspend fun getRecentProcessed(limit: Int): List<CapturedLogEntity>

    @Query("SELECT COUNT(*) FROM captured_notification_logs WHERE dedup_hash = :dedupHash AND captured_at >= :sinceMillis")
    suspend fun countRecentHash(dedupHash: String, sinceMillis: Long): Int

    @Query("UPDATE captured_notification_logs SET processed_by_host = 1 WHERE id = :id")
    suspend fun markProcessed(id: Long)

    @Query("DELETE FROM captured_notification_logs WHERE captured_at < :cutoffMillis")
    suspend fun deleteOlderThan(cutoffMillis: Long): Int

    @Query("DELETE FROM captured_notification_logs")
    suspend fun deleteAll(): Int
}
