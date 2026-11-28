package edu.utp.evchargemanager.data.repository

import edu.utp.evchargemanager.data.ChargeEstimate
import edu.utp.evchargemanager.data.local.ChargeSessionDao
import edu.utp.evchargemanager.data.local.ChargeSessionEntity
import edu.utp.evchargemanager.data.local.toModel
import edu.utp.evchargemanager.data.model.ChargeSession
import edu.utp.evchargemanager.data.model.Charger
import edu.utp.evchargemanager.data.model.Station
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** Repositorio del historial de cargas planificadas. Cada usuario tiene su propio historial. */
class ChargeHistoryRepository(private val dao: ChargeSessionDao) {

    fun sessionsFor(userId: Int): Flow<List<ChargeSession>> =
        dao.observeAll(userId).map { rows -> rows.map { it.toModel() } }

    suspend fun saveSession(
        userId: Int,
        station: Station,
        charger: Charger,
        batteryKwh: Double,
        startPercent: Int,
        targetPercent: Int,
        estimate: ChargeEstimate,
        createdAt: Long = System.currentTimeMillis()
    ) {
        dao.insert(
            ChargeSessionEntity(
                userId = userId,
                stationId = station.id,
                stationName = station.name,
                chargerName = charger.name,
                connector = charger.connector.name,
                batteryKwh = batteryKwh,
                startPercent = startPercent,
                targetPercent = targetPercent,
                energyKwh = estimate.energyKwh,
                durationMinutes = estimate.durationMinutes,
                costCop = estimate.totalCostCop,
                createdAt = createdAt
            )
        )
    }

    suspend fun deleteSession(userId: Int, sessionId: Int) = dao.delete(userId, sessionId)

    suspend fun clearHistory(userId: Int) = dao.deleteAll(userId)
}
