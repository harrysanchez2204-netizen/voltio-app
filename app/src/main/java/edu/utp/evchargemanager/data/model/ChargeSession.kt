package edu.utp.evchargemanager.data.model

/**
 * Una carga planificada que el usuario guardó en su historial.
 *
 * Los nombres de estación y cargador se guardan como copia ("foto" del momento) para que el
 * historial siga siendo legible aunque después la estación se edite o se elimine.
 */
data class ChargeSession(
    val id: Int,
    val stationId: Int,
    val stationName: String,
    val chargerName: String,
    val connector: ConnectorType,
    val batteryKwh: Double,
    val startPercent: Int,
    val targetPercent: Int,
    val energyKwh: Double,
    val durationMinutes: Int,
    val costCop: Long,
    val createdAt: Long
)

/** Estadísticas calculadas a partir del historial de cargas. */
data class HistoryStats(
    val sessionCount: Int = 0,
    val totalEnergyKwh: Double = 0.0,
    val totalCostCop: Long = 0,
    val averageCostPerKwh: Long = 0
) {
    companion object {
        fun from(sessions: List<ChargeSession>): HistoryStats {
            val energy = sessions.sumOf { it.energyKwh }
            val cost = sessions.sumOf { it.costCop }
            return HistoryStats(
                sessionCount = sessions.size,
                totalEnergyKwh = energy,
                totalCostCop = cost,
                averageCostPerKwh = if (energy > 0) (cost / energy).toLong() else 0
            )
        }
    }
}
