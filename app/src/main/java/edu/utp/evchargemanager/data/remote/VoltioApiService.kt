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
 * API propia de Voltio (Flask + PostgreSQL en Railway). CRUD completo de reservas.
 * El código del servidor está en la carpeta backend/ del repositorio.
 */
interface VoltioApiService {

    /** GET: reservas del usuario (filtradas en el servidor por userId). */
    @GET("api/reservations")
    suspend fun getReservations(@Query("userId") userId: String): List<ReservationDto>

    /** POST: crear una reserva. El servidor rechaza con 409 si el cargador ya está ocupado. */
    @POST("api/reservations")
    suspend fun createReservation(@Body body: ReservationRequestDto): ReservationDto

    /** PUT: reemplazar todos los datos editables de una reserva. */
    @PUT("api/reservations/{id}")
    suspend fun updateReservation(
        @Path("id") id: Int,
        @Body body: ReservationRequestDto
    ): ReservationDto

    /** PATCH: cambio parcial (se usa para cancelar la reserva). */
    @PATCH("api/reservations/{id}")
    suspend fun patchReservationStatus(
        @Path("id") id: Int,
        @Body body: StatusPatchDto
    ): ReservationDto

    /** DELETE: eliminar la reserva del servidor. */
    @DELETE("api/reservations/{id}")
    suspend fun deleteReservation(@Path("id") id: Int): DeleteResponseDto
}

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

/** Cuerpo para crear (POST) o reemplazar (PUT) una reserva. */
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

data class DeleteResponseDto(val deleted: Int)

/** Cuerpo de error del servidor: {"error": "...", "fields": {"campo": "mensaje"}}. */
data class ApiErrorDto(
    val error: String?,
    val fields: Map<String, String>?
)
