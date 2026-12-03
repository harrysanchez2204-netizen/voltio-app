package edu.utp.evchargemanager.data.repository

import android.content.Context
import edu.utp.evchargemanager.data.PasswordHasher
import edu.utp.evchargemanager.data.local.UserEntity
import edu.utp.evchargemanager.data.local.VoltioDatabase
import edu.utp.evchargemanager.data.local.toModel
import edu.utp.evchargemanager.data.model.ThemeMode
import edu.utp.evchargemanager.data.model.User
import edu.utp.evchargemanager.data.model.UserRole
import edu.utp.evchargemanager.data.remote.ApiErrors
import edu.utp.evchargemanager.data.remote.AuthResponseDto
import edu.utp.evchargemanager.data.remote.LoginRequestDto
import edu.utp.evchargemanager.data.remote.NetworkModule
import edu.utp.evchargemanager.data.remote.RegisterRequestDto
import edu.utp.evchargemanager.data.remote.VoltioApiService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import retrofit2.HttpException

/** Resultado de iniciar sesión o registrarse. */
sealed interface AuthResult {
    data class Success(val user: User) : AuthResult
    data class Error(val message: String) : AuthResult
}

/**
 * Sesión del usuario activo (única fuente de verdad para "quién está usando la app").
 *
 * Desde la versión 4 las cuentas viven en el SERVIDOR (token firmado + rol):
 * - Con conexión: se valida contra la API v2 y se guarda el token. El usuario local de Room se
 *   conserva (mismo id) para no perder favoritas, historial ni reportes.
 * - Cuentas creadas en versiones anteriores (solo en el teléfono): al entrar se crean en el
 *   servidor con los mismos datos, sin que el usuario haga nada.
 * - Sin conexión: se permite entrar con la contraseña guardada (hash) en "modo sin conexión";
 *   las funciones del servidor piden volver a iniciar sesión.
 */
class SessionRepository(
    context: Context,
    private val database: VoltioDatabase,
    private val api: VoltioApiService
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
            val token = prefs.getString(KEY_TOKEN, null)
            // Sin token (sesión de una versión anterior o modo sin conexión) se pide entrar de nuevo,
            // así la cuenta se vincula con el servidor.
            if (savedId != NO_USER && token != null) {
                NetworkModule.authToken = token
                _currentUser.value = userDao.findById(savedId)?.toModel()?.copy(
                    role = UserRole.from(prefs.getString(KEY_ROLE, null)),
                    isOnline = true
                )
            }
        } finally {
            _isRestoring.value = false
        }
    }

    suspend fun login(username: String, password: String): AuthResult {
        database.ensureSeeded(appContext)
        val clean = username.trim().lowercase()
        if (clean.isBlank() || password.isBlank()) return AuthResult.Error("Escribe tu usuario y contraseña")
        val local = userDao.findByUsername(clean)
        return try {
            val auth = try {
                api.login(LoginRequestDto(clean, password))
            } catch (e: HttpException) {
                // Cuenta creada solo en el teléfono (versión anterior): se migra al servidor.
                if (e.code() == 401 && local != null && local.passwordHash == PasswordHasher.hash(password)) {
                    api.register(RegisterRequestDto(clean, local.fullName, password))
                } else throw e
            }
            AuthResult.Success(startOnlineSession(auth, password))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            when {
                ApiErrors.isNetworkError(e) && local != null && local.passwordHash == PasswordHasher.hash(password) ->
                    AuthResult.Success(startOfflineSession(local))
                ApiErrors.isNetworkError(e) ->
                    AuthResult.Error("Sin conexión con el servidor. Para entrar por primera vez necesitas internet.")
                e is HttpException && e.code() == 401 -> AuthResult.Error("Usuario o contraseña incorrectos")
                else -> AuthResult.Error(ApiErrors.message(e))
            }
        }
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
            AuthResult.Success(startOnlineSession(api.register(RegisterRequestDto(clean, name, password)), password))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is HttpException && e.code() == 409) AuthResult.Error("El usuario «$clean» ya está registrado")
            else AuthResult.Error(ApiErrors.message(e))
        }
    }

    fun logout() {
        prefs.edit().remove(KEY_USER_ID).remove(KEY_TOKEN).remove(KEY_ROLE).apply()
        NetworkModule.authToken = null
        _currentUser.value = null
    }

    suspend fun updateThemeMode(mode: ThemeMode) {
        val user = _currentUser.value ?: return
        userDao.updateThemeMode(user.id, mode.name)
        _currentUser.value = user.copy(themeMode = mode)
    }

    /** Vincula la cuenta del servidor con el usuario local (lo crea si no existe) y guarda el token. */
    private suspend fun startOnlineSession(auth: AuthResponseDto, password: String): User {
        val remote = auth.user
        val hash = PasswordHasher.hash(password)
        val existing = userDao.findByUsername(remote.username)
        val localId = if (existing != null) {
            userDao.updateCredentials(existing.id, hash, remote.fullName)
            existing.id
        } else {
            userDao.insert(
                UserEntity(username = remote.username, fullName = remote.fullName, passwordHash = hash,
                    themeMode = ThemeMode.AUTO.name)
            ).toInt()
        }
        val theme = ThemeMode.from(existing?.themeMode)
        val user = User(localId, remote.username, remote.fullName, theme, UserRole.from(remote.role), isOnline = true)
        prefs.edit()
            .putInt(KEY_USER_ID, localId)
            .putString(KEY_TOKEN, auth.token)
            .putString(KEY_ROLE, remote.role)
            .apply()
        NetworkModule.authToken = auth.token
        _currentUser.value = user
        return user
    }

    private fun startOfflineSession(local: UserEntity): User {
        val user = local.toModel().copy(role = UserRole.from(prefs.getString(KEY_ROLE, null)), isOnline = false)
        prefs.edit().putInt(KEY_USER_ID, user.id).remove(KEY_TOKEN).apply()
        NetworkModule.authToken = null
        _currentUser.value = user
        return user
    }

    private companion object {
        const val KEY_USER_ID = "user_id"
        const val KEY_TOKEN = "token"
        const val KEY_ROLE = "role"
        const val NO_USER = -1
        val USERNAME_RE = Regex("^[a-z0-9_]{3,20}$")
    }
}
