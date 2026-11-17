package edu.utp.evchargemanager.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import edu.utp.evchargemanager.data.SampleData
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Base de datos Room de Voltio con tres entidades:
 * - [StationEntity] (estaciones)
 * - [ChargerEntity] (cargadores, relacionados con su estación por clave foránea)
 * - [ChargeSessionEntity] (historial de cargas)
 */
@Database(
    entities = [StationEntity::class, ChargerEntity::class, ChargeSessionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class VoltioDatabase : RoomDatabase() {

    abstract fun stationDao(): StationDao
    abstract fun chargeSessionDao(): ChargeSessionDao

    companion object {
        @Volatile
        private var INSTANCE: VoltioDatabase? = null

        private val seedScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        /** Patrón Singleton: una sola instancia de la base de datos para toda la app. */
        fun getDatabase(context: Context): VoltioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VoltioDatabase::class.java,
                    "voltio_database"
                )
                    .addCallback(SeedCallback)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        /**
         * Carga las estaciones de ejemplo SOLO la primera vez que se crea la base de datos.
         * Desde ese momento todos los datos (incluidas las ediciones y eliminaciones del
         * usuario) viven en Room y se conservan al cerrar y volver a abrir la app.
         */
        private object SeedCallback : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                seedScope.launch {
                    val dao = INSTANCE?.stationDao() ?: return@launch
                    if (dao.countStations() > 0) return@launch
                    SampleData.stations.forEach { station ->
                        dao.insertStationWithChargers(
                            station = StationEntity(
                                id = station.id,
                                name = station.name,
                                city = station.city,
                                address = station.address,
                                openingHours = station.openingHours
                            ),
                            chargers = station.chargers.map { charger ->
                                ChargerEntity(
                                    id = charger.id,
                                    stationId = station.id,
                                    name = charger.name,
                                    connector = charger.connector.name,
                                    powerKw = charger.powerKw,
                                    pricePerKwh = charger.pricePerKwh,
                                    status = charger.status.name
                                )
                            }
                        )
                    }
                }
            }
        }
    }
}
