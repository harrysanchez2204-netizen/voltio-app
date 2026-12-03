package edu.utp.evchargemanager

import android.app.Application
import android.content.Context
import edu.utp.evchargemanager.data.local.VoltioDatabase
import edu.utp.evchargemanager.data.remote.NetworkModule
import edu.utp.evchargemanager.data.repository.ChargeHistoryRepository
import edu.utp.evchargemanager.data.repository.FaultReportRepository
import edu.utp.evchargemanager.data.repository.PhotoStorage
import edu.utp.evchargemanager.data.repository.ReservationRepository
import edu.utp.evchargemanager.data.repository.SessionRepository
import edu.utp.evchargemanager.data.repository.StationRepository
import edu.utp.evchargemanager.data.repository.WeatherRepository
import edu.utp.evchargemanager.sensor.AmbientLightSensor
import edu.utp.evchargemanager.util.WorkManagerReminders

/**
 * Contenedor de dependencias (inyección manual): crea UNA vez Room, Retrofit, los
 * repositorios, la sesión y el sensor, y los comparte con los ViewModel.
 */
class AppContainer(context: Context) {
    private val database = VoltioDatabase.getDatabase(context)
    val photoStorage = PhotoStorage(context)

    val session = SessionRepository(context, database, NetworkModule.voltioApi)
    val stationRepository = StationRepository(database.stationDao(), NetworkModule.voltioApi)
    val historyRepository = ChargeHistoryRepository(database.chargeSessionDao())
    val faultReportRepository = FaultReportRepository(database.faultReportDao(), database.stationDao(), photoStorage, NetworkModule.voltioApi)
    val reservationRepository = ReservationRepository(
        NetworkModule.voltioApi, database.reservationCacheDao(), WorkManagerReminders(context)
    )
    val weatherRepository = WeatherRepository(NetworkModule.geocodingApi, NetworkModule.forecastApi)

    val lightSensor = AmbientLightSensor(context)
}

/** La aplicación guarda el contenedor para que sobreviva a la recreación de la Activity. */
class VoltioApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        WorkManagerReminders.createChannel(this)
    }
}
