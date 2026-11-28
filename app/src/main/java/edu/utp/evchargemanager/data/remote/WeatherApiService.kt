package edu.utp.evchargemanager.data.remote

import com.google.gson.annotations.SerializedName
import retrofit2.http.GET
import retrofit2.http.Query

/**
 * Segunda API (externa e independiente): Open-Meteo, gratuita y sin clave.
 * 1) Geocoding: convierte el nombre de la ciudad de la estación en coordenadas.
 * 2) Forecast: clima actual en esas coordenadas.
 *
 * Para qué sirve en Voltio: la temperatura afecta la velocidad de carga de la batería
 * (con frío o calor extremo carga más lento), así que el planificador ajusta el tiempo
 * estimado y el detalle de la estación avisa si llueve (cargadores al aire libre).
 */
interface GeocodingApiService {
    @GET("v1/search")
    suspend fun search(
        @Query("name") name: String,
        @Query("count") count: Int = 1,
        @Query("language") language: String = "es",
        @Query("countryCode") countryCode: String = "CO",
        @Query("format") format: String = "json"
    ): GeocodingResponseDto
}

interface ForecastApiService {
    @GET("v1/forecast")
    suspend fun current(
        @Query("latitude") latitude: Double,
        @Query("longitude") longitude: Double,
        @Query("current") fields: String =
            "temperature_2m,apparent_temperature,relative_humidity_2m,precipitation,weather_code,wind_speed_10m,is_day",
        @Query("timezone") timezone: String = "auto"
    ): ForecastResponseDto
}

data class GeocodingResponseDto(val results: List<GeocodingResultDto>?)

data class GeocodingResultDto(
    val name: String,
    val latitude: Double,
    val longitude: Double,
    @SerializedName("admin1") val region: String?
)

data class ForecastResponseDto(val current: CurrentWeatherDto?)

data class CurrentWeatherDto(
    @SerializedName("temperature_2m") val temperature: Double?,
    @SerializedName("apparent_temperature") val apparentTemperature: Double?,
    @SerializedName("relative_humidity_2m") val humidity: Int?,
    @SerializedName("precipitation") val precipitation: Double?,
    @SerializedName("weather_code") val weatherCode: Int?,
    @SerializedName("wind_speed_10m") val windSpeed: Double?,
    @SerializedName("is_day") val isDay: Int?
)
