package com.tesoreria.escolar.domain.calculator

import kotlin.math.abs
import kotlin.math.roundToLong

object MoneyFormatter {
    fun formatSoles(cents: Long): String {
        val negative = cents < 0
        val absCents = abs(cents)
        val whole = absCents / 100
        val decimal = (absCents % 100).toString().padStart(2, '0')
        val prefix = if (negative) "-S/ " else "S/ "
        return "$prefix$whole.$decimal"
    }

    fun parseToCents(raw: String): Long? {
        val normalized = raw
            .trim()
            .replace("S/", "", ignoreCase = true)
            .replace(" ", "")
            .replace(",", ".")
        if (normalized.isEmpty()) return null
        val parsed = normalized.toDoubleOrNull() ?: return null
        if (parsed.isNaN() || parsed.isInfinite()) return null
        return (parsed * 100.0).roundToLong()
    }
}
