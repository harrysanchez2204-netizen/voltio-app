package edu.utp.evchargemanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.utp.evchargemanager.data.model.Reservation
import edu.utp.evchargemanager.data.remote.ApiErrors
import edu.utp.evchargemanager.data.repository.ReservationInput
import edu.utp.evchargemanager.data.repository.ReservationRepository
import edu.utp.evchargemanager.data.repository.SessionRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Estado de la pantalla de reservas. */
data class ReservationsUiState(
    val isLoading: Boolean = false,
    val reservations: List<Reservation> = emptyList(),
    /** true si no hubo conexión y se muestra la copia guardada en Room. */
    val showingCache: Boolean = false,
    /** Error de la última consulta (sin datos que mostrar o sin conexión). */
    val errorMessage: String? = null,
    val hasLoaded: Boolean = false
)

/** Estado del formulario de reserva. */
data class ReservationFormState(
    val isSaving: Boolean = false,
    val errorMessage: String? = null,
    val fieldErrors: Map<String, String> = emptyMap()
)

/**
 * ViewModel del CRUD remoto de reservas (API propia).
 * - Recarga la lista al cambiar de usuario y vacía la del anterior inmediatamente.
 * - [isBusy] bloquea operaciones simultáneas: evita reservas duplicadas por doble toque.
 * - Los errores del servidor (400 / 409) se muestran tal como los explica la API.
 */
class ReservationViewModel(
    private val repository: ReservationRepository,
    private val session: SessionRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(ReservationsUiState())
    val uiState: StateFlow<ReservationsUiState> = _uiState.asStateFlow()

    private val _formState = MutableStateFlow(ReservationFormState())
    val formState: StateFlow<ReservationFormState> = _formState.asStateFlow()

    /** Id de la reserva que se está cancelando o eliminando (para mostrar el progreso en su tarjeta). */
    private val _busyReservationId = MutableStateFlow<Int?>(null)
    val busyReservationId: StateFlow<Int?> = _busyReservationId.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    private var loadJob: Job? = null
    private val isBusy: Boolean get() = _formState.value.isSaving || _busyReservationId.value != null

    init {
        viewModelScope.launch {
            session.currentUser.map { it?.username }.distinctUntilChanged().collect { username ->
                // Nunca se muestran las reservas del usuario anterior.
                loadJob?.cancel()
                _uiState.value = ReservationsUiState()
                _formState.value = ReservationFormState()
                if (username != null) refresh()
            }
        }
    }

    /** GET: consulta las reservas del usuario. Con errores de red usa la copia de Room. */
    fun refresh() {
        val username = session.currentUser.value?.username ?: return
        loadJob?.cancel()
        _uiState.update { it.copy(isLoading = true, errorMessage = null) }
        loadJob = viewModelScope.launch {
            try {
                val result = repository.getReservations(username)
                _uiState.value = ReservationsUiState(
                    isLoading = false,
                    reservations = result.items,
                    showingCache = result.fromCache,
                    errorMessage = result.errorMessage,
                    hasLoaded = true
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isLoading = false, errorMessage = ApiErrors.message(e), hasLoaded = true)
                }
            }
        }
    }

    fun findReservation(id: Int): Reservation? = _uiState.value.reservations.firstOrNull { it.id == id }

    fun clearFormError() {
        _formState.value = ReservationFormState()
    }

    /** POST (nueva) o PUT (edición). [onSuccess] se llama solo si el servidor confirmó. */
    fun save(reservationId: Int?, input: ReservationInput, onSuccess: () -> Unit) {
        val username = session.currentUser.value?.username ?: return
        if (isBusy) return
        _formState.value = ReservationFormState(isSaving = true)
        viewModelScope.launch {
            try {
                if (reservationId == null) repository.create(username, input)
                else repository.update(username, reservationId, input)
                _formState.value = ReservationFormState()
                _messages.send(if (reservationId == null) "Reserva creada en el servidor" else "Reserva actualizada")
                onSuccess()
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _formState.value = ReservationFormState(
                    isSaving = false,
                    errorMessage = ApiErrors.message(e),
                    fieldErrors = ApiErrors.fieldErrors(e)
                )
            }
        }
    }

    /** PATCH: cambia el estado a CANCELLED (libera el cargador en el servidor). */
    fun cancel(reservation: Reservation) = runOnReservation(reservation.id, "Reserva cancelada") {
        repository.cancel(reservation.id)
    }

    /** DELETE: elimina la reserva del servidor. */
    fun delete(reservation: Reservation) = runOnReservation(reservation.id, "Reserva eliminada") {
        repository.delete(reservation.id)
    }

    /** Llegada con el QR del cargador: la reserva pasa a "Cargando". */
    fun checkIn(reservation: Reservation, qrText: String) =
        runOnReservation(reservation.id, "Llegada confirmada. ¡Buena carga!") {
            repository.checkIn(reservation, qrText)
        }

    /** Termina la carga y libera el cargador para el siguiente conductor. */
    fun finish(reservation: Reservation) = runOnReservation(reservation.id, "Carga terminada. Cargador liberado") {
        repository.finish(reservation.id)
    }

    private fun runOnReservation(id: Int, successMessage: String, operation: suspend () -> Unit) {
        if (isBusy) return
        _busyReservationId.value = id
        viewModelScope.launch {
            try {
                operation()
                _messages.send(successMessage)
                refresh()
            } catch (e: CancellationException) {
                throw e
            } catch (e: IllegalArgumentException) {
                _messages.send(e.message ?: "Código no válido")
            } catch (e: Exception) {
                _messages.send(ApiErrors.message(e))
            } finally {
                _busyReservationId.value = null
            }
        }
    }
}
