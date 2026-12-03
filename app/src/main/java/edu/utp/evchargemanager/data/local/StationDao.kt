package edu.utp.evchargemanager.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * DAO de estaciones y cargadores (CRUD completo).
 *
 * Es una clase abstracta (y no una interfaz) para poder declarar métodos @Transaction
 * con cuerpo, como [insertStationWithChargers].
 */
@Dao
abstract class StationDao {

    // ---------- Consultas (R) ----------

    /** Todas las estaciones con sus cargadores. El Flow emite de nuevo con cada cambio. */
    @Transaction
    @Query("SELECT * FROM stations ORDER BY name COLLATE NOCASE")
    abstract fun observeStationsWithChargers(): Flow<List<StationWithChargers>>

    @Query("SELECT * FROM stations WHERE id = :stationId LIMIT 1")
    abstract suspend fun findStation(stationId: Int): StationEntity?

    @Query("SELECT * FROM chargers WHERE id = :chargerId LIMIT 1")
    abstract suspend fun findCharger(chargerId: Int): ChargerEntity?

    @Query("SELECT COUNT(*) FROM stations")
    abstract suspend fun countStations(): Int

    @Query("SELECT COALESCE(MAX(id), 0) FROM stations")
    abstract suspend fun maxStationId(): Int

    @Query("SELECT COALESCE(MAX(id), 0) FROM chargers")
    abstract suspend fun maxChargerId(): Int

    // ---------- Estaciones (C, U, D) ----------

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertStation(station: StationEntity): Long

    @Update
    abstract suspend fun updateStation(station: StationEntity)

    /** Sus cargadores se eliminan en cascada (ver la ForeignKey de [ChargerEntity]). */
    @Query("DELETE FROM stations WHERE id = :stationId")
    abstract suspend fun deleteStation(stationId: Int)

    // ---------- Favoritas (por usuario) ----------

    @Query("SELECT stationId FROM favorites WHERE userId = :userId")
    abstract fun observeFavoriteIds(userId: Int): Flow<List<Int>>

    @Query("SELECT COUNT(*) FROM favorites WHERE userId = :userId AND stationId = :stationId")
    abstract suspend fun isFavorite(userId: Int, stationId: Int): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    abstract suspend fun addFavorite(favorite: FavoriteEntity)

    @Query("DELETE FROM favorites WHERE userId = :userId AND stationId = :stationId")
    abstract suspend fun removeFavorite(userId: Int, stationId: Int)

    /** Marca o desmarca la favorita del usuario. Devuelve true si quedó marcada. */
    @Transaction
    open suspend fun toggleFavorite(userId: Int, stationId: Int): Boolean {
        return if (isFavorite(userId, stationId) > 0) {
            removeFavorite(userId, stationId)
            false
        } else {
            addFavorite(FavoriteEntity(userId, stationId))
            true
        }
    }

    // ---------- Cargadores (C, U, D y cambio de estado) ----------

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertCharger(charger: ChargerEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    abstract suspend fun insertChargers(chargers: List<ChargerEntity>)

    @Update
    abstract suspend fun updateCharger(charger: ChargerEntity)

    @Query("DELETE FROM chargers WHERE id = :chargerId")
    abstract suspend fun deleteCharger(chargerId: Int)

    // --- Sincronización con el servidor (v3) ---
    // @Upsert actualiza la fila si ya existe (a diferencia de REPLACE, que la borra y dispararía
    // el borrado en cascada de favoritas, cargadores y reportes).
    @Upsert
    abstract suspend fun upsertStations(stations: List<StationEntity>)

    @Upsert
    abstract suspend fun upsertChargers(chargers: List<ChargerEntity>)

    @Transaction
    open suspend fun syncFromServer(stations: List<StationEntity>, chargers: List<ChargerEntity>) {
        upsertStations(stations)
        upsertChargers(chargers)
    }

    @Query("UPDATE chargers SET openReports = openReports + 1 WHERE id = :chargerId")
    abstract suspend fun incrementOpenReports(chargerId: Int)

    @Query("UPDATE chargers SET status = :status WHERE id = :chargerId")
    abstract suspend fun updateChargerStatus(chargerId: Int, status: String)

    /** Inserta una estación y sus cargadores en una sola transacción (todo o nada). */
    @Transaction
    open suspend fun insertStationWithChargers(station: StationEntity, chargers: List<ChargerEntity>) {
        val stationId = insertStation(station).toInt()
        insertChargers(chargers.map { it.copy(stationId = stationId) })
    }
}
