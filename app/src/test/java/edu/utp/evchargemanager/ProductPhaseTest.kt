package edu.utp.evchargemanager

import edu.utp.evchargemanager.data.model.ChargerStatus
import edu.utp.evchargemanager.data.model.Reservation
import edu.utp.evchargemanager.data.model.ReservationStatus
import edu.utp.evchargemanager.data.model.UserRole
import edu.utp.evchargemanager.data.repository.QrPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pruebas de la Fase 4: QR de llegada, estados calculados, roles y ciclo de vida de reservas. */
class ProductPhaseTest {

    @Test
    fun qrPayload_parsesOnlyVoltioCodes() {
        assertEquals(QrPayload(11, "abcDEF123_-x"), QrPayload.parse("VOLTIO:11:abcDEF123_-x"))
        assertEquals(QrPayload(11, "tok12345"), QrPayload.parse("  VOLTIO:11:tok12345 \n"))
        assertNull(QrPayload.parse("https://ejemplo.com"))
        assertNull(QrPayload.parse("VOLTIO:once:tok12345"))
        assertNull(QrPayload.parse("VOLTIO:11:"))
        assertNull(QrPayload.parse("OTRA:11:tok12345"))
    }

    @Test
    fun typedCode_isAcceptedForTheReservedCharger() {
        assertEquals(QrPayload(14, "Ab3_x-9Qz1"), QrPayload.typed(14, " Ab3_x-9Qz1 "))
        assertNull(QrPayload.typed(14, "corto"))
        assertNull(QrPayload.typed(14, "con espacios dentro"))
    }

    @Test
    fun reservedStatus_isComputedNotManual() {
        assertFalse(ChargerStatus.RESERVED in ChargerStatus.manual)
        assertEquals(4, ChargerStatus.manual.size)
        assertTrue(ChargerStatus.RESERVED.isOperational)
        assertTrue(ChargerStatus.OCCUPIED.isOperational)
        assertFalse(ChargerStatus.MAINTENANCE.isOperational)
        assertFalse(ChargerStatus.OUT_OF_SERVICE.isOperational)
    }

    @Test
    fun userRole_fallsBackToDriver() {
        assertEquals(UserRole.OPERATOR, UserRole.from("OPERATOR"))
        assertEquals(UserRole.DRIVER, UserRole.from(null))
        assertEquals(UserRole.DRIVER, UserRole.from("ADMIN"))
    }

    @Test
    fun chargingReservation_staysUpcomingUntilFinished() {
        val now = System.currentTimeMillis()
        fun reservation(status: ReservationStatus) = Reservation(
            id = 1, userId = "ana", stationId = 1, stationName = "Hub", chargerId = 11, chargerName = "A1",
            startTimeMillis = now - 10 * 60_000, durationMinutes = 60, vehiclePlate = "ABC123", notes = "",
            status = status
        )
        assertTrue(reservation(ReservationStatus.CHECKED_IN).isUpcoming(now))
        assertFalse(reservation(ReservationStatus.NO_SHOW).isUpcoming(now))
        assertEquals(ReservationStatus.NO_SHOW, ReservationStatus.from("NO_SHOW"))
    }
}
