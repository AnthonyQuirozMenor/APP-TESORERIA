package com.tesoreria.escolar.presentation.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Backspace
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tesoreria.escolar.presentation.theme.TreasuryColors

enum class PinMode {
    UNLOCK,
    SETUP,
    DISABLE
}

@Composable
fun PinLockScreen(
    mode: PinMode,
    canResetWithGoogle: Boolean = false,
    onVerifyPin: (String) -> Boolean,
    onPinUnlocked: () -> Unit = {},
    onPinCreated: (String) -> Unit = {},
    onPinDisabled: () -> Unit = {},
    onResetWithGoogle: () -> Unit = {},
    onCancel: (() -> Unit)? = null
) {
    var entered by remember(mode) { mutableStateOf("") }
    var firstSetupPin by remember(mode) { mutableStateOf<String?>(null) }
    var errorMessage by remember(mode) { mutableStateOf<String?>(null) }

    val title = when (mode) {
        PinMode.UNLOCK -> "Tesorería Escolar"
        PinMode.SETUP -> if (firstSetupPin == null) "Crea tu PIN de seguridad" else "Confirma tu PIN"
        PinMode.DISABLE -> "Desactivar PIN"
    }
    val subtitle = when (mode) {
        PinMode.UNLOCK -> "Ingresa tu clave de 4 dígitos para acceder"
        PinMode.SETUP -> if (firstSetupPin == null) "Elige 4 dígitos fáciles de recordar para ti" else "Vuelve a ingresar los mismos 4 dígitos"
        PinMode.DISABLE -> "Ingresa tu PIN actual de 4 dígitos"
    }

    fun handleDigit(digit: String) {
        if (entered.length >= 4) return
        errorMessage = null
        val next = entered + digit
        entered = next
        if (next.length == 4) {
            when (mode) {
                PinMode.UNLOCK -> {
                    if (onVerifyPin(next)) {
                        entered = ""
                        onPinUnlocked()
                    } else {
                        errorMessage = "PIN incorrecto. Intenta de nuevo."
                        entered = ""
                    }
                }
                PinMode.DISABLE -> {
                    if (onVerifyPin(next)) {
                        entered = ""
                        onPinDisabled()
                    } else {
                        errorMessage = "PIN incorrecto."
                        entered = ""
                    }
                }
                PinMode.SETUP -> {
                    if (firstSetupPin == null) {
                        firstSetupPin = next
                        entered = ""
                    } else if (firstSetupPin == next) {
                        entered = ""
                        onPinCreated(next)
                    } else {
                        errorMessage = "Los PIN no coinciden. Vuelve a empezar."
                        firstSetupPin = null
                        entered = ""
                    }
                }
            }
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(TreasuryColors.Primary),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 380.dp)
                .fillMaxWidth()
                .padding(horizontal = 24.dp, vertical = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = Color.White.copy(alpha = 0.14f),
                modifier = Modifier.size(68.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Default.Lock,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = title,
                    color = Color.White,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    color = Color.White.copy(alpha = 0.85f),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center
                )
            }

            // 4 PIN Dots (Yape style)
            Row(
                horizontalArrangement = Arrangement.spacedBy(18.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(vertical = 8.dp)
            ) {
                repeat(4) { index ->
                    val filled = index < entered.length
                    Surface(
                        shape = CircleShape,
                        color = if (filled) TreasuryColors.Secondary else Color.Transparent,
                        border = BorderStroke(2.dp, if (filled) TreasuryColors.Secondary else Color.White.copy(alpha = 0.7f)),
                        modifier = Modifier.size(18.dp)
                    ) {}
                }
            }

            if (errorMessage != null) {
                Surface(
                    color = TreasuryColors.DangerContainer,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(
                        text = errorMessage!!,
                        color = TreasuryColors.Danger,
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                    )
                }
            } else {
                Spacer(Modifier.height(28.dp))
            }

            // Numeric Keypad
            val rows = listOf(
                listOf("1", "2", "3"),
                listOf("4", "5", "6"),
                listOf("7", "8", "9"),
                listOf("", "0", "DEL")
            )
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                rows.forEach { row ->
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(22.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        row.forEach { key ->
                            when (key) {
                                "" -> Spacer(Modifier.size(72.dp))
                                "DEL" -> KeypadCircleButton(
                                    onClick = {
                                        if (entered.isNotEmpty()) {
                                            entered = entered.dropLast(1)
                                            errorMessage = null
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Backspace,
                                        contentDescription = "Borrar",
                                        tint = Color.White,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                                else -> KeypadCircleButton(onClick = { handleDigit(key) }) {
                                    Text(
                                        text = key,
                                        color = Color.White,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            if (mode == PinMode.UNLOCK && canResetWithGoogle) {
                TextButton(onClick = onResetWithGoogle) {
                    Text(
                        "¿Olvidaste tu PIN? Restablecer con Google",
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }
            }
            if (onCancel != null) {
                TextButton(onClick = onCancel) {
                    Text("Cancelar", color = Color.White.copy(alpha = 0.85f))
                }
            }
        }
    }
}

@Composable
private fun KeypadCircleButton(
    onClick: () -> Unit,
    content: @Composable () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.25f)),
        modifier = Modifier.size(72.dp)
    ) {
        Box(contentAlignment = Alignment.Center) {
            content()
        }
    }
}
