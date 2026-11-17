package edu.utp.evchargemanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.utp.evchargemanager.data.filterStations
import edu.utp.evchargemanager.data.model.ChargerStatus
import edu.utp.evchargemanager.data.model.ConnectorType
import edu.utp.evchargemanager.data.model.Station
import edu.utp.evchargemanager.data.repository.ChargerInput
import edu.utp.evchargemanager.data.repository.StationInput
import edu.utp.evchargemanager.data.repository.StationRepository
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

/** Estado de búsqueda y filtros de la pantalla Estaciones. */
data class StationFilterState(
    val query: String = "",
    val connector: ConnectorType? = null,
    val onlyAvailable: Boolean = false
) {
    val hasActiveFilters: Boolean get() = query.isNotBlank() || connector != null || onlyAvailable
}

/**
 * ViewModel de estaciones y cargadores.
 *
 * - Expone los datos de Room como [StateFlow] para que Compose los observe.
 * - Guarda el estado de búsqueda y filtros (sobrevive a la rotación de pantalla).
 * - Ejecuta las operaciones CRUD en [viewModelScope] (fuera del hilo principal gracias a Room).
 * - Envía mensajes cortos de confirmación a la UI mediante [messages].
 */
class StationViewModel(
    private val repository: StationRepository
) : ViewModel() {

    /** Todas las estaciones guardadas en Room. null mientras se hace la primera lectura. */
    val stations: StateFlow<List<Station>?> = repository.stations.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = null
    )

    private val _filter = MutableStateFlow(StationFilterState())
    val filter: StateFlow<StationFilterState> = _filter.asStateFlow()

    /** Resultado de aplicar búsqueda y filtros a los datos de Room. */
    val filteredStations: StateFlow<List<Station>> =
        combine(repository.stations, _filter) { list, f ->
            filterStations(list, f.query, f.connector, f.onlyAvailable)
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val favoriteStations: StateFlow<List<Station>> =
        repository.stations.map { list -> list.filter { it.isFavorite } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    // ---------- Búsqueda y filtros ----------

    fun onQueryChange(query: String) = _filter.update { it.copy(query = query) }
    fun onConnectorChange(connector: ConnectorType?) = _filter.update { it.copy(connector = connector) }
    fun onOnlyAvailableChange(value: Boolean) = _filter.update { it.copy(onlyAvailable = value) }
    fun clearFilters() { _filter.value = StationFilterState() }

    private inline fun MutableStateFlow<StationFilterState>.update(
        transform: (StationFilterState) -> StationFilterState
    ) {
        value = transform(value)
    }

    // ---------- Estaciones ----------

    private fun stationName(stationId: Int): String =
        stations.value?.firstOrNull { it.id == stationId }?.name ?: "La estación"

    fun toggleFavorite(stationId: Int) {
        val station = stations.value?.firstOrNull { it.id == stationId }
        viewModelScope.launch {
            repository.toggleFavorite(stationId)
            val name = station?.name ?: "La estación"
            _messages.send(
                if (station?.isFavorite == true) "$name se quitó de favoritas"
                else "$name se agregó a favoritas"
            )
        }
    }

    /** Crea o edita una estación. [onSaved] recibe el id para navegar a su detalle. */
    fun saveStation(stationId: Int?, input: StationInput, onSaved: (Int) -> Unit) {
        viewModelScope.launch {
            val id = repository.saveStation(stationId, input)
            _messages.send(
                if (stationId == null) "Estación \"${input.name.trim()}\" registrada"
                else "Cambios guardados"
            )
            onSaved(id)
        }
    }

    fun deleteStation(stationId: Int) {
        val name = stationName(stationId)
        viewModelScope.launch {
            repository.deleteStation(stationId)
            _messages.send("$name se eliminó junto con sus cargadores")
        }
    }

    // ---------- Cargadores ----------

    fun saveCharger(stationId: Int, chargerId: Int?, input: ChargerInput, onSaved: () -> Unit) {
        viewModelScope.launch {
            repository.saveCharger(stationId, chargerId, input)
            _messages.send(
                if (chargerId == null) "Cargador \"${input.name.trim()}\" agregado"
                else "Cargador actualizado"
            )
            onSaved()
        }
    }

    fun deleteCharger(chargerId: Int, chargerName: String) {
        viewModelScope.launch {
            repository.deleteCharger(chargerId)
            _messages.send("$chargerName se eliminó")
        }
    }

    fun changeChargerStatus(chargerId: Int, chargerName: String, status: ChargerStatus) {
        viewModelScope.launch {
            repository.changeChargerStatus(chargerId, status)
            _messages.send("$chargerName ahora está: ${status.label.lowercase()}")
        }
    }
}
