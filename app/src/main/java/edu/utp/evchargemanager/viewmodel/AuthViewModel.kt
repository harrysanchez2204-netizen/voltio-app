package edu.utp.evchargemanager.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import edu.utp.evchargemanager.data.model.ThemeMode
import edu.utp.evchargemanager.data.model.User
import edu.utp.evchargemanager.data.repository.AuthResult
import edu.utp.evchargemanager.data.repository.SessionRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** ViewModel de inicio de sesión, registro, cierre de sesión y preferencia de tema. */
class AuthViewModel(
    private val session: SessionRepository
) : ViewModel() {

    val currentUser: StateFlow<User?> = session.currentUser
    val isRestoring: StateFlow<Boolean> = session.isRestoring

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _errorMessage = MutableStateFlow<String?>(null)
    val errorMessage: StateFlow<String?> = _errorMessage.asStateFlow()

    init {
        viewModelScope.launch { session.restore() }
    }

    fun login(username: String, password: String) = authenticate { session.login(username, password) }

    fun register(fullName: String, username: String, password: String) =
        authenticate { session.register(fullName, username, password) }

    fun logout() {
        _errorMessage.value = null
        session.logout()
    }

    fun clearError() {
        _errorMessage.value = null
    }

    fun changeThemeMode(mode: ThemeMode) {
        viewModelScope.launch { session.updateThemeMode(mode) }
    }

    /** Ignora toques repetidos mientras se valida (prevención de envíos duplicados). */
    private fun authenticate(operation: suspend () -> AuthResult) {
        if (_isLoading.value) return
        _isLoading.value = true
        _errorMessage.value = null
        viewModelScope.launch {
            try {
                when (val result = operation()) {
                    is AuthResult.Success -> Unit
                    is AuthResult.Error -> _errorMessage.value = result.message
                }
            } finally {
                _isLoading.value = false
            }
        }
    }
}
