package edu.utp.evchargemanager.data

import java.security.MessageDigest

/** Convierte la contraseña en un hash SHA-256 para no guardarla en texto plano en Room. */
object PasswordHasher {
    fun hash(password: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(password.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
