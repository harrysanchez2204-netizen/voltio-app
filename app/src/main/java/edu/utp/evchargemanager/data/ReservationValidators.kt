package edu.utp.evchargemanager.data

/**
 * Validaciones del formulario de reservas (las mismas reglas que aplica el servidor,
 * para avisar al usuario antes de enviar). Devuelven el mensaje de error o null.
 */
object ReservationValidators {

    const val MIN_DURATION = 15
    const val MAX_DURATION = 240
    private val PLATE = Regex("^[A-Z]{3}[0-9]{2}[0-9A-Z]$")

    /** Placa colombiana: carro ABC123 o moto ABC12D. Acepta espacios y guion. */
    fun normalizePlate(text: String): String = text.replace(" ", "").replace("-", "").uppercase()

    fun validatePlate(text: String): String? {
        val plate = normalizePlate(text)
        return when {
            plate.isEmpty() -> "La placa es obligatoria"
            !PLATE.matches(plate) -> "Placa inválida. Ejemplo: ABC123"
            else -> null
        }
    }

    fun validateDuration(minutes: Int): String? =
        if (minutes !in MIN_DURATION..MAX_DURATION) "La duración debe estar entre $MIN_DURATION y $MAX_DURATION minutos" else null

    fun validateStart(startMillis: Long, now: Long = System.currentTimeMillis(), isNew: Boolean = true): String? =
        if (isNew && startMillis < now) "La hora de inicio ya pasó. Elige una hora futura" else null

    fun validateNotes(text: String): String? = if (text.trim().length > 200) "Máximo 200 caracteres" else null

    fun validateFaultDescription(text: String): String? {
        val clean = text.trim()
        return when {
            clean.length < 10 -> "Describe la falla con al menos 10 caracteres"
            clean.length > 300 -> "Máximo 300 caracteres"
            else -> null
        }
    }
}
