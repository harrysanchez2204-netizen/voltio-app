package edu.utp.evchargemanager.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** DAO de reportes de fallas con foto. Siempre filtra por el usuario activo. */
@Dao
interface FaultReportDao {

    @Query("SELECT * FROM fault_reports WHERE userId = :userId ORDER BY createdAt DESC")
    fun observeByUser(userId: Int): Flow<List<FaultReportEntity>>

    @Query("SELECT * FROM fault_reports WHERE id = :reportId AND userId = :userId LIMIT 1")
    suspend fun findById(userId: Int, reportId: Int): FaultReportEntity?

    @Insert
    suspend fun insert(report: FaultReportEntity): Long

    @Query("DELETE FROM fault_reports WHERE id = :reportId AND userId = :userId")
    suspend fun delete(userId: Int, reportId: Int)
}
