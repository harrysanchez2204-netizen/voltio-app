package edu.utp.evchargemanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.utp.evchargemanager.data.model.StationWeather
import edu.utp.evchargemanager.data.remote.ApiErrors
import edu.utp.evchargemanager.data.repository.CityNotFoundException
import edu.utp.evchargemanager.data.repository.NoWeatherDataException
import edu.utp.evchargemanager.data.repository.WeatherRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Estados de la consulta de clima: carga, datos, ausencia de datos y error. */
sealed interface WeatherUiState {
    data object Loading : WeatherUiState
    data class Success(val weather: StationWeather) : WeatherUiState
    data class NoData(val message: String) : WeatherUiState
    data class Error(val message: String) : WeatherUiState
}

/** ViewModel de la segunda API (Open-Meteo). Guarda un estado por ciudad. */
class WeatherViewModel(
    private val repository: WeatherRepository
) : ViewModel() {

    private val _states = MutableStateFlow<Map<String, WeatherUiState>>(emptyMap())
    val states: StateFlow<Map<String, WeatherUiState>> = _states.asStateFlow()

    private val jobs = mutableMapOf<String, Job>()

    fun key(city: String) = city.trim().lowercase()

    /** Consulta el clima de la ciudad si aún no se tiene (o siempre, con [force]). */
    fun load(city: String, force: Boolean = false) {
        val key = key(city)
        if (key.isEmpty()) return
        val current = _states.value[key]
        if (!force && (current is WeatherUiState.Success || current is WeatherUiState.Loading)) return
        if (jobs[key]?.isActive == true) return

        _states.update { it + (key to WeatherUiState.Loading) }
        jobs[key] = viewModelScope.launch {
            val state = try {
                WeatherUiState.Success(repository.currentWeather(city, forceRefresh = force))
            } catch (e: CancellationException) {
                throw e
            } catch (e: CityNotFoundException) {
                WeatherUiState.NoData("No hay datos de clima para «${city.trim()}». Revisa el nombre de la ciudad de la estación.")
            } catch (e: NoWeatherDataException) {
                WeatherUiState.NoData("El servicio de clima no tiene datos actuales para esta ciudad.")
            } catch (e: Exception) {
                WeatherUiState.Error(ApiErrors.message(e))
            }
            _states.update { it + (key to state) }
        }
    }
}
