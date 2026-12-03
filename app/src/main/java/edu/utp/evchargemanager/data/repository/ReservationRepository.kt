package edu.utp.evchargemanager.data.repository

import edu.utp.evchargemanager.data.local.ReservationCacheDao
import edu.utp.evchargemanager.data.local.ReservationCacheEntity
import edu.utp.evchargemanager.data.model.Reservation
import edu.utp.evchargemanager.data.model.ReservationStatus
import edu.utp.evchargemanager.data.remote.ApiErrors
import edu.utp.evchargemanager.data.remote.CheckInDto
import edu.utp.evchargemanager.data.remote.ReservationDto
import edu.utp.evchargemanager.data.remote.ReservationRequestDto
import edu.utp.evchargemanager.data.remote.StatusPatchDto
import edu.utp.evchargemanager.data.remote.VoltioApiService
import edu.utp.evchargemanager.util.ReservationReminders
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
    private val cache: ReservationCacheDao,
    private val reminders: ReservationReminders = ReservationReminders { }
) {

    suspend fun getReservations(username: String): ReservationsResult = try {
        // El servidor identifica al usuario por el token: solo devuelve SUS reservas.
        val items = api.getReservations().map { it.toModel() }
        cache.replaceForUser(username, items.map { it.toCache() })
        reminders.sync(items)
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

    /**
     * Llegada con el QR del cargador. [qrPayload] es el texto leído: "VOLTIO:<idCargador>:<token>".
     * Aquí se valida que el QR sea de Voltio y del cargador reservado; el token lo valida el servidor.
     */
    suspend fun checkIn(reservation: Reservation, qrPayload: String): Reservation {
        // Si la cámara no lee el QR, el conductor puede escribir el código impreso debajo.
        val qr = QrPayload.parse(qrPayload) ?: QrPayload.typed(reservation.chargerId, qrPayload)
            ?: throw IllegalArgumentException("Ese código no es un QR de Voltio.")
        if (qr.chargerId != reservation.chargerId) {
            throw IllegalArgumentException("Ese QR es de otro cargador. Tu reserva es en ${reservation.chargerName}.")
        }
        return api.checkIn(reservation.id, CheckInDto(qr.token)).toModel()
    }

    suspend fun finish(reservationId: Int): Reservation = api.finish(reservationId).toModel()
}

/** Contenido del QR pegado en cada cargador aliado. */
data class QrPayload(val chargerId: Int, val token: String) {
    companion object {
        fun parse(text: String): QrPayload? {
            val parts = text.trim().split(":")
            if (parts.size != 3 || parts[0] != "VOLTIO") return null
            val id = parts[1].toIntOrNull() ?: return null
            return parts[2].takeIf { it.isNotBlank() }?.let { QrPayload(id, it) }
        }

        /** Código escrito a mano (sin el prefijo VOLTIO): se asume que es del cargador reservado. */
        fun typed(chargerId: Int, text: String): QrPayload? =
            text.trim().takeIf { TOKEN_RE.matches(it) }?.let { QrPayload(chargerId, it) }

        private val TOKEN_RE = Regex("^[A-Za-z0-9_-]{8,40}$")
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
