package edu.utp.evchargemanager.data.model

/** Estados posibles de un punto de carga. [label] es el texto que ve el usuario. */
enum class ChargerStatus(val label: String, val isManual: Boolean = true) {
    AVAILABLE("Disponible"),
    OCCUPIED("Ocupado"),
    /** Calculado por el servidor: hay una reserva en los próximos 30 minutos. No se elige a mano. */
    RESERVED("Reservado", isManual = false),
    MAINTENANCE("En mantenimiento"),
    OUT_OF_SERVICE("Fuera de servicio");

    /** Se puede reservar en otro horario: el cargador funciona aunque ahora esté en uso o reservado. */
    val isOperational: Boolean get() = this == AVAILABLE || this == OCCUPIED || this == RESERVED

    companion object {
        /** Estados que el usuario puede fijar en los formularios. */
        val manual: List<ChargerStatus> get() = entries.filter { it.isManual }
    }
}

/** Tipos de conector de carga que manejan las estaciones. */
enum class ConnectorType(val label: String) {
    TYPE_2("Tipo 2"),
    CCS2("CCS2"),
    CHADEMO("CHAdeMO")
}

/**
 * Un punto de carga (cargador) dentro de una estación.
 *
 * @property powerKw potencia máxima en kilovatios.
 * @property pricePerKwh tarifa en pesos colombianos (COP) por kWh.
 */
data class Charger(
    val id: Int,
    val name: String,
    val connector: ConnectorType,
    val powerKw: Int,
    val pricePerKwh: Int,
    val status: ChargerStatus,
    /** Reportes de falla abiertos (compartidos por todos los conductores, vienen del servidor). */
    val openReports: Int = 0
) {
    val isAvailable: Boolean get() = status == ChargerStatus.AVAILABLE

    /** Se considera carga rápida a partir de 50 kW (corriente continua). */
    val isFastCharger: Boolean get() = powerKw >= FAST_CHARGE_MIN_KW

    companion object {
        const val FAST_CHARGE_MIN_KW = 50
    }
}

/**
 * Información principal del negocio: una estación de carga con sus cargadores.
 * Las propiedades calculadas evitan repetir esa lógica en cada pantalla.
 *
 * @property isFavorite se guarda en Room, por eso las favoritas se conservan al cerrar la app.
 */
data class Station(
    val id: Int,
    val name: String,
    val city: String,
    val address: String,
    val openingHours: String,
    val chargers: List<Charger>,
    val isFavorite: Boolean = false,
    /** Estación aliada de Voltio: se puede reservar y su operador atiende las fallas. */
    val isPartner: Boolean = false,
    val latitude: Double? = null,
    val longitude: Double? = null
) {
    val hasLocation: Boolean get() = latitude != null && longitude != null

    val totalChargers: Int get() = chargers.size
    val availableCount: Int get() = chargers.count { it.isAvailable }
    val maxPowerKw: Int get() = chargers.maxOfOrNull { it.powerKw } ?: 0
    val connectorTypes: List<ConnectorType> get() = chargers.map { it.connector }.distinct()

    fun supports(connector: ConnectorType): Boolean = chargers.any { it.connector == connector }
}
