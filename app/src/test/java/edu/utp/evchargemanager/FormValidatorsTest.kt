package edu.utp.evchargemanager

import edu.utp.evchargemanager.data.FormValidators
import edu.utp.evchargemanager.data.model.ChargeSession
import edu.utp.evchargemanager.data.model.ConnectorType
import edu.utp.evchargemanager.data.model.HistoryStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Pruebas de las validaciones de formularios y de las estadísticas del historial. */
class FormValidatorsTest {

    @Test
    fun name_requiredAndMinimumLength() {
        assertNotNull(FormValidators.validateName("   "))
        assertNotNull(FormValidators.validateName("Ab"))
        assertNull(FormValidators.validateName("  Hub Norte "))
    }

    @Test
    fun power_mustBeIntegerInRange() {
        assertNotNull(FormValidators.validatePower(""))
        assertNotNull(FormValidators.validatePower("abc"))
        assertNotNull(FormValidators.validatePower("2"))
        assertNotNull(FormValidators.validatePower("401"))
        assertNull(FormValidators.validatePower("22"))
        assertNull(FormValidators.validatePower("400"))
    }

    @Test
    fun price_mustBeIntegerInRange() {
        assertNotNull(FormValidators.validatePrice("50"))
        assertNotNull(FormValidators.validatePrice("99999999999"))
        assertNull(FormValidators.validatePrice("1500"))
    }

    @Test
    fun chargerName_mustBeUniqueIgnoringCase() {
        val existing = listOf("Cargador A1", "Cargador A2")
        assertNotNull(FormValidators.validateUniqueChargerName(" cargador a1 ", existing))
        assertNull(FormValidators.validateUniqueChargerName("Cargador B1", existing))
    }

    @Test
    fun historyStats_sumsEnergyAndCost() {
        fun session(id: Int, energy: Double, cost: Long) = ChargeSession(
            id = id, stationId = 1, stationName = "Hub", chargerName = "A1",
            connector = ConnectorType.CCS2, batteryKwh = 60.0, startPercent = 20,
            targetPercent = 80, energyKwh = energy, durationMinutes = 30, costCop = cost,
            createdAt = 0L
        )
        val stats = HistoryStats.from(listOf(session(1, 30.0, 60_000), session(2, 10.0, 20_000)))
        assertEquals(2, stats.sessionCount)
        assertEquals(40.0, stats.totalEnergyKwh, 0.001)
        assertEquals(80_000L, stats.totalCostCop)
        assertEquals(2_000L, stats.averageCostPerKwh)

        assertEquals(HistoryStats(), HistoryStats.from(emptyList()))
    }
}
