package edu.utp.evchargemanager.data.model

/** Usuario con sesión activa. Nunca se expone la contraseña a la interfaz. */
data class User(
    val id: Int,
    val username: String,
    val fullName: String,
    val themeMode: ThemeMode,
    /** DRIVER (conductor) u OPERATOR (dueño de cargadores). Lo define el servidor. */
    val role: UserRole = UserRole.DRIVER,
    /** false si se entró sin conexión: las funciones del servidor piden volver a iniciar sesión. */
    val isOnline: Boolean = true
) {
    val firstName: String get() = fullName.trim().substringBefore(' ').ifBlank { username }
    val isOperator: Boolean get() = role == UserRole.OPERATOR
}

enum class UserRole(val label: String) {
    DRIVER("Conductor"),
    OPERATOR("Operador de estaciones");

    companion object {
        fun from(name: String?): UserRole = entries.firstOrNull { it.name == name } ?: DRIVER
    }
}

/** Preferencia de tema de cada usuario. AUTO usa el sensor de luz ambiental. */
enum class ThemeMode(val label: String, val description: String) {
    AUTO("Automático", "Usa el sensor de luz: modo noche en lugares oscuros"),
    LIGHT("Claro", "Siempre claro"),
    DARK("Oscuro", "Siempre oscuro");

    companion object {
        fun from(name: String?): ThemeMode = entries.firstOrNull { it.name == name } ?: AUTO
    }
}

/** Reporte de falla de un cargador con su fotografía (cámara). */
data class FaultReport(
    val id: Int,
    val stationId: Int,
    val chargerId: Int,
    val stationName: String,
    val chargerName: String,
    val description: String,
    val photoPath: String,
    val createdAt: Long
)

/** Estados de una reserva en la API propia. */
enum class ReservationStatus(val label: String) {
    ACTIVE("Activa"),
    /** Llegada confirmada con el QR: el conductor está cargando. */
    CHECKED_IN("Cargando"),
    CANCELLED("Cancelada"),
    COMPLETED("Completada"),
    /** No llegó a tiempo: la reserva se liberó para otro conductor. */
    NO_SHOW("No llegó");

    companion object {
        fun from(name: String?): ReservationStatus = entries.firstOrNull { it.name == name } ?: ACTIVE
    }
}

/** Reserva de un cargador (recurso principal de la API propia). [startTimeMillis] en UTC. */
data class Reservation(
    val id: Int,
    val userId: String,
    val stationId: Int,
    val stationName: String,
    val chargerId: Int,
    val chargerName: String,
    val startTimeMillis: Long,
    val durationMinutes: Int,
    val vehiclePlate: String,
    val notes: String,
    val status: ReservationStatus
) {
    val endTimeMillis: Long get() = startTimeMillis + durationMinutes * 60_000L

    /** Activa y todavía no terminada. */
    fun isUpcoming(now: Long = System.currentTimeMillis()): Boolean =
        (status == ReservationStatus.ACTIVE || status == ReservationStatus.CHECKED_IN) && endTimeMillis > now
}

/** Clima actual en la ciudad de una estación (segunda API: Open-Meteo). */
data class StationWeather(
    val city: String,
    val temperatureC: Double,
    val apparentTemperatureC: Double,
    val humidityPercent: Int,
    val precipitationMm: Double,
    val windKmh: Double,
    val weatherCode: Int,
    val isDay: Boolean
) {
    val description: String get() = WeatherCodes.describe(weatherCode)
    val isRaining: Boolean get() = precipitationMm > 0.0 || weatherCode in WeatherCodes.RAIN_CODES
}

/** Traducción de los códigos WMO que entrega Open-Meteo. */
object WeatherCodes {
    val RAIN_CODES = setOf(51, 53, 55, 56, 57, 61, 63, 65, 66, 67, 80, 81, 82, 95, 96, 99)

    fun describe(code: Int): String = when (code) {
        0 -> "Despejado"
        1 -> "Mayormente despejado"
        2 -> "Parcialmente nublado"
        3 -> "Nublado"
        45, 48 -> "Niebla"
        51, 53, 55 -> "Llovizna"
        56, 57 -> "Llovizna helada"
        61 -> "Lluvia débil"
        63 -> "Lluvia moderada"
        65 -> "Lluvia fuerte"
        66, 67 -> "Lluvia helada"
        71, 73, 75, 77 -> "Nieve"
        80, 81, 82 -> "Chubascos"
        85, 86 -> "Chubascos de nieve"
        95 -> "Tormenta eléctrica"
        96, 99 -> "Tormenta con granizo"
        else -> "Condición desconocida"
    }
}
