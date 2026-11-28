package edu.utp.evchargemanager.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Conversión de fechas entre la API (ISO-8601 en UTC, por ejemplo "2026-11-30T15:00:00Z")
 * y la interfaz (hora local del teléfono). Usa SimpleDateFormat para funcionar desde API 24.
 */
object TimeUtils {

    private const val ISO_PATTERN = "yyyy-MM-dd'T'HH:mm:ss'Z'"
    private val spanish: Locale = Locale.forLanguageTag("es-CO")

    private fun isoFormat() = SimpleDateFormat(ISO_PATTERN, Locale.US).apply {
        timeZone = TimeZone.getTimeZone("UTC")
    }

    fun toIso(millis: Long): String = isoFormat().format(Date(millis))

    fun parseIso(value: String): Long? = runCatching { isoFormat().parse(value)?.time }.getOrNull()

    /** "sáb 30 nov, 3:00 p. m." */
    fun formatDayTime(millis: Long): String =
        SimpleDateFormat("EEE d MMM, h:mm a", spanish).format(Date(millis))

    /** "3:00 p. m." */
    fun formatTime(millis: Long): String = SimpleDateFormat("h:mm a", spanish).format(Date(millis))

    /** "sábado 30 de noviembre" */
    fun formatLongDate(millis: Long): String =
        SimpleDateFormat("EEEE d 'de' MMMM", spanish).format(Date(millis))

    /** Combina un día (millis UTC del DatePicker) con una hora y minuto locales. */
    fun combine(dateUtcMillis: Long, hour: Int, minute: Int): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = dateUtcMillis }
        return Calendar.getInstance().apply {
            clear()
            set(utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH), hour, minute)
        }.timeInMillis
    }

    /** Día local de [millis] expresado como medianoche UTC (lo que espera el DatePicker). */
    fun toDatePickerMillis(millis: Long): Long {
        val local = Calendar.getInstance().apply { timeInMillis = millis }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH))
        }.timeInMillis
    }

    fun hourOf(millis: Long): Int = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.HOUR_OF_DAY)
    fun minuteOf(millis: Long): Int = Calendar.getInstance().apply { timeInMillis = millis }.get(Calendar.MINUTE)

    /** Próxima hora "redonda" con al menos 30 minutos de margen (valor inicial del formulario). */
    fun nextSlot(now: Long = System.currentTimeMillis()): Long =
        Calendar.getInstance().apply {
            timeInMillis = now + 30 * 60_000L
            set(Calendar.MINUTE, if (get(Calendar.MINUTE) < 30) 30 else 0)
            if (get(Calendar.MINUTE) == 0) add(Calendar.HOUR_OF_DAY, 1)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
}
