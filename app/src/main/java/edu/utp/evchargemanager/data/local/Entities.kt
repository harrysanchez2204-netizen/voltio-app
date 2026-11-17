package edu.utp.evchargemanager.data.local

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** Tabla "stations": una estación de carga de la red Voltio. */
@Entity(tableName = "stations")
data class StationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val name: String,
    val city: String,
    val address: String,
    val openingHours: String,
    val isFavorite: Boolean = false
)

/**
 * Tabla "chargers": cada cargador pertenece a una estación (relación uno a muchos).
 * Con CASCADE, al eliminar una estación se eliminan también sus cargadores.
 */
@Entity(
    tableName = "chargers",
    foreignKeys = [
        ForeignKey(
            entity = StationEntity::class,
            parentColumns = ["id"],
            childColumns = ["stationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("stationId")]
)
data class ChargerEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val stationId: Int,
    val name: String,
    /** Nombre del enum [edu.utp.evchargemanager.data.model.ConnectorType]. */
    val connector: String,
    val powerKw: Int,
    val pricePerKwh: Int,
    /** Nombre del enum [edu.utp.evchargemanager.data.model.ChargerStatus]. */
    val status: String
)

/**
 * Tabla "charge_sessions": historial de cargas planificadas y guardadas por el usuario.
 * Guarda una copia de los nombres para no perder el registro si la estación se elimina.
 */
@Entity(tableName = "charge_sessions", indices = [Index("stationId")])
data class ChargeSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val stationId: Int,
    val stationName: String,
    val chargerName: String,
    val connector: String,
    val batteryKwh: Double,
    val startPercent: Int,
    val targetPercent: Int,
    val energyKwh: Double,
    val durationMinutes: Int,
    val costCop: Long,
    val createdAt: Long
)

/** Resultado de la consulta con relación: una estación junto con todos sus cargadores. */
data class StationWithChargers(
    @Embedded
    val station: StationEntity,
    @Relation(parentColumn = "id", entityColumn = "stationId")
    val chargers: List<ChargerEntity>
)
