package edu.utp.evchargemanager.data.remote

import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query

/**
 * API propia de Voltio (Flask + PostgreSQL en Railway), versión 2.
 * El código del servidor está en la carpeta backend/ del repositorio (v2.py).
 *
 * Las rutas que requieren sesión reciben el token en la cabecera Authorization, que agrega
 * automáticamente el interceptor de [NetworkModule]. El servidor identifica al usuario por el
 * token: un usuario no puede ver ni modificar reservas ajenas.
 */
interface VoltioApiService {

    // --- Cuentas ---
    @POST("api/v2/auth/login")
    suspend fun login(@Body body: LoginRequestDto): AuthResponseDto

    @POST("api/v2/auth/register")
    suspend fun register(@Body body: RegisterRequestDto): AuthResponseDto

    // --- Estaciones (públicas) ---
    @GET("api/v2/stations")
    suspend fun getStations(): List<StationDto>

    // --- Reservas del usuario de la sesión: CRUD completo ---
    @GET("api/v2/reservations")
    suspend fun getReservations(): List<ReservationDto>

    /** POST: crear. 409 si el cargador ya está reservado o si la estación no es aliada. */
    @POST("api/v2/reservations")
    suspend fun createReservation(@Body body: ReservationRequestDto): ReservationDto

    @PUT("api/v2/reservations/{id}")
    suspend fun updateReservation(@Path("id") id: Int, @Body body: ReservationRequestDto): ReservationDto

    /** PATCH: cambio parcial (cancelar). */
    @PATCH("api/v2/reservations/{id}")
    suspend fun patchReservationStatus(@Path("id") id: Int, @Body body: StatusPatchDto): ReservationDto

    @DELETE("api/v2/reservations/{id}")
    suspend fun deleteReservation(@Path("id") id: Int): DeleteResponseDto

    /** Llegada confirmada con el QR pegado en el cargador. */
    @POST("api/v2/reservations/{id}/check-in")
    suspend fun checkIn(@Path("id") id: Int, @Body body: CheckInDto): ReservationDto

    /** El conductor termina su carga y libera el cargador. */
    @POST("api/v2/reservations/{id}/finish")
    suspend fun finish(@Path("id") id: Int): ReservationDto

    // --- Reportes de fallas compartidos ---
    @POST("api/v2/reports")
    suspend fun createReport(@Body body: ReportRequestDto): ReportDto

    @GET("api/v2/stations/{id}/reports")
    suspend fun getStationReports(@Path("id") stationId: Int, @Query("status") status: String = "OPEN"): List<ReportDto>

    @POST("api/v2/reports/{id}/confirm")
    suspend fun confirmReport(@Path("id") reportId: Int): ReportDto
}

// --- Cuentas ---
data class LoginRequestDto(val username: String, val password: String)
data class RegisterRequestDto(val username: String, val fullName: String, val password: String, val role: String = "DRIVER")
data class UserDto(val id: Int, val username: String, val fullName: String, val role: String)
data class AuthResponseDto(val token: String, val user: UserDto)

// --- Estaciones ---
data class ChargerDto(
    val id: Int,
    val stationId: Int,
    val name: String,
    val connector: String,
    val powerKw: Int,
    val pricePerKwh: Int,
    /** Estado fijado por el operador o por un reporte. */
    val status: String,
    /** Estado que ve el conductor (incluye RESERVED y OCCUPIED calculados con las reservas). */
    val availability: String,
    val openReports: Int
)

data class StationDto(
    val id: Int,
    val name: String,
    val city: String,
    val address: String,
    val latitude: Double?,
    val longitude: Double?,
    val openingHours: String,
    val isPartner: Boolean,
    val reliabilityPercent: Int?,
    val chargers: List<ChargerDto>
)

// --- Reservas ---
/** Reserva tal como la devuelve el servidor. */
data class ReservationDto(
    val id: Int,
    val userId: String,
    val stationId: Int,
    val stationName: String,
    val chargerId: Int,
    val chargerName: String,
    val startTime: String,
    val durationMinutes: Int,
    val vehiclePlate: String,
    val notes: String?,
    val status: String
)

/** Cuerpo para crear (POST) o reemplazar (PUT) una reserva. El servidor ignora userId y usa el token. */
data class ReservationRequestDto(
    val userId: String,
    val stationId: Int,
    val stationName: String,
    val chargerId: Int,
    val chargerName: String,
    val startTime: String,
    val durationMinutes: Int,
    val vehiclePlate: String,
    val notes: String,
    val status: String = "ACTIVE"
)

data class StatusPatchDto(val status: String)
data class CheckInDto(val qrToken: String)
data class DeleteResponseDto(val deleted: Int)

// --- Reportes ---
data class ReportRequestDto(val chargerId: Int, val description: String, val photoBase64: String?)

data class ReportDto(
    val id: Int,
    val stationId: Int,
    val stationName: String,
    val chargerId: Int,
    val chargerName: String,
    val description: String,
    val status: String,
    val hasPhoto: Boolean,
    val confirmations: Int,
    val createdAt: String
)

/** Cuerpo de error del servidor: {"error": "...", "fields": {"campo": "mensaje"}}. */
data class ApiErrorDto(
    val error: String?,
    val fields: Map<String, String>?
)
