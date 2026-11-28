package edu.utp.evchargemanager.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** DAO del historial de cargas. Todas las consultas se filtran por el usuario activo. */
@Dao
interface ChargeSessionDao {

    @Query("SELECT * FROM charge_sessions WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeAll(userId: Int): Flow<List<ChargeSessionEntity>>

    @Insert
    suspend fun insert(session: ChargeSessionEntity): Long

    @Query("DELETE FROM charge_sessions WHERE id = :sessionId AND userId = :userId")
    suspend fun delete(userId: Int, sessionId: Int)

    @Query("DELETE FROM charge_sessions WHERE userId = :userId")
    suspend fun deleteAll(userId: Int)
}
