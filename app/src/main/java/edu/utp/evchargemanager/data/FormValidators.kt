package edu.utp.evchargemanager.data

/**
 * Validaciones de los formularios de estación y cargador.
 * Cada función devuelve el mensaje de error, o null si el valor es válido.
 * Es lógica pura (sin Compose ni Room) para poder probarla con tests unitarios.
 */
object FormValidators {

    const val MIN_NAME_LENGTH = 3
    const val MAX_TEXT_LENGTH = 60
    const val MIN_POWER_KW = 3
    const val MAX_POWER_KW = 400
    const val MIN_PRICE_COP = 100
    const val MAX_PRICE_COP = 10_000

    fun validateName(text: String): String? {
        val clean = text.trim()
        return when {
            clean.isEmpty() -> "El nombre es obligatorio"
            clean.length < MIN_NAME_LENGTH -> "Debe tener al menos $MIN_NAME_LENGTH caracteres"
            clean.length > MAX_TEXT_LENGTH -> "Máximo $MAX_TEXT_LENGTH caracteres"
            else -> null
        }
    }

    fun validateRequired(text: String, fieldName: String): String? {
        val clean = text.trim()
        return when {
            clean.isEmpty() -> "$fieldName es obligatorio"
            clean.length > MAX_TEXT_LENGTH * 2 -> "Máximo ${MAX_TEXT_LENGTH * 2} caracteres"
            else -> null
        }
    }

    fun validatePower(text: String): String? {
        val value = text.trim().toIntOrNull() ?: return "Escribe un número entero, por ejemplo 22"
        return if (value !in MIN_POWER_KW..MAX_POWER_KW) {
            "La potencia debe estar entre $MIN_POWER_KW y $MAX_POWER_KW kW"
        } else {
            null
        }
    }

    fun validatePrice(text: String): String? {
        val value = text.trim().toIntOrNull() ?: return "Escribe un número entero, por ejemplo 1500"
        return if (value !in MIN_PRICE_COP..MAX_PRICE_COP) {
            "La tarifa debe estar entre $MIN_PRICE_COP y $MAX_PRICE_COP COP/kWh"
        } else {
            null
        }
    }

    /** Evita dos cargadores con el mismo nombre dentro de una estación. */
    fun validateUniqueChargerName(name: String, existingNames: List<String>): String? =
        if (existingNames.any { it.trim().equals(name.trim(), ignoreCase = true) }) {
            "Ya existe un cargador con ese nombre en la estación"
        } else {
            null
        }
}
