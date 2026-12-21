package com.tesoreria.escolar.presentation.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.tesoreria.escolar.domain.calculator.MoneyFormatter
import com.tesoreria.escolar.domain.model.CardFrequency
import com.tesoreria.escolar.domain.model.CardSummary
import com.tesoreria.escolar.presentation.theme.TreasuryColors
import com.tesoreria.escolar.presentation.viewmodel.DashboardUiState
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    uiState: DashboardUiState,
    onOpenCard: (String) -> Unit,
    onOpenAccount: () -> Unit,
    onSyncNow: () -> Unit,
    onCreateCard: (
        title: String,
        description: String?,
        groupLabel: String?,
        frequency: CardFrequency,
        totalPeriods: Int,
        startDate: LocalDate,
        unitAmountCents: Long,
        multiplyByChildren: Boolean,
        onCreated: () -> Unit
    ) -> Unit,
    onClearMessages: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showCreateDialog by remember { mutableStateOf(false) }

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
                title = {
                    Column {
                        Text("Tesorería Escolar", fontWeight = FontWeight.Bold)
                        Text(
                            text = if (uiState.session.isAuthenticated) {
                                uiState.session.email ?: "Cuenta Google"
                            } else {
                                "Modo Invitado (local)"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TreasuryColors.Primary,
                    titleContentColor = Color.White,
                    actionIconContentColor = Color.White
                ),
                actions = {
                    if (uiState.session.isAuthenticated) {
                        IconButton(onClick = onSyncNow, enabled = !uiState.isSyncing) {
                            if (uiState.isSyncing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = Color.White,
                                    strokeWidth = 2.dp
                                )
                            } else {
                                Icon(Icons.Default.Sync, contentDescription = "Sincronizar")
                            }
                        }
                    }
                    IconButton(onClick = onOpenAccount) {
                        Icon(
                            imageVector = if (uiState.session.isAuthenticated) Icons.Default.CloudDone else Icons.Default.AccountCircle,
                            contentDescription = "Cuenta y respaldo"
                        )
                    }
                }
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = { showCreateDialog = true },
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text("Nueva tarjeta") },
                containerColor = TreasuryColors.Primary,
                contentColor = Color.White
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyColumn(
                modifier = Modifier.widthIn(max = 900.dp).fillMaxSize().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                if (!uiState.session.isAuthenticated) {
                    item {
                        GuestBackupBanner(onLinkClick = onOpenAccount)
                    }
                }

                if (uiState.cards.isEmpty() && !uiState.isLoading) {
                    item {
                        EmptyCardsState(onCreateClick = { showCreateDialog = true })
                    }
                } else {
                    items(uiState.cards, key = { it.card.id }) { summary ->
                        FundCardSummaryItem(
                            summary = summary,
                            onClick = { onOpenCard(summary.card.id) }
                        )
                    }
                    item { Spacer(Modifier.height(72.dp)) }
                }
            }
        }
    }

    if (showCreateDialog) {
        CreateCardDialog(
            onDismiss = { showCreateDialog = false },
            onConfirm = { title, desc, group, freq, periods, startDate, unitCents, multiply ->
                onCreateCard(title, desc, group, freq, periods, startDate, unitCents, multiply) {
                    showCreateDialog = false
                }
            }
        )
    }
}

@Composable
private fun GuestBackupBanner(onLinkClick: () -> Unit) {
    Surface(
        color = TreasuryColors.AmberContainer,
        shape = RoundedCornerShape(14.dp),
        modifier = Modifier.fillMaxWidth().clickable { onLinkClick() }
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Icon(Icons.Default.CloudOff, contentDescription = null, tint = TreasuryColors.Amber)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    "Modo Invitado (solo en este equipo)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = TreasuryColors.TextPrimary
                )
                Text(
                    "Vincula con Google para respaldar tus datos en la nube sin perder nada.",
                    style = MaterialTheme.typography.bodySmall,
                    color = TreasuryColors.TextSecondary
                )
            }
            TextButton(onClick = onLinkClick) {
                Text("Vincular")
            }
        }
    }
}

@Composable
private fun EmptyCardsState(onCreateClick: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                "Aún no tienes tarjetas",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )
            Text(
                "Crea tu primera tarjeta (por ejemplo: \"Gas\", \"Pago de fichas\" o \"Cuota mensual\") y comienza a registrar padres y pagos.",
                style = MaterialTheme.typography.bodyMedium,
                color = TreasuryColors.TextSecondary
            )
            Spacer(Modifier.height(4.dp))
            Button(onClick = onCreateClick) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Crear primera tarjeta")
            }
        }
    }
}

@Composable
private fun FundCardSummaryItem(
    summary: CardSummary,
    onClick: () -> Unit
) {
    val card = summary.card
    val balance = summary.balance
    val progress = if (balance.expectedTotalCents > 0L) {
        (balance.collectedFromParentsCents.toFloat() / balance.expectedTotalCents.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }

    Card(
        modifier = Modifier.fillMaxWidth().clickable { onClick() },
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = card.title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = TreasuryColors.Primary
                    )
                    val subtitle = buildString {
                        append("${card.frequency.label} · ${MoneyFormatter.formatSoles(card.unitAmountCents)}")
                        if (card.frequency != CardFrequency.ONE_TIME) {
                            append(" x ${card.totalPeriods} ${card.frequency.unitPlural}")
                        }
                        if (!card.groupLabel.isNullOrBlank()) {
                            append(" · ${card.groupLabel}")
                        }
                    }
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TreasuryColors.TextSecondary
                    )
                }
                Surface(
                    shape = RoundedCornerShape(999.dp),
                    color = TreasuryColors.PrimaryContainer
                ) {
                    Text(
                        text = "${balance.membersCount} padres",
                        style = MaterialTheme.typography.labelMedium,
                        color = TreasuryColors.Primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricColumn("En caja", MoneyFormatter.formatSoles(balance.cashBalanceCents), TreasuryColors.Secondary)
                MetricColumn("Recaudado", MoneyFormatter.formatSoles(balance.collectedFromParentsCents), TreasuryColors.Primary)
                MetricColumn("Por cobrar", MoneyFormatter.formatSoles(balance.pendingToCollectCents), TreasuryColors.Danger)
            }

            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = TreasuryColors.Secondary,
                trackColor = TreasuryColors.Border
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "${balance.fullyPaidMembersCount}/${balance.membersCount} padres al día",
                    style = MaterialTheme.typography.labelSmall,
                    color = TreasuryColors.TextSecondary
                )
                Text(
                    "Egresos: ${MoneyFormatter.formatSoles(balance.expensesCents)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = TreasuryColors.TextSecondary
                )
            }
        }
    }
}

@Composable
private fun MetricColumn(label: String, value: String, color: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = TreasuryColors.TextSecondary)
        Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = color)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CreateCardDialog(
    onDismiss: () -> Unit,
    onConfirm: (
        title: String,
        description: String?,
        groupLabel: String?,
        frequency: CardFrequency,
        totalPeriods: Int,
        startDate: LocalDate,
        unitAmountCents: Long,
        multiplyByChildren: Boolean
    ) -> Unit
) {
    val today = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date }
    var title by remember { mutableStateOf("") }
    var groupLabel by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var frequency by remember { mutableStateOf(CardFrequency.MONTHLY) }
    var periodsText by remember { mutableStateOf("10") }
    var unitAmountText by remember { mutableStateOf("3.00") }
    var multiplyByChildren by remember { mutableStateOf(true) }
    var localError by remember { mutableStateOf<String?>(null) }

    val parsedCents = MoneyFormatter.parseToCents(unitAmountText) ?: 0L
    val parsedPeriods = if (frequency == CardFrequency.ONE_TIME) 1 else (periodsText.toIntOrNull() ?: 1).coerceAtLeast(1)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nueva tarjeta de cobro", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it; localError = null },
                    label = { Text("Nombre de la tarjeta *") },
                    placeholder = { Text("Ej. Gas, Pago de fichas, Aniversario") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = groupLabel,
                    onValueChange = { groupLabel = it },
                    label = { Text("Salón o grupo (opcional)") },
                    placeholder = { Text("Ej. 3ro A o Toda la escuela") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Concurrencia / Frecuencia", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardFrequency.entries.forEach { freq ->
                        FilterChip(
                            selected = frequency == freq,
                            onClick = { frequency = freq },
                            label = { Text(freq.label) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = unitAmountText,
                        onValueChange = { unitAmountText = it; localError = null },
                        label = { Text("Cuota (S/) *") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    if (frequency != CardFrequency.ONE_TIME) {
                        OutlinedTextField(
                            value = periodsText,
                            onValueChange = { periodsText = it.filter(Char::isDigit); localError = null },
                            label = { Text("N° ${frequency.unitPlural} *") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Multiplicar por cantidad de hijos", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                        Text(
                            "Si un padre tiene 2 hijos pagará el doble automáticamente.",
                            style = MaterialTheme.typography.bodySmall,
                            color = TreasuryColors.TextSecondary
                        )
                    }
                    Switch(checked = multiplyByChildren, onCheckedChange = { multiplyByChildren = it })
                }

                if (parsedCents > 0L) {
                    val oneChildTotal = parsedCents * parsedPeriods
                    val twoChildPeriod = if (multiplyByChildren) parsedCents * 2 else parsedCents
                    val twoChildTotal = twoChildPeriod * parsedPeriods
                    Surface(
                        color = TreasuryColors.PrimaryContainer.copy(alpha = 0.6f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp)) {
                            Text("Vista previa de cuota:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                            Text(
                                "1 hijo: ${MoneyFormatter.formatSoles(parsedCents)} x $parsedPeriods = ${MoneyFormatter.formatSoles(oneChildTotal)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                            if (multiplyByChildren) {
                                Text(
                                    "2 hijos: ${MoneyFormatter.formatSoles(twoChildPeriod)} x $parsedPeriods = ${MoneyFormatter.formatSoles(twoChildTotal)}",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    label = { Text("Nota / Descripción (opcional)") },
                    modifier = Modifier.fillMaxWidth()
                )

                localError?.let {
                    Text(it, color = TreasuryColors.Danger, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cents = MoneyFormatter.parseToCents(unitAmountText)
                    val periods = if (frequency == CardFrequency.ONE_TIME) 1 else periodsText.toIntOrNull()
                    when {
                        title.isBlank() -> localError = "Escribe el nombre de la tarjeta."
                        cents == null || cents <= 0L -> localError = "Ingresa una cuota válida (ej. 3.00)."
                        periods == null || periods < 1 -> localError = "Ingresa la cantidad de periodos."
                        else -> onConfirm(
                            title,
                            description.ifBlank { null },
                            groupLabel.ifBlank { null },
                            frequency,
                            periods,
                            today,
                            cents,
                            multiplyByChildren
                        )
                    }
                }
            ) {
                Text("Crear tarjeta")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
