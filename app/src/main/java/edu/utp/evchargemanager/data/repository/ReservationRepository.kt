package edu.utp.evchargemanager.data.repository

import edu.utp.evchargemanager.data.local.ReservationCacheDao
import edu.utp.evchargemanager.data.local.ReservationCacheEntity
import edu.utp.evchargemanager.data.model.Reservation
import edu.utp.evchargemanager.data.model.ReservationStatus
import edu.utp.evchargemanager.data.remote.ApiErrors
import edu.utp.evchargemanager.data.remote.ReservationDto
import edu.utp.evchargemanager.data.remote.ReservationRequestDto
import edu.utp.evchargemanager.data.remote.StatusPatchDto
import edu.utp.evchargemanager.data.remote.VoltioApiService
import edu.utp.evchargemanager.util.TimeUtils

/** Datos que el formulario envía para crear o editar una reserva. */
data class ReservationInput(
    val stationId: Int,
    val stationName: String,
    val chargerId: Int,
    val chargerName: String,
    val startTimeMillis: Long,
    val durationMinutes: Int,
    val vehiclePlate: String,
    val notes: String
)

/** Resultado de consultar reservas: [fromCache] = true cuando no hubo conexión y se usó Room. */
data class ReservationsResult(
    val items: List<Reservation>,
    val fromCache: Boolean,
    val errorMessage: String? = null
)

/**
 * Repositorio de reservas: CRUD remoto con la API propia (Retrofit) y copia local en Room.
 * - GET: si responde, actualiza la copia de Room; si no hay conexión, devuelve la copia.
 * - POST / PUT / PATCH / DELETE: siempre contra el servidor (no se simulan en memoria).
 */
class ReservationRepository(
    private val api: VoltioApiService,
    private val cache: ReservationCacheDao
) {

    suspend fun getReservations(username: String): ReservationsResult = try {
        val items = api.getReservations(username).map { it.toModel() }
        cache.replaceForUser(username, items.map { it.toCache() })
        ReservationsResult(items, fromCache = false)
    } catch (e: Exception) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        if (!ApiErrors.isNetworkError(e)) throw e
        val cached = cache.getByUser(username).mapNotNull { it.toModel() }
        ReservationsResult(cached, fromCache = true, errorMessage = ApiErrors.message(e))
    }

    suspend fun create(username: String, input: ReservationInput): Reservation =
        api.createReservation(input.toRequest(username)).toModel()

    suspend fun update(username: String, reservationId: Int, input: ReservationInput): Reservation =
        api.updateReservation(reservationId, input.toRequest(username)).toModel()

    suspend fun cancel(reservationId: Int): Reservation =
        api.patchReservationStatus(reservationId, StatusPatchDto(ReservationStatus.CANCELLED.name)).toModel()

    suspend fun delete(reservationId: Int) {
        api.deleteReservation(reservationId)
    }
}

private fun ReservationInput.toRequest(username: String) = ReservationRequestDto(
    userId = username,
    stationId = stationId,
    stationName = stationName,
    chargerId = chargerId,
    chargerName = chargerName,
    startTime = TimeUtils.toIso(startTimeMillis),
    durationMinutes = durationMinutes,
    vehiclePlate = vehiclePlate.trim().uppercase(),
    notes = notes.trim()
)

private fun ReservationDto.toModel() = Reservation(
    id = id,
    userId = userId,
    stationId = stationId,
    stationName = stationName,
    chargerId = chargerId,
    chargerName = chargerName,
    startTimeMillis = TimeUtils.parseIso(startTime) ?: 0L,
    durationMinutes = durationMinutes,
    vehiclePlate = vehiclePlate,
    notes = notes.orEmpty(),
    status = ReservationStatus.from(status)
)

private fun Reservation.toCache() = ReservationCacheEntity(
    id = id,
    userId = userId,
    stationId = stationId,
    stationName = stationName,
    chargerId = chargerId,
    chargerName = chargerName,
    startTime = TimeUtils.toIso(startTimeMillis),
    durationMinutes = durationMinutes,
    vehiclePlate = vehiclePlate,
    notes = notes,
    status = status.name
)

private fun ReservationCacheEntity.toModel(): Reservation? {
    val start = TimeUtils.parseIso(startTime) ?: return null
    return Reservation(
        id = id,
        userId = userId,
        stationId = stationId,
        stationName = stationName,
        chargerId = chargerId,
        chargerName = chargerName,
        startTimeMillis = start,
        durationMinutes = durationMinutes,
        vehiclePlate = vehiclePlate,
        notes = notes,
        status = ReservationStatus.from(status)
    )
}
