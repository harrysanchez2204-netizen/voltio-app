package edu.utp.evchargemanager.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.room.withTransaction
import androidx.sqlite.db.SupportSQLiteDatabase
import edu.utp.evchargemanager.data.PasswordHasher
import edu.utp.evchargemanager.data.SampleData
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Base de datos Room de Voltio (versión 2).
 *
 * - [StationEntity] y [ChargerEntity]: red de estaciones (compartida).
 * - [UserEntity]: usuarios locales con su preferencia de tema.
 * - [FavoriteEntity], [ChargeSessionEntity], [FaultReportEntity]: datos de CADA usuario.
 * - [ReservationCacheEntity]: copia de las reservas de la API para usarlas sin conexión.
 */
@Database(
    entities = [
        StationEntity::class,
        ChargerEntity::class,
        ChargeSessionEntity::class,
        UserEntity::class,
        FavoriteEntity::class,
        FaultReportEntity::class,
        ReservationCacheEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class VoltioDatabase : RoomDatabase() {

    abstract fun stationDao(): StationDao
    abstract fun chargeSessionDao(): ChargeSessionDao
    abstract fun userDao(): UserDao
    abstract fun faultReportDao(): FaultReportDao
    abstract fun reservationCacheDao(): ReservationCacheDao

    private val seedMutex = Mutex()

    /**
     * Carga los datos iniciales si faltan: las 8 estaciones de ejemplo (solo la primera vez)
     * y los dos usuarios de prueba. Es idempotente y se protege con un Mutex, así el inicio
     * de sesión siempre espera a que los usuarios existan.
     */
    suspend fun ensureSeeded(context: Context) = seedMutex.withLock {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        withTransaction {
            if (userDao().count() == 0) {
                TEST_USERS.forEach { (username, fullName) ->
                    userDao().insert(
                        UserEntity(
                            username = username,
                            fullName = fullName,
                            passwordHash = PasswordHasher.hash(TEST_PASSWORD),
                            themeMode = DEFAULT_THEME
                        )
                    )
                }
            }
            val dao = stationDao()
            if (!prefs.getBoolean(KEY_STATIONS_SEEDED, false) && dao.countStations() == 0) {
                SampleData.stations.forEach { station ->
                    dao.insertStationWithChargers(
                        station = StationEntity(
                            id = station.id,
                            name = station.name,
                            city = station.city,
                            address = station.address,
                            openingHours = station.openingHours,
                            isPartner = SampleData.partnerIds.contains(station.id),
                            latitude = SampleData.coordinates[station.id]?.first,
                            longitude = SampleData.coordinates[station.id]?.second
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
        // Si se eliminan todas las estaciones, no se vuelven a crear al reiniciar.
        prefs.edit().putBoolean(KEY_STATIONS_SEEDED, true).apply()
    }

    companion object {
        private const val PREFS = "voltio_db"
        private const val KEY_STATIONS_SEEDED = "stations_seeded"
        const val TEST_PASSWORD = "1234"
        const val DEFAULT_THEME = "AUTO"
        val TEST_USERS = listOf("ana" to "Ana Gómez", "carlos" to "Carlos Ruiz")

        @Volatile
        private var INSTANCE: VoltioDatabase? = null

        /** Patrón Singleton: una sola instancia de la base de datos para toda la app. */
        fun getDatabase(context: Context): VoltioDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VoltioDatabase::class.java,
                    "voltio_database"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
        }

        /**
         * Migración de la versión 2.0 (segundo corte) a la 3.0 sin perder datos:
         * crea los usuarios de prueba, pasa las favoritas globales a favoritas de "ana",
         * asigna el historial existente a "ana" y crea las tablas nuevas.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // 1. Usuarios de prueba (ana = 1, carlos = 2)
                db.execSQL(SQL_CREATE_USERS)
                db.execSQL(SQL_INDEX_USERS)
                TEST_USERS.forEachIndexed { index, (username, fullName) ->
                    db.execSQL(
                        "INSERT INTO users (id, username, fullName, passwordHash, themeMode) VALUES (?, ?, ?, ?, ?)",
                        arrayOf<Any>(index + 1, username, fullName, PasswordHasher.hash(TEST_PASSWORD), DEFAULT_THEME)
                    )
                }

                // 2. La columna isFavorite sale de stations: se recrea la tabla conservando los datos.
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `stations_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`name` TEXT NOT NULL, `city` TEXT NOT NULL, `address` TEXT NOT NULL, `openingHours` TEXT NOT NULL)"
                )
                db.execSQL(
                    "INSERT INTO stations_new (id, name, city, address, openingHours) " +
                        "SELECT id, name, city, address, openingHours FROM stations"
                )
                db.execSQL("CREATE TABLE fav_tmp AS SELECT id AS stationId FROM stations WHERE isFavorite = 1")
                db.execSQL("CREATE TABLE chargers_tmp AS SELECT * FROM chargers")
                db.execSQL("DROP TABLE chargers")
                db.execSQL("DROP TABLE stations")
                db.execSQL("ALTER TABLE stations_new RENAME TO stations")

                db.execSQL(SQL_CREATE_CHARGERS)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_chargers_stationId` ON `chargers` (`stationId`)")
                db.execSQL(
                    "INSERT INTO chargers (id, stationId, name, connector, powerKw, pricePerKwh, status) " +
                        "SELECT id, stationId, name, connector, powerKw, pricePerKwh, status FROM chargers_tmp"
                )
                db.execSQL("DROP TABLE chargers_tmp")

                // 3. Favoritas por usuario (las anteriores pasan a "ana")
                db.execSQL(SQL_CREATE_FAVORITES)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_favorites_stationId` ON `favorites` (`stationId`)")
                db.execSQL("INSERT INTO favorites (userId, stationId) SELECT 1, stationId FROM fav_tmp")
                db.execSQL("DROP TABLE fav_tmp")

                // 4. Historial por usuario (el existente pasa a "ana")
                db.execSQL("ALTER TABLE charge_sessions ADD COLUMN `userId` INTEGER NOT NULL DEFAULT 1")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_charge_sessions_userId` ON `charge_sessions` (`userId`)")

                // 5. Tablas nuevas
                db.execSQL(SQL_CREATE_FAULT_REPORTS)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fault_reports_userId` ON `fault_reports` (`userId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_fault_reports_stationId` ON `fault_reports` (`stationId`)")
                db.execSQL(SQL_CREATE_RESERVATION_CACHE)
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_reservation_cache_userId` ON `reservation_cache` (`userId`)")
            }
        }

        /**
         * Versión 3 (producto comercial): solo AGREGA columnas, no borra ni recrea nada.
         * stations: estación aliada y coordenadas para el mapa. chargers: fallas abiertas del servidor.
         * Las 4 estaciones aliadas de la demostración y sus coordenadas se rellenan aquí para que la
         * app funcione igual aunque la primera sincronización con el servidor aún no ocurra.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `stations` ADD COLUMN `isPartner` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `stations` ADD COLUMN `latitude` REAL")
                db.execSQL("ALTER TABLE `stations` ADD COLUMN `longitude` REAL")
                db.execSQL("ALTER TABLE `chargers` ADD COLUMN `openReports` INTEGER NOT NULL DEFAULT 0")
                SampleData.partnerIds.forEach { id ->
                    db.execSQL("UPDATE `stations` SET `isPartner` = 1 WHERE `id` = ?", arrayOf<Any>(id))
                }
                SampleData.coordinates.forEach { (id, latLng) ->
                    db.execSQL(
                        "UPDATE `stations` SET `latitude` = ?, `longitude` = ? WHERE `id` = ?",
                        arrayOf<Any>(latLng.first, latLng.second, id)
                    )
                }
            }
        }

        private const val SQL_CREATE_USERS =
            "CREATE TABLE IF NOT EXISTS `users` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`username` TEXT NOT NULL, `fullName` TEXT NOT NULL, `passwordHash` TEXT NOT NULL, " +
                "`themeMode` TEXT NOT NULL)"
        private const val SQL_INDEX_USERS =
            "CREATE UNIQUE INDEX IF NOT EXISTS `index_users_username` ON `users` (`username`)"
        private const val SQL_CREATE_CHARGERS =
            "CREATE TABLE IF NOT EXISTS `chargers` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`stationId` INTEGER NOT NULL, `name` TEXT NOT NULL, `connector` TEXT NOT NULL, " +
                "`powerKw` INTEGER NOT NULL, `pricePerKwh` INTEGER NOT NULL, `status` TEXT NOT NULL, " +
                "FOREIGN KEY(`stationId`) REFERENCES `stations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        private const val SQL_CREATE_FAVORITES =
            "CREATE TABLE IF NOT EXISTS `favorites` (`userId` INTEGER NOT NULL, `stationId` INTEGER NOT NULL, " +
                "PRIMARY KEY(`userId`, `stationId`), " +
                "FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`stationId`) REFERENCES `stations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        private const val SQL_CREATE_FAULT_REPORTS =
            "CREATE TABLE IF NOT EXISTS `fault_reports` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                "`userId` INTEGER NOT NULL, `stationId` INTEGER NOT NULL, `chargerId` INTEGER NOT NULL, " +
                "`stationName` TEXT NOT NULL, `chargerName` TEXT NOT NULL, `description` TEXT NOT NULL, " +
                "`photoPath` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, " +
                "FOREIGN KEY(`userId`) REFERENCES `users`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE , " +
                "FOREIGN KEY(`stationId`) REFERENCES `stations`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )"
        private const val SQL_CREATE_RESERVATION_CACHE =
            "CREATE TABLE IF NOT EXISTS `reservation_cache` (`id` INTEGER NOT NULL, `userId` TEXT NOT NULL, " +
                "`stationId` INTEGER NOT NULL, `stationName` TEXT NOT NULL, `chargerId` INTEGER NOT NULL, " +
                "`chargerName` TEXT NOT NULL, `startTime` TEXT NOT NULL, `durationMinutes` INTEGER NOT NULL, " +
                "`vehiclePlate` TEXT NOT NULL, `notes` TEXT NOT NULL, `status` TEXT NOT NULL, PRIMARY KEY(`id`))"
    }
}
