package edu.utp.evchargemanager.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** DAO del historial de cargas. */
@Dao
interface ChargeSessionDao {

    @Query("SELECT * FROM charge_sessions ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<ChargeSessionEntity>>

    @Insert
    suspend fun insert(session: ChargeSessionEntity): Long

    @Query("DELETE FROM charge_sessions WHERE id = :sessionId")
    suspend fun delete(sessionId: Int)

    @Query("DELETE FROM charge_sessions")
    suspend fun deleteAll()
}
