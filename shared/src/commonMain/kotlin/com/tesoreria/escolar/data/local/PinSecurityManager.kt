package com.tesoreria.escolar.data.local

import com.russhwolf.settings.Settings

class PinSecurityManager(private val settings: Settings) {

    fun hasPin(): Boolean = !settings.getStringOrNull(KEY_PIN_HASH).isNullOrBlank()

    fun savePin(pin: String) {
        require(pin.length == 4 && pin.all(Char::isDigit)) { "El PIN debe tener 4 dígitos." }
        val salt = UuidGenerator.randomUuid()
        val digest = computeHash(salt, pin)
        settings.putString(KEY_PIN_SALT, salt)
        settings.putString(KEY_PIN_HASH, digest)
    }

    fun verifyPin(pin: String): Boolean {
        val salt = settings.getStringOrNull(KEY_PIN_SALT) ?: return false
        val expected = settings.getStringOrNull(KEY_PIN_HASH) ?: return false
        return computeHash(salt, pin) == expected
    }

    fun clearPin() {
        settings.remove(KEY_PIN_SALT)
        settings.remove(KEY_PIN_HASH)
    }

    private fun computeHash(salt: String, pin: String): String {
        var state = "$salt:tesoreria-pin:$pin"
        repeat(1024) { round ->
            var h1 = -3750763034362895579L
            var h2 = 0x9E3779B97F4A7C15uL.toLong()
            for (ch in state) {
                val c = ch.code.toLong()
                h1 = (h1 xor c) * 1099511628211L
                h2 = (h2 xor (c + round)) * 6364136223846793005L + 1442695040888963407L
            }
            state = "${h1.toString(16)}:${h2.toString(16)}"
        }
        return state
    }

    private companion object {
        const val KEY_PIN_SALT = "security_pin_salt"
        const val KEY_PIN_HASH = "security_pin_hash"
    }
}
