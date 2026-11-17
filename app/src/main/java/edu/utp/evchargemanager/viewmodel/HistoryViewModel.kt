package edu.utp.evchargemanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.utp.evchargemanager.data.ChargeEstimate
import edu.utp.evchargemanager.data.model.ChargeSession
import edu.utp.evchargemanager.data.model.Charger
import edu.utp.evchargemanager.data.model.HistoryStats
import edu.utp.evchargemanager.data.model.Station
import edu.utp.evchargemanager.data.repository.ChargeHistoryRepository
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Estación que se puede usar como filtro del historial. */
data class HistoryStationOption(val id: Int, val name: String)

/**
 * ViewModel del historial de cargas: guarda las planificaciones, permite filtrarlas por
 * estación, calcula estadísticas y elimina registros.
 */
class HistoryViewModel(
    private val repository: ChargeHistoryRepository
) : ViewModel() {

    private val allSessions: StateFlow<List<ChargeSession>> = repository.sessions.stateIn(
        viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList()
    )

    /** Total de cargas guardadas, sin filtro (se muestra en Inicio). */
    val totalCount: StateFlow<Int> = allSessions.map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** null = todas las estaciones. */
    private val _stationFilter = MutableStateFlow<Int?>(null)
    val stationFilter: StateFlow<Int?> = _stationFilter.asStateFlow()

    /** Estaciones que aparecen en el historial (para los chips de filtro). */
    val stationOptions: StateFlow<List<HistoryStationOption>> = allSessions.map { list ->
        list.distinctBy { it.stationId }.map { HistoryStationOption(it.stationId, it.stationName) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sessions: StateFlow<List<ChargeSession>> =
        combine(allSessions, _stationFilter) { list, stationId ->
            if (stationId == null) list else list.filter { it.stationId == stationId }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Estadísticas de las sesiones visibles (respetan el filtro). */
    val stats: StateFlow<HistoryStats> = sessions.map { HistoryStats.from(it) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryStats())

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun changeStationFilter(stationId: Int?) {
        _stationFilter.value = stationId
    }

    fun saveSession(
        station: Station,
        charger: Charger,
        batteryKwh: Double,
        startPercent: Int,
        targetPercent: Int,
        estimate: ChargeEstimate
    ) {
        viewModelScope.launch {
            repository.saveSession(station, charger, batteryKwh, startPercent, targetPercent, estimate)
            _messages.send("Carga guardada en tu historial")
        }
    }

    fun deleteSession(sessionId: Int) {
        viewModelScope.launch {
            repository.deleteSession(sessionId)
            _messages.send("Registro eliminado del historial")
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _stationFilter.value = null
            _messages.send("Historial vaciado")
        }
    }
}
