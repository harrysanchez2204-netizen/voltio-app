package edu.utp.evchargemanager

import edu.utp.evchargemanager.data.ChargeCalculator
import edu.utp.evchargemanager.data.ReservationValidators
import edu.utp.evchargemanager.data.model.Charger
import edu.utp.evchargemanager.data.model.ChargerStatus
import edu.utp.evchargemanager.data.model.ConnectorType
import edu.utp.evchargemanager.data.model.Reservation
import edu.utp.evchargemanager.data.model.ReservationStatus
import edu.utp.evchargemanager.data.model.ThemeMode
import edu.utp.evchargemanager.sensor.AmbientLightPolicy
import edu.utp.evchargemanager.util.TimeUtils
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de la lógica del proyecto final: sensor, clima, reservas y fechas de la API. */
class FinalProjectLogicTest {

    // ---------- Sensor de luz (histéresis) ----------

    @Test
    fun lightPolicy_entersNightModeOnlyWhenDark() {
        assertTrue(AmbientLightPolicy.shouldUseDark(currentlyDark = false, lux = 5f))
        assertFalse(AmbientLightPolicy.shouldUseDark(currentlyDark = true, lux = 500f))
    }

    @Test
    fun lightPolicy_keepsCurrentModeInsideHysteresisBand() {
        // Entre 15 y 40 lux no cambia: evita parpadeos con sombras.
        assertTrue(AmbientLightPolicy.shouldUseDark(currentlyDark = true, lux = 25f))
        assertFalse(AmbientLightPolicy.shouldUseDark(currentlyDark = false, lux = 25f))
    }

    // ---------- Segunda API: ajuste por temperatura ----------

    private val charger = Charger(1, "A1", ConnectorType.CCS2, 60, 2000, ChargerStatus.AVAILABLE)

    @Test
    fun temperature_idealRangeDoesNotChangeTime() {
        val base = ChargeCalculator.estimate(60.0, 20, 80, charger)
        val mild = ChargeCalculator.estimate(60.0, 20, 80, charger, ambientTemperatureC = 22.0)
        assertEquals(base.durationMinutes, mild.durationMinutes)
        assertEquals(0, mild.weatherAdjustmentPercent)
    }

    @Test
    fun temperature_coldMakesChargingSlowerButCostsTheSame() {
        val base = ChargeCalculator.estimate(60.0, 20, 80, charger)
        val cold = ChargeCalculator.estimate(60.0, 20, 80, charger, ambientTemperatureC = 5.0)
        assertEquals(20, cold.weatherAdjustmentPercent)
        assertTrue(cold.durationMinutes > base.durationMinutes)
        assertEquals(base.totalCostCop, cold.totalCostCop)
    }

    @Test
    fun temperature_withoutWeatherDataHasNoAdjustment() {
        assertEquals(0, ChargeCalculator.temperatureAdjustmentPercent(null))
        assertEquals(12, ChargeCalculator.temperatureAdjustmentPercent(38.0))
    }

    // ---------- Reservas ----------

    @Test
    fun plate_acceptsColombianFormatsAndNormalizes() {
        assertNull(ReservationValidators.validatePlate("abc-123"))
        assertNull(ReservationValidators.validatePlate("XYZ12D"))
        assertEquals("ABC123", ReservationValidators.normalizePlate(" abc 123 "))
        assertNotNull(ReservationValidators.validatePlate("AB123"))
        assertNotNull(ReservationValidators.validatePlate(""))
    }

    @Test
    fun reservation_durationAndStartRules() {
        assertNull(ReservationValidators.validateDuration(60))
        assertNotNull(ReservationValidators.validateDuration(10))
        assertNotNull(ReservationValidators.validateDuration(300))
        val now = 1_000_000L
        assertNotNull(ReservationValidators.validateStart(now - 1, now))
        assertNull(ReservationValidators.validateStart(now + 60_000, now))
        // Al editar sin cambiar la hora no se exige que sea futura.
        assertNull(ReservationValidators.validateStart(now - 1, now, isNew = false))
    }

    @Test
    fun reservation_isUpcomingOnlyWhenActiveAndNotFinished() {
        val start = 10_000_000L
        fun reservation(status: ReservationStatus) = Reservation(
            1, "ana", 1, "Hub", 11, "A1", start, 60, "ABC123", "", status
        )
        assertTrue(reservation(ReservationStatus.ACTIVE).isUpcoming(now = start + 30 * 60_000L))
        assertFalse(reservation(ReservationStatus.ACTIVE).isUpcoming(now = start + 61 * 60_000L))
        assertFalse(reservation(ReservationStatus.CANCELLED).isUpcoming(now = start))
    }

    @Test
    fun faultDescription_requiresUsefulText() {
        assertNotNull(ReservationValidators.validateFaultDescription("roto"))
        assertNull(ReservationValidators.validateFaultDescription("El conector CCS2 no encaja"))
    }

    // ---------- Fechas de la API (ISO-8601 UTC) ----------

    @Test
    fun isoDates_roundTrip() {
        val iso = "2026-11-30T15:00:00Z"
        val millis = TimeUtils.parseIso(iso)
        assertNotNull(millis)
        assertEquals(iso, TimeUtils.toIso(millis!!))
        assertNull(TimeUtils.parseIso("no es una fecha"))
    }

    @Test
    fun themeMode_unknownValueFallsBackToAuto() {
        assertEquals(ThemeMode.DARK, ThemeMode.from("DARK"))
        assertEquals(ThemeMode.AUTO, ThemeMode.from("otro"))
        assertEquals(ThemeMode.AUTO, ThemeMode.from(null))
    }

    @Test
    fun countdown_isShortAndNeverShowsZeroMinutes() {
        val minute = 60_000L
        assertEquals("Ahora", TimeUtils.formatCountdown(0))
        assertEquals("En 1 min", TimeUtils.formatCountdown(10_000))
        assertEquals("En 25 min", TimeUtils.formatCountdown(25 * minute))
        assertEquals("En 2 h", TimeUtils.formatCountdown(120 * minute))
        assertEquals("En 2 h 10 min", TimeUtils.formatCountdown(130 * minute))
        assertEquals("En 1 día", TimeUtils.formatCountdown(30 * 60 * minute))
        assertEquals("En 3 días", TimeUtils.formatCountdown(3 * 24 * 60 * minute))
    }
}
