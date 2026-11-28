package edu.utp.evchargemanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import edu.utp.evchargemanager.AppContainer

/**
 * Fábrica de ViewModels: les entrega sus repositorios y la sesión (inyección de
 * dependencias manual), ya que un ViewModel con parámetros no se puede crear solo.
 */
class VoltioViewModelFactory(
    private val container: AppContainer
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = with(container) {
        when {
            modelClass.isAssignableFrom(AuthViewModel::class.java) ->
                AuthViewModel(session)

            modelClass.isAssignableFrom(StationViewModel::class.java) ->
                StationViewModel(stationRepository, session)

            modelClass.isAssignableFrom(HistoryViewModel::class.java) ->
                HistoryViewModel(historyRepository, session)

            modelClass.isAssignableFrom(ReservationViewModel::class.java) ->
                ReservationViewModel(reservationRepository, session)

            modelClass.isAssignableFrom(WeatherViewModel::class.java) ->
                WeatherViewModel(weatherRepository)

            modelClass.isAssignableFrom(FaultReportViewModel::class.java) ->
                FaultReportViewModel(faultReportRepository, session, photoStorage)

            else -> throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
        } as T
    }
}
