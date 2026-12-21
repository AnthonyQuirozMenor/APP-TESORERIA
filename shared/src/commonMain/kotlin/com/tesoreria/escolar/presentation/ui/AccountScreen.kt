package com.tesoreria.escolar.presentation.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.tesoreria.escolar.presentation.theme.TreasuryColors
import com.tesoreria.escolar.presentation.viewmodel.AccountUiState

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountScreen(
    uiState: AccountUiState,
    hasPin: Boolean,
    onSetupOrChangePin: () -> Unit,
    onDisablePin: () -> Unit,
    onLockApp: () -> Unit,
    onBack: () -> Unit,
    onLinkGoogle: () -> Unit,
    onSyncNow: () -> Unit,
    onSignOut: () -> Unit,
    onClearMessages: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(uiState.message, uiState.errorMessage) {
        val text = uiState.errorMessage ?: uiState.message
        if (text != null) {
            snackbarHostState.showSnackbar(text)
            onClearMessages()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Cuenta y Respaldo", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TreasuryColors.Primary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            contentAlignment = Alignment.TopCenter
        ) {
            Card(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
            ) {
                Column(
                    modifier = Modifier.padding(22.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    if (uiState.session.isAuthenticated) {
                        Surface(
                            color = TreasuryColors.SecondaryContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Icon(Icons.Default.CloudDone, contentDescription = null, tint = TreasuryColors.Secondary)
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    uiState.session.displayName ?: "Cuenta Google vinculada",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    uiState.session.email.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TreasuryColors.TextSecondary
                                )
                            }
                        }

                        Text(
                            "Todos tus cambios se guardan automáticamente en la nube de forma privada. Si cambias de celular o abres la app en tu PC con este mismo Gmail, todo aparecerá al instante.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TreasuryColors.TextSecondary
                        )

                        OutlinedButton(
                            onClick = onSignOut,
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Cerrar sesión (volver a Invitado)")
                        }
                    } else {
                        Text(
                            "Estás usando el Modo Invitado",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = TreasuryColors.Primary
                        )
                        Text(
                            "Todos tus datos están guardados en este dispositivo y funcionan sin internet. Al vincular tu cuenta de Google, subiremos automáticamente todo lo que ya registraste sin perder nada.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TreasuryColors.TextSecondary
                        )

                        Button(
                            onClick = onLinkGoogle,
                            enabled = uiState.isCloudConfigured,
                            modifier = Modifier.fillMaxWidth().height(52.dp),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text("Vincular con Google ahora")
                        }

                        if (!uiState.isCloudConfigured) {
                            Text(
                                "Nota técnica: agrega SUPABASE_ANON_KEY en local.properties y vuelve a compilar para habilitar la sincronización en la nube.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TreasuryColors.Amber
                            )
                        }
                    }

                    HorizontalDivider()

                    // Seguridad PIN estilo Yape
                    Text(
                        "Seguridad · PIN de 4 dígitos",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = TreasuryColors.Primary
                    )
                    Text(
                        if (hasPin) {
                            "PIN activo ✓. Se solicitará tu clave de 4 dígitos al abrir la app para evitar cambios o borrados por terceros."
                        } else {
                            "Protege tu tesorería con un PIN de 4 dígitos al abrir la app (estilo Yape)."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TreasuryColors.TextSecondary
                    )
                    Button(
                        onClick = onSetupOrChangePin,
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.Lock, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (hasPin) "Cambiar PIN de 4 dígitos" else "Activar PIN de 4 dígitos")
                    }
                    if (hasPin) {
                        OutlinedButton(
                            onClick = onLockApp,
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Text("Bloquear app ahora")
                        }
                        OutlinedButton(
                            onClick = onDisablePin,
                            modifier = Modifier.fillMaxWidth().height(46.dp)
                        ) {
                            Text("Desactivar PIN")
                        }
                    }
                }
            }
        }
    }
}
