package edu.utp.evchargemanager.data.local

import androidx.room.ColumnInfo
import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation

/** Tabla "stations": una estación de carga de la red Voltio (compartida por todos los usuarios). */
@Entity(tableName = "stations")
data class StationEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val name: String,
    val city: String,
    val address: String,
    val openingHours: String,
    // v3: datos que llegan del servidor (estación aliada y ubicación para el mapa).
    @ColumnInfo(defaultValue = "0") val isPartner: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null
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
    val status: String,
    /** v3: reportes de falla abiertos según el servidor. */
    @ColumnInfo(defaultValue = "0") val openReports: Int = 0
)

/**
 * Tabla "users": usuarios locales de la app. La contraseña se guarda como hash SHA-256.
 * [themeMode] es la preferencia de tema de cada usuario (AUTO usa el sensor de luz).
 */
@Entity(tableName = "users", indices = [Index(value = ["username"], unique = true)])
data class UserEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val username: String,
    val fullName: String,
    val passwordHash: String,
    val themeMode: String
)

/** Tabla "favorites": estaciones favoritas de CADA usuario (relación muchos a muchos). */
@Entity(
    tableName = "favorites",
    primaryKeys = ["userId", "stationId"],
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = StationEntity::class,
            parentColumns = ["id"],
            childColumns = ["stationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("stationId")]
)
data class FavoriteEntity(
    val userId: Int,
    val stationId: Int
)

/**
 * Tabla "charge_sessions": historial de cargas planificadas por cada usuario.
 * Guarda una copia de los nombres para no perder el registro si la estación se elimina.
 */
@Entity(tableName = "charge_sessions", indices = [Index("stationId"), Index("userId")])
data class ChargeSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val userId: Int,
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

/**
 * Tabla "fault_reports": reportes de fallas de cargadores con fotografía (cámara).
 * [photoPath] es la ruta del archivo JPG guardado en el almacenamiento interno de la app.
 */
@Entity(
    tableName = "fault_reports",
    foreignKeys = [
        ForeignKey(
            entity = UserEntity::class,
            parentColumns = ["id"],
            childColumns = ["userId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = StationEntity::class,
            parentColumns = ["id"],
            childColumns = ["stationId"],
            onDelete = ForeignKey.CASCADE
        )
    ],
    indices = [Index("userId"), Index("stationId")]
)
data class FaultReportEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Int = 0,
    val userId: Int,
    val stationId: Int,
    val chargerId: Int,
    val stationName: String,
    val chargerName: String,
    val description: String,
    val photoPath: String,
    val createdAt: Long
)

/**
 * Tabla "reservation_cache": última copia de las reservas recibidas de la API propia.
 * Permite mostrar las reservas del usuario cuando no hay conexión.
 */
@Entity(tableName = "reservation_cache", indices = [Index("userId")])
data class ReservationCacheEntity(
    @PrimaryKey
    val id: Int,
    /** Nombre de usuario dueño de la reserva (el mismo valor que se envía a la API). */
    val userId: String,
    val stationId: Int,
    val stationName: String,
    val chargerId: Int,
    val chargerName: String,
    val startTime: String,
    val durationMinutes: Int,
    val vehiclePlate: String,
    val notes: String,
    val status: String
)

/** Resultado de la consulta con relación: una estación junto con todos sus cargadores. */
data class StationWithChargers(
    @Embedded
    val station: StationEntity,
    @Relation(parentColumn = "id", entityColumn = "stationId")
    val chargers: List<ChargerEntity>
)
