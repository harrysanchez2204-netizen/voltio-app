package edu.utp.evchargemanager.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction

/** Copia local de las reservas de la API, para mostrarlas cuando no hay conexión. */
@Dao
abstract class ReservationCacheDao {

    @Query("SELECT * FROM reservation_cache WHERE userId = :userId ORDER BY startTime DESC")
    abstract suspend fun getByUser(userId: String): List<ReservationCacheEntity>

    @Query("DELETE FROM reservation_cache WHERE userId = :userId")
    abstract suspend fun deleteByUser(userId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertAll(items: List<ReservationCacheEntity>)

    /** Reemplaza la copia del usuario por la lista más reciente del servidor. */
    @Transaction
    open suspend fun replaceForUser(userId: String, items: List<ReservationCacheEntity>) {
        deleteByUser(userId)
        insertAll(items)
    }
}
