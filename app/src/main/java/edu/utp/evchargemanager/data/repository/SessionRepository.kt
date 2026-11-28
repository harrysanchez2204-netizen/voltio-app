package edu.utp.evchargemanager.data.repository

import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import edu.utp.evchargemanager.data.PasswordHasher
import edu.utp.evchargemanager.data.local.UserEntity
import edu.utp.evchargemanager.data.local.VoltioDatabase
import edu.utp.evchargemanager.data.local.toModel
import edu.utp.evchargemanager.data.model.ThemeMode
import edu.utp.evchargemanager.data.model.User
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Resultado de iniciar sesión o registrarse. */
sealed interface AuthResult {
    data class Success(val user: User) : AuthResult
    data class Error(val message: String) : AuthResult
}

/**
 * Sesión del usuario activo (única fuente de verdad para "quién está usando la app").
 * Todos los ViewModel observan [currentUser]: al cambiar de usuario, cada pantalla vuelve
 * a consultar SOLO los datos del nuevo usuario.
 *
 * El id del usuario se guarda en SharedPreferences para mantener la sesión al reabrir la app.
 */
class SessionRepository(
    context: Context,
    private val database: VoltioDatabase
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("voltio_session", Context.MODE_PRIVATE)
    private val userDao = database.userDao()

    private val _currentUser = MutableStateFlow<User?>(null)
    val currentUser: StateFlow<User?> = _currentUser.asStateFlow()

    private val _isRestoring = MutableStateFlow(true)
    /** true mientras se revisa si había una sesión guardada (evita mostrar el login un instante). */
    val isRestoring: StateFlow<Boolean> = _isRestoring.asStateFlow()

    /** Prepara los datos iniciales y recupera la sesión guardada, si existe. */
    suspend fun restore() {
        try {
            database.ensureSeeded(appContext)
            val savedId = prefs.getInt(KEY_USER_ID, NO_USER)
            if (savedId != NO_USER) {
                _currentUser.value = userDao.findById(savedId)?.toModel()
            }
        } finally {
            _isRestoring.value = false
        }
    }

    suspend fun login(username: String, password: String): AuthResult {
        database.ensureSeeded(appContext)
        val clean = username.trim().lowercase()
        if (clean.isBlank() || password.isBlank()) return AuthResult.Error("Escribe tu usuario y contraseña")
        val entity = userDao.findByUsername(clean) ?: return AuthResult.Error("El usuario «$clean» no existe")
        if (entity.passwordHash != PasswordHasher.hash(password)) return AuthResult.Error("Contraseña incorrecta")
        return AuthResult.Success(entity.toModel().also(::startSession))
    }

    suspend fun register(fullName: String, username: String, password: String): AuthResult {
        database.ensureSeeded(appContext)
        val name = fullName.trim()
        val clean = username.trim().lowercase()
        when {
            name.length < 3 -> return AuthResult.Error("Escribe tu nombre completo")
            !USERNAME_RE.matches(clean) ->
                return AuthResult.Error("El usuario debe tener de 3 a 20 letras o números, sin espacios")
            password.length < 4 -> return AuthResult.Error("La contraseña debe tener al menos 4 caracteres")
        }
        return try {
            val id = userDao.insert(
                UserEntity(
                    username = clean,
                    fullName = name,
                    passwordHash = PasswordHasher.hash(password),
                    themeMode = ThemeMode.AUTO.name
                )
            ).toInt()
            AuthResult.Success(User(id, clean, name, ThemeMode.AUTO).also(::startSession))
        } catch (e: SQLiteConstraintException) {
            AuthResult.Error("El usuario «$clean» ya está registrado")
        }
    }

    fun logout() {
        prefs.edit().remove(KEY_USER_ID).apply()
        _currentUser.value = null
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        val user = _currentUser.value ?: return
        userDao.updateThemeMode(user.id, mode.name)
        _currentUser.value = user.copy(themeMode = mode)
    }

    private fun startSession(user: User) {
        prefs.edit().putInt(KEY_USER_ID, user.id).apply()
        _currentUser.value = user
    }

    private companion object {
        const val KEY_USER_ID = "user_id"
        const val NO_USER = -1
        val USERNAME_RE = Regex("^[a-z0-9_]{3,20}$")
    }
}
