package com.tesoreria.escolar.presentation.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

object TreasuryColors {
    val Primary = Color(0xFF1E3A8A)
    val PrimaryLight = Color(0xFF2563EB)
    val PrimaryContainer = Color(0xFFDBEAFE)
    val Secondary = Color(0xFF059669)
    val SecondaryContainer = Color(0xFFD1FAE5)
    val Amber = Color(0xFFD97706)
    val AmberContainer = Color(0xFFFEF3C7)
    val Danger = Color(0xFFDC2626)
    val DangerContainer = Color(0xFFFEE2E2)
    val Background = Color(0xFFF8FAFC)
    val Surface = Color(0xFFFFFFFF)
    val TextPrimary = Color(0xFF0F172A)
    val TextSecondary = Color(0xFF475569)
    val Border = Color(0xFFE2E8F0)
}

private val AppColorScheme = lightColorScheme(
    primary = TreasuryColors.Primary,
    onPrimary = Color.White,
    primaryContainer = TreasuryColors.PrimaryContainer,
    onPrimaryContainer = TreasuryColors.Primary,
    secondary = TreasuryColors.Secondary,
    onSecondary = Color.White,
    secondaryContainer = TreasuryColors.SecondaryContainer,
    onSecondaryContainer = Color(0xFF065F46),
    background = TreasuryColors.Background,
    onBackground = TreasuryColors.TextPrimary,
    surface = TreasuryColors.Surface,
    onSurface = TreasuryColors.TextPrimary,
    surfaceVariant = Color(0xFFF1F5F9),
    onSurfaceVariant = TreasuryColors.TextSecondary,
    error = TreasuryColors.Danger,
    errorContainer = TreasuryColors.DangerContainer,
    outline = TreasuryColors.Border
)

@Composable
fun TreasuryTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = AppColorScheme,
        content = content
    )
}
