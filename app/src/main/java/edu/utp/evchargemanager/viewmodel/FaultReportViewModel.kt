package edu.utp.evchargemanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.utp.evchargemanager.data.model.FaultReport
import edu.utp.evchargemanager.data.repository.FaultReportInput
import edu.utp.evchargemanager.data.repository.FaultReportRepository
import edu.utp.evchargemanager.data.repository.PhotoStorage
import edu.utp.evchargemanager.data.repository.SessionRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File

/** ViewModel de los reportes de fallas con foto (cámara) del usuario activo. */
@OptIn(ExperimentalCoroutinesApi::class)
class FaultReportViewModel(
    private val repository: FaultReportRepository,
    private val session: SessionRepository,
    private val photos: PhotoStorage
) : ViewModel() {

    val reports: StateFlow<List<FaultReport>> = session.currentUser
        .flatMapLatest { user -> if (user == null) flowOf(emptyList()) else repository.reportsFor(user.id) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = _messages.receiveAsFlow()

    fun newPhotoFile(): File = photos.newPhotoFile()

    fun isValidPhoto(path: String?): Boolean = path != null && photos.isValidPhoto(path)

    /** Borra una foto que no se usó (se canceló la cámara, se repitió o se descartó el reporte). */
    fun discardPhoto(path: String?) {
        viewModelScope.launch { photos.delete(path) }
    }

    fun save(input: FaultReportInput, onSaved: () -> Unit) {
        val user = session.currentUser.value ?: return
        if (_isSaving.value) return
        _isSaving.value = true
        viewModelScope.launch {
            try {
                val shared = repository.create(user.id, input)
                val base = if (input.markInMaintenance) "Reporte guardado. ${input.chargerName} quedó en mantenimiento"
                else "Reporte de falla guardado"
                _messages.send(if (shared) "$base y compartido con otros conductores" else "$base solo en este teléfono")
                onSaved()
            } catch (e: Exception) {
                _messages.send("No se pudo guardar el reporte: ${e.message}")
            } finally {
                _isSaving.value = false
            }
        }
    }

    fun delete(reportId: Int) {
        val user = session.currentUser.value ?: return
        viewModelScope.launch {
            repository.delete(user.id, reportId)
            _messages.send("Reporte eliminado")
        }
    }
}
