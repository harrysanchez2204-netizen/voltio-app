package edu.utp.evchargemanager.data.remote

import com.google.gson.Gson
import edu.utp.evchargemanager.BuildConfig
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.TimeUnit

/** Construye los clientes Retrofit de las dos APIs (una sola instancia de cada uno). */
object NetworkModule {

    const val GEOCODING_URL = "https://geocoding-api.open-meteo.com/"
    const val FORECAST_URL = "https://api.open-meteo.com/"

    private val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .build()

    /**
     * Token de la sesión activa. Lo actualiza SessionRepository al iniciar o cerrar sesión.
     * Solo se envía a la API propia: el cliente de Open-Meteo no lleva este interceptor.
     */
    @Volatile
    var authToken: String? = null

    private val voltioClient: OkHttpClient = httpClient.newBuilder()
        .addInterceptor { chain ->
            val token = authToken
            val request = if (token.isNullOrBlank()) chain.request()
            else chain.request().newBuilder().header("Authorization", "Bearer $token").build()
            chain.proceed(request)
        }
        .build()

    private fun retrofit(baseUrl: String, client: OkHttpClient = httpClient): Retrofit = Retrofit.Builder()
        .baseUrl(baseUrl)
        .client(client)
        .addConverterFactory(GsonConverterFactory.create())
        .build()

    val apiBaseUrl: String = BuildConfig.VOLTIO_API_URL

    val voltioApi: VoltioApiService by lazy { retrofit(apiBaseUrl, voltioClient).create(VoltioApiService::class.java) }

    /** Dirección del panel web del operador (mismo servidor). */
    val operatorPanelUrl: String get() = apiBaseUrl.trimEnd('/') + "/panel/"
    val geocodingApi: GeocodingApiService by lazy { retrofit(GEOCODING_URL).create(GeocodingApiService::class.java) }
    val forecastApi: ForecastApiService by lazy { retrofit(FORECAST_URL).create(ForecastApiService::class.java) }
}

/**
 * Convierte cualquier error de red en un mensaje claro para el usuario.
 * Lee el cuerpo {"error": ...} de la API propia cuando existe (por ejemplo, el 409 de choque de horario).
 */
object ApiErrors {

    private val gson = Gson()

    fun message(error: Throwable): String = when (error) {
        is SocketTimeoutException -> "El servidor tardó demasiado en responder. Intenta de nuevo."
        is IOException -> "Sin conexión con el servidor. Revisa tu internet e intenta de nuevo."
        is HttpException -> serverMessage(error) ?: when (error.code()) {
            400 -> "Los datos enviados no son válidos."
            401 -> "Tu sesión en el servidor expiró. Cierra sesión y vuelve a entrar."
            403 -> "Tu cuenta no tiene permiso para esta acción."
            404 -> "El registro ya no existe en el servidor."
            409 -> "Conflicto: el cargador ya está reservado en ese horario."
            in 500..599 -> "El servidor tuvo un problema. Intenta más tarde."
            else -> "Error del servidor (${error.code()})."
        }
        else -> "Ocurrió un error inesperado: ${error.message ?: error.javaClass.simpleName}"
    }

    /** Errores por campo devueltos por el servidor (400). */
    fun fieldErrors(error: Throwable): Map<String, String> =
        (error as? HttpException)?.let { parse(it)?.fields }.orEmpty()

    fun isNetworkError(error: Throwable): Boolean = error is IOException

    private fun serverMessage(error: HttpException): String? {
        val body = parse(error) ?: return null
        val fields = body.fields?.values?.joinToString(". ")
        return listOfNotNull(body.error, fields).joinToString(": ").ifBlank { null }
    }

    private fun parse(error: HttpException): ApiErrorDto? = runCatching {
        error.response()?.errorBody()?.string()?.let { gson.fromJson(it, ApiErrorDto::class.java) }
    }.getOrNull()
}
