package edu.utp.evchargemanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import edu.utp.evchargemanager.data.repository.ChargeHistoryRepository
import edu.utp.evchargemanager.data.repository.StationRepository

/**
 * Fábrica de ViewModels: les entrega sus repositorios (inyección de dependencias manual),
 * ya que un ViewModel con parámetros no se puede crear con el constructor por defecto.
 */
class VoltioViewModelFactory(
    private val stationRepository: StationRepository,
    private val historyRepository: ChargeHistoryRepository
) : ViewModelProvider.Factory {

    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T = when {
        modelClass.isAssignableFrom(StationViewModel::class.java) ->
            StationViewModel(stationRepository) as T

        modelClass.isAssignableFrom(HistoryViewModel::class.java) ->
            HistoryViewModel(historyRepository) as T

        else -> throw IllegalArgumentException("ViewModel desconocido: ${modelClass.name}")
    }
}
