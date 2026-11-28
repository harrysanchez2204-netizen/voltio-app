package edu.utp.evchargemanager.data.repository

import edu.utp.evchargemanager.data.model.StationWeather
import edu.utp.evchargemanager.data.remote.ForecastApiService
import edu.utp.evchargemanager.data.remote.GeocodingApiService
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** La ciudad no se encontró en el servicio de geocodificación (ausencia de datos). */
class CityNotFoundException(city: String) : Exception("No se encontró la ciudad «$city»")

/** El servicio respondió pero sin datos de clima actual. */
class NoWeatherDataException : Exception("El servicio no devolvió datos del clima")

/**
 * Repositorio de la segunda API (Open-Meteo). Convierte la ciudad en coordenadas y consulta
 * el clima actual. Guarda en memoria las coordenadas (no cambian) y el clima por 10 minutos
 * para no repetir consultas cada vez que se abre una estación.
 */
class WeatherRepository(
    private val geocoding: GeocodingApiService,
    private val forecast: ForecastApiService,
    private val clock: () -> Long = System::currentTimeMillis
) {
    private data class Coordinates(val latitude: Double, val longitude: Double)
    private data class CachedWeather(val weather: StationWeather, val savedAt: Long)

    private val mutex = Mutex()
    private val coordinates = mutableMapOf<String, Coordinates>()
    private val weatherCache = mutableMapOf<String, CachedWeather>()

    suspend fun currentWeather(city: String, forceRefresh: Boolean = false): StationWeather {
        val key = city.trim().lowercase()
        if (key.isEmpty()) throw CityNotFoundException(city)

        if (!forceRefresh) {
            mutex.withLock { weatherCache[key] }
                ?.takeIf { clock() - it.savedAt < CACHE_MILLIS }
                ?.let { return it.weather }
        }

        val point = mutex.withLock { coordinates[key] } ?: run {
            val result = geocoding.search(city.trim()).results?.firstOrNull()
                ?: throw CityNotFoundException(city)
            Coordinates(result.latitude, result.longitude).also { mutex.withLock { coordinates[key] = it } }
        }

        val current = forecast.current(point.latitude, point.longitude).current
        val temperature = current?.temperature ?: throw NoWeatherDataException()
        val weather = StationWeather(
            city = city.trim(),
            temperatureC = temperature,
            apparentTemperatureC = current.apparentTemperature ?: temperature,
            humidityPercent = current.humidity ?: 0,
            precipitationMm = current.precipitation ?: 0.0,
            windKmh = current.windSpeed ?: 0.0,
            weatherCode = current.weatherCode ?: -1,
            isDay = (current.isDay ?: 1) == 1
        )
        mutex.withLock { weatherCache[key] = CachedWeather(weather, clock()) }
        return weather
    }

    private companion object {
        const val CACHE_MILLIS = 10 * 60_000L
    }
}
