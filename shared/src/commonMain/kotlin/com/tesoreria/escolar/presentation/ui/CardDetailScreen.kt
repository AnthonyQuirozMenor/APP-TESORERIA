package com.tesoreria.escolar.presentation.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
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
import com.tesoreria.escolar.domain.calculator.LedgerCalculator
import com.tesoreria.escolar.domain.calculator.MoneyFormatter
import com.tesoreria.escolar.domain.model.CardBalance
import com.tesoreria.escolar.domain.model.CardFrequency
import com.tesoreria.escolar.domain.model.CardTransaction
import com.tesoreria.escolar.domain.model.FundCard
import com.tesoreria.escolar.domain.model.MemberLedger
import com.tesoreria.escolar.domain.model.Parent
import com.tesoreria.escolar.domain.model.PaymentMethod
import com.tesoreria.escolar.domain.model.PeriodState
import com.tesoreria.escolar.domain.model.TransactionType
import com.tesoreria.escolar.presentation.theme.TreasuryColors
import com.tesoreria.escolar.presentation.viewmodel.CardDetailUiState
import com.tesoreria.escolar.presentation.viewmodel.MemberFilter
import kotlinx.datetime.Clock
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardDetailScreen(
    uiState: CardDetailUiState,
    onBack: () -> Unit,
    onSearchChange: (String) -> Unit,
    onFilterChange: (MemberFilter) -> Unit,
    onAddParent: (existingParentId: String?, name: String, phone: String?, children: Int, periods: Int?, onOk: () -> Unit) -> Unit,
    onUpdateMember: (memberId: String, children: Int, periods: Int, onOk: () -> Unit) -> Unit,
    onRemoveMember: (memberId: String) -> Unit,
    onRecordPayment: (memberId: String, amountCents: Long, method: PaymentMethod, note: String?, onOk: () -> Unit) -> Unit,
    onDeletePayment: (paymentId: String) -> Unit,
    onAddTransaction: (type: TransactionType, concept: String, amountCents: Long, date: LocalDate, note: String?, onOk: () -> Unit) -> Unit,
    onDeleteTransaction: (txId: String) -> Unit,
    onDeleteCard: () -> Unit,
    onExportPdf: () -> Unit,
    onClearMessages: () -> Unit
) {
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableStateOf(0) }
    var showAddParentDialog by remember { mutableStateOf(false) }
    var showDeleteCardDialog by remember { mutableStateOf(false) }
    var paymentTargetLedger by remember { mutableStateOf<MemberLedger?>(null) }
    var editTargetLedger by remember { mutableStateOf<MemberLedger?>(null) }
    var newTransactionType by remember { mutableStateOf<TransactionType?>(null) }

    LaunchedEffect(uiState.message, uiState.errorMessage) {
        val text = uiState.errorMessage ?: uiState.message
        if (text != null) {
            snackbarHostState.showSnackbar(text)
            onClearMessages()
        }
    }

    val snapshot = uiState.snapshot

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(snapshot?.card?.title ?: "Tarjeta", fontWeight = FontWeight.Bold)
                        snapshot?.card?.let { c ->
                            Text(
                                "${c.frequency.label} · ${MoneyFormatter.formatSoles(c.unitAmountCents)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Volver")
                    }
                },
                actions = {
                    IconButton(onClick = onExportPdf, enabled = snapshot != null && !uiState.isExportingPdf) {
                        if (uiState.isExportingPdf) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = "Exportar PDF")
                        }
                    }
                    if (snapshot != null) {
                        IconButton(onClick = { showDeleteCardDialog = true }) {
                            Icon(Icons.Default.Delete, contentDescription = "Eliminar tarjeta")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = TreasuryColors.Primary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        }
    ) { padding ->
        if (snapshot == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            TabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Padres (${snapshot.memberLedgers.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Ingresos/Egresos") }
                )
                Tab(
                    selected = selectedTab == 2,
                    onClick = { selectedTab = 2 },
                    text = { Text("Balance y PDF") }
                )
            }

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.TopCenter
            ) {
                when (selectedTab) {
                    0 -> ParentsTabContent(
                        ledgers = snapshot.memberLedgers,
                        searchQuery = uiState.searchQuery,
                        filter = uiState.filter,
                        onSearchChange = onSearchChange,
                        onFilterChange = onFilterChange,
                        onAddParentClick = { showAddParentDialog = true },
                        onPayClick = { paymentTargetLedger = it },
                        onEditMemberClick = { editTargetLedger = it },
                        onDeletePayment = onDeletePayment
                    )
                    1 -> TransactionsTabContent(
                        transactions = snapshot.transactions,
                        onAddExpense = { newTransactionType = TransactionType.EXPENSE },
                        onAddIncome = { newTransactionType = TransactionType.INCOME },
                        onDeleteTransaction = onDeleteTransaction
                    )
                    2 -> BalanceTabContent(
                        balance = snapshot.balance,
                        isExportingPdf = uiState.isExportingPdf,
                        onExportPdf = onExportPdf
                    )
                }
            }
        }
    }

    if (showAddParentDialog && snapshot != null) {
        val assignedParentIds = snapshot.memberLedgers.map { it.member.parentId }.toSet()
        val availableParents = uiState.allParents.filterNot { it.id in assignedParentIds }
        AddParentDialog(
            card = snapshot.card,
            availableParents = availableParents,
            onDismiss = { showAddParentDialog = false },
            onConfirm = { existingId, name, phone, children, periods ->
                onAddParent(existingId, name, phone, children, periods) {
                    showAddParentDialog = false
                }
            }
        )
    }

    paymentTargetLedger?.let { target ->
        if (snapshot != null) {
            RecordPaymentDialog(
                card = snapshot.card,
                ledger = target,
                onDismiss = { paymentTargetLedger = null },
                onConfirm = { amountCents, method, note ->
                    onRecordPayment(target.member.id, amountCents, method, note) {
                        paymentTargetLedger = null
                    }
                }
            )
        }
    }

    editTargetLedger?.let { target ->
        if (snapshot != null) {
            EditMemberDialog(
                card = snapshot.card,
                ledger = target,
                onDismiss = { editTargetLedger = null },
                onConfirm = { children, periods ->
                    onUpdateMember(target.member.id, children, periods) {
                        editTargetLedger = null
                    }
                },
                onRemove = {
                    onRemoveMember(target.member.id)
                    editTargetLedger = null
                }
            )
        }
    }

    newTransactionType?.let { type ->
        AddTransactionDialog(
            type = type,
            onDismiss = { newTransactionType = null },
            onConfirm = { concept, amountCents, date, note ->
                onAddTransaction(type, concept, amountCents, date, note) {
                    newTransactionType = null
                }
            }
        )
    }

    if (showDeleteCardDialog && snapshot != null) {
        AlertDialog(
            onDismissRequest = { showDeleteCardDialog = false },
            title = { Text("¿Eliminar tarjeta \"${snapshot.card.title}\"?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Esta tarjeta tiene ${snapshot.balance.membersCount} padre(s) y ${MoneyFormatter.formatSoles(snapshot.balance.cashBalanceCents)} en caja. " +
                        "Se eliminará de este dispositivo y de la nube."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteCardDialog = false
                        onDeleteCard()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = TreasuryColors.Danger)
                ) {
                    Text("Sí, eliminar")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteCardDialog = false }) { Text("Cancelar") }
            }
        )
    }
}

@Composable
private fun ParentsTabContent(
    ledgers: List<MemberLedger>,
    searchQuery: String,
    filter: MemberFilter,
    onSearchChange: (String) -> Unit,
    onFilterChange: (MemberFilter) -> Unit,
    onAddParentClick: () -> Unit,
    onPayClick: (MemberLedger) -> Unit,
    onEditMemberClick: (MemberLedger) -> Unit,
    onDeletePayment: (String) -> Unit
) {
    val filtered = remember(ledgers, searchQuery, filter) {
        ledgers.filter { ledger ->
            val matchesQuery = searchQuery.isBlank() ||
                ledger.member.parentName.contains(searchQuery.trim(), ignoreCase = true)
            val matchesFilter = when (filter) {
                MemberFilter.ALL -> true
                MemberFilter.PENDING -> !ledger.isFullyPaid
                MemberFilter.PAID -> ledger.isFullyPaid
            }
            matchesQuery && matchesFilter
        }
    }

    LazyColumn(
        modifier = Modifier.widthIn(max = 900.dp).fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        placeholder = { Text("Buscar padre o madre...") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    Button(
                        onClick = onAddParentClick,
                        modifier = Modifier.height(54.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text("Agregar")
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MemberFilter.entries.forEach { f ->
                        FilterChip(
                            selected = filter == f,
                            onClick = { onFilterChange(f) },
                            label = { Text(f.label) }
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            if (ledgers.isEmpty()) "Aún no hay padres en esta tarjeta" else "No hay resultados para tu búsqueda",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (ledgers.isEmpty()) {
                            Text(
                                "Agrégales conforme se acerquen a pagar. Por defecto se suman con 1 hijo y puedes cambiar a 2 o más en un toque.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TreasuryColors.TextSecondary
                            )
                            Button(onClick = onAddParentClick) {
                                Icon(Icons.Default.PersonAdd, contentDescription = null)
                                Spacer(Modifier.width(6.dp))
                                Text("Agregar primer padre")
                            }
                        }
                    }
                }
            }
        } else {
            items(filtered, key = { it.member.id }) { ledger ->
                MemberLedgerCard(
                    ledger = ledger,
                    onPayClick = { onPayClick(ledger) },
                    onEditClick = { onEditMemberClick(ledger) },
                    onDeletePayment = onDeletePayment
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemberLedgerCard(
    ledger: MemberLedger,
    onPayClick: () -> Unit,
    onEditClick: () -> Unit,
    onDeletePayment: (String) -> Unit
) {
    var showPaymentsHistory by remember { mutableStateOf(false) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = ledger.member.parentName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    val hijosText = if (ledger.member.childrenCount == 1) "1 hijo" else "${ledger.member.childrenCount} hijos"
                    Text(
                        text = "$hijosText · Cuota ${MoneyFormatter.formatSoles(ledger.member.periodAmountCents)} · Total ${MoneyFormatter.formatSoles(ledger.member.totalExpectedCents)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TreasuryColors.TextSecondary
                    )
                }
                IconButton(onClick = onEditClick) {
                    Icon(Icons.Default.Edit, contentDescription = "Editar hijos/cuota", tint = TreasuryColors.TextSecondary)
                }
            }

            // Visual auto-marked periods (months / weeks / days)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ledger.periods.forEach { period ->
                    val (bg, fg, suffix) = when (period.state) {
                        PeriodState.PAID -> Triple(TreasuryColors.SecondaryContainer, Color(0xFF065F46), " ✓")
                        PeriodState.PARTIAL -> Triple(
                            TreasuryColors.AmberContainer,
                            Color(0xFF92400E),
                            " (${MoneyFormatter.formatSoles(period.paidCents)})"
                        )
                        PeriodState.PENDING -> Triple(Color(0xFFF1F5F9), TreasuryColors.TextSecondary, "")
                    }
                    Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = "${period.label}$suffix",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (period.state == PeriodState.PAID) FontWeight.Bold else FontWeight.Normal,
                            color = fg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Pagado: ${MoneyFormatter.formatSoles(ledger.totalPaidCents)}",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = TreasuryColors.Secondary
                    )
                    Text(
                        text = if (ledger.remainingCents == 0L) {
                            "Al día ✓"
                        } else {
                            "Falta: ${MoneyFormatter.formatSoles(ledger.remainingCents)}"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ledger.remainingCents == 0L) TreasuryColors.Secondary else TreasuryColors.Danger
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    if (ledger.payments.isNotEmpty()) {
                        TextButton(onClick = { showPaymentsHistory = !showPaymentsHistory }) {
                            Text(if (showPaymentsHistory) "Ocultar pagos" else "Pagos (${ledger.payments.size})")
                        }
                    }
                    Button(
                        onClick = onPayClick,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = TreasuryColors.Secondary)
                    ) {
                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Pagar")
                    }
                }
            }

            if (showPaymentsHistory && ledger.payments.isNotEmpty()) {
                HorizontalDivider()
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ledger.payments.forEach { payment ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "${MoneyFormatter.formatSoles(payment.amountCents)} · ${payment.paymentMethod.label}",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                if (!payment.note.isNullOrBlank()) {
                                    Text(payment.note, style = MaterialTheme.typography.labelSmall, color = TreasuryColors.TextSecondary)
                                }
                            }
                            IconButton(onClick = { onDeletePayment(payment.id) }, modifier = Modifier.size(32.dp)) {
                                Icon(Icons.Default.Delete, contentDescription = "Anular pago", tint = TreasuryColors.Danger, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TransactionsTabContent(
    transactions: List<CardTransaction>,
    onAddExpense: () -> Unit,
    onAddIncome: () -> Unit,
    onDeleteTransaction: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.widthIn(max = 900.dp).fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Button(
                    onClick = onAddExpense,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = TreasuryColors.Danger),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.ArrowDownward, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Registrar Egreso")
                }
                Button(
                    onClick = onAddIncome,
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = TreasuryColors.Secondary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.ArrowUpward, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Ingreso Extra")
                }
            }
        }

        if (transactions.isEmpty()) {
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("Sin egresos ni ingresos extras", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Aquí puedes anotar compras (ej. balón de gas, copias) o ingresos adicionales (ej. rifas, saldo anterior).",
                            style = MaterialTheme.typography.bodySmall,
                            color = TreasuryColors.TextSecondary
                        )
                    }
                }
            }
        } else {
            items(transactions, key = { it.id }) { tx ->
                val isIncome = tx.type == TransactionType.INCOME
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(tx.concept, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${tx.transactionDate} · ${tx.type.label}" + if (!tx.note.isNullOrBlank()) " · ${tx.note}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = TreasuryColors.TextSecondary
                            )
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = (if (isIncome) "+" else "-") + MoneyFormatter.formatSoles(tx.amountCents),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isIncome) TreasuryColors.Secondary else TreasuryColors.Danger
                            )
                            IconButton(onClick = { onDeleteTransaction(tx.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Eliminar", tint = TreasuryColors.TextSecondary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun BalanceTabContent(
    balance: CardBalance,
    isExportingPdf: Boolean,
    onExportPdf: () -> Unit
) {
    Column(
        modifier = Modifier
            .widthIn(max = 900.dp)
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(18.dp),
            colors = CardDefaults.cardColors(containerColor = TreasuryColors.Primary)
        ) {
            Column(modifier = Modifier.padding(22.dp)) {
                Text("Saldo Actual en Caja", color = Color.White.copy(alpha = 0.85f), style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(4.dp))
                Text(
                    MoneyFormatter.formatSoles(balance.cashBalanceCents),
                    color = Color.White,
                    style = MaterialTheme.typography.headlineLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "(Recaudado de padres + Otros ingresos) - Egresos",
                    color = Color.White.copy(alpha = 0.75f),
                    style = MaterialTheme.typography.bodySmall
                )
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Detalle del Balance", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                BalanceRow("Total esperado (${balance.membersCount} padres)", MoneyFormatter.formatSoles(balance.expectedTotalCents))
                BalanceRow("Recaudado de padres", MoneyFormatter.formatSoles(balance.collectedFromParentsCents), TreasuryColors.Secondary)
                BalanceRow("Otros ingresos", MoneyFormatter.formatSoles(balance.otherIncomeCents), TreasuryColors.Secondary)
                BalanceRow("Total egresos / gastos", "-${MoneyFormatter.formatSoles(balance.expensesCents)}", TreasuryColors.Danger)
                HorizontalDivider()
                BalanceRow("Pendiente por cobrar", MoneyFormatter.formatSoles(balance.pendingToCollectCents), TreasuryColors.Amber, bold = true)
            }
        }

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Avance de padres", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                BalanceRow("Al día (pagaron completo)", "${balance.fullyPaidMembersCount}", TreasuryColors.Secondary)
                BalanceRow("Con abono parcial", "${balance.partialMembersCount}", TreasuryColors.Amber)
                BalanceRow("Sin pagos aún", "${balance.unpaidMembersCount}", TreasuryColors.Danger)
            }
        }

        Button(
            onClick = onExportPdf,
            enabled = !isExportingPdf,
            modifier = Modifier.fillMaxWidth().height(54.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            if (isExportingPdf) {
                CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color.White, strokeWidth = 2.dp)
                Spacer(Modifier.width(8.dp))
                Text("Generando PDF...")
            } else {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Descargar / Compartir Balance en PDF")
            }
        }
    }
}

@Composable
private fun BalanceRow(label: String, value: String, valueColor: Color = TreasuryColors.TextPrimary, bold: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TreasuryColors.TextSecondary)
        Text(
            value,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = if (bold) FontWeight.Bold else FontWeight.SemiBold,
            color = valueColor
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AddParentDialog(
    card: FundCard,
    availableParents: List<Parent>,
    onDismiss: () -> Unit,
    onConfirm: (existingParentId: String?, name: String, phone: String?, children: Int, periods: Int?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var selectedExisting by remember { mutableStateOf<Parent?>(null) }
    var childrenCount by remember { mutableStateOf(1) }
    var periodsText by remember { mutableStateOf(card.totalPeriods.toString()) }
    var localError by remember { mutableStateOf<String?>(null) }

    val suggestions = remember(name, availableParents) {
        if (selectedExisting != null) emptyList()
        else if (name.isBlank()) availableParents.take(5)
        else availableParents.filter { it.fullName.contains(name.trim(), ignoreCase = true) }.take(5)
    }

    val effectivePeriods = if (card.frequency == CardFrequency.ONE_TIME) 1 else (periodsText.toIntOrNull() ?: card.totalPeriods).coerceAtLeast(1)
    val (periodCents, totalCents) = LedgerCalculator.computeMemberAmounts(card, childrenCount, effectivePeriods)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Agregar padre a ${card.title}", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = {
                        name = it
                        selectedExisting = null
                        localError = null
                    },
                    label = { Text("Nombre del padre o madre *") },
                    placeholder = { Text("Ej. Felipe Quispe") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                if (suggestions.isNotEmpty()) {
                    Text("Reutilizar padre ya registrado:", style = MaterialTheme.typography.labelSmall, color = TreasuryColors.TextSecondary)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        suggestions.forEach { parent ->
                            AssistChip(
                                onClick = {
                                    selectedExisting = parent
                                    name = parent.fullName
                                    phone = parent.phone.orEmpty()
                                    childrenCount = parent.defaultChildrenCount.coerceAtLeast(1)
                                },
                                label = { Text("${parent.fullName} (${parent.defaultChildrenCount}h)") }
                            )
                        }
                    }
                }

                if (selectedExisting == null) {
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text("Teléfono / WhatsApp (opcional)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Cantidad de hijos", style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (card.multiplyByChildren) "Multiplica la cuota automáticamente" else "Cuota fija por familia",
                            style = MaterialTheme.typography.labelSmall,
                            color = TreasuryColors.TextSecondary
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (childrenCount > 1) childrenCount-- }) {
                            Icon(Icons.Default.Remove, contentDescription = "Menos hijos")
                        }
                        Text("$childrenCount", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { childrenCount++ }) {
                            Icon(Icons.Default.Add, contentDescription = "Más hijos")
                        }
                    }
                }

                if (card.frequency != CardFrequency.ONE_TIME) {
                    OutlinedTextField(
                        value = periodsText,
                        onValueChange = { periodsText = it.filter(Char::isDigit) },
                        label = { Text("Periodos a pagar (${card.frequency.unitPlural})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Surface(
                    color = TreasuryColors.SecondaryContainer.copy(alpha = 0.65f),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            "Cuota por ${card.frequency.unitSingular}: ${MoneyFormatter.formatSoles(periodCents)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Total esperado: ${MoneyFormatter.formatSoles(totalCents)}",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF065F46)
                        )
                    }
                }

                localError?.let { Text(it, color = TreasuryColors.Danger, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (selectedExisting == null && name.isBlank()) {
                        localError = "Ingresa el nombre del padre o madre."
                    } else {
                        onConfirm(
                            selectedExisting?.id,
                            name,
                            phone.ifBlank { null },
                            childrenCount,
                            effectivePeriods
                        )
                    }
                }
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@Composable
private fun EditMemberDialog(
    card: FundCard,
    ledger: MemberLedger,
    onDismiss: () -> Unit,
    onConfirm: (children: Int, periods: Int) -> Unit,
    onRemove: () -> Unit
) {
    var childrenCount by remember { mutableStateOf(ledger.member.childrenCount) }
    var periodsText by remember { mutableStateOf(ledger.member.periodsCount.toString()) }
    val effectivePeriods = if (card.frequency == CardFrequency.ONE_TIME) 1 else (periodsText.toIntOrNull() ?: ledger.member.periodsCount).coerceAtLeast(1)
    val (periodCents, totalCents) = LedgerCalculator.computeMemberAmounts(card, childrenCount, effectivePeriods)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Editar a ${ledger.member.parentName}", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Cantidad de hijos", fontWeight = FontWeight.SemiBold)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { if (childrenCount > 1) childrenCount-- }) {
                            Icon(Icons.Default.Remove, contentDescription = null)
                        }
                        Text("$childrenCount", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        IconButton(onClick = { childrenCount++ }) {
                            Icon(Icons.Default.Add, contentDescription = null)
                        }
                    }
                }
                if (card.frequency != CardFrequency.ONE_TIME) {
                    OutlinedTextField(
                        value = periodsText,
                        onValueChange = { periodsText = it.filter(Char::isDigit) },
                        label = { Text("Periodos (${card.frequency.unitPlural})") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                Text(
                    "Nueva cuota: ${MoneyFormatter.formatSoles(periodCents)} · Total: ${MoneyFormatter.formatSoles(totalCents)}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = TreasuryColors.Primary
                )
                OutlinedButton(
                    onClick = onRemove,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = TreasuryColors.Danger),
                    border = BorderStroke(1.dp, TreasuryColors.Danger),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Delete, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text("Retirar padre de esta tarjeta")
                }
            }
        },
        confirmButton = {
            Button(onClick = { onConfirm(childrenCount, effectivePeriods) }) { Text("Guardar cambios") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RecordPaymentDialog(
    card: FundCard,
    ledger: MemberLedger,
    onDismiss: () -> Unit,
    onConfirm: (amountCents: Long, method: PaymentMethod, note: String?) -> Unit
) {
    val defaultAmount = if (ledger.remainingCents in 1 until ledger.member.periodAmountCents) {
        ledger.remainingCents
    } else {
        ledger.member.periodAmountCents
    }
    var amountText by remember { mutableStateOf(centsToDecimalInput(defaultAmount)) }
    var method by remember { mutableStateOf(PaymentMethod.CASH) }
    var note by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    val enteredCents = MoneyFormatter.parseToCents(amountText) ?: 0L
    val previewLedger = remember(enteredCents, ledger) {
        LedgerCalculator.calculateMemberLedger(
            card = card,
            member = ledger.member,
            payments = ledger.payments,
            additionalPreviewCents = enteredCents
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Registrar pago · ${ledger.member.parentName}", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "Saldo pendiente actual: ${MoneyFormatter.formatSoles(ledger.remainingCents)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TreasuryColors.TextSecondary
                )

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; localError = null },
                    label = { Text("Monto entregado (S/) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                // Quick preset buttons (1 period, 2 periods, full remaining)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val onePeriod = ledger.member.periodAmountCents
                    AssistChip(
                        onClick = { amountText = centsToDecimalInput(onePeriod) },
                        label = { Text("1 ${card.frequency.unitSingular} (${MoneyFormatter.formatSoles(onePeriod)})") }
                    )
                    if (ledger.member.periodsCount >= 2) {
                        val twoPeriods = onePeriod * 2
                        AssistChip(
                            onClick = { amountText = centsToDecimalInput(twoPeriods) },
                            label = { Text("2 (${MoneyFormatter.formatSoles(twoPeriods)})") }
                        )
                    }
                    if (ledger.remainingCents > 0L) {
                        AssistChip(
                            onClick = { amountText = centsToDecimalInput(ledger.remainingCents) },
                            label = { Text("Todo (${MoneyFormatter.formatSoles(ledger.remainingCents)})") }
                        )
                    }
                }

                Text("Medio de pago", style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    PaymentMethod.entries.forEach { pm ->
                        FilterChip(
                            selected = method == pm,
                            onClick = { method = pm },
                            label = { Text(pm.label) }
                        )
                    }
                }

                if (enteredCents > 0L) {
                    Surface(
                        color = TreasuryColors.SecondaryContainer.copy(alpha = 0.55f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                "Se marcarán automáticamente: ${previewLedger.completedPeriods}/${ledger.member.periodsCount} ${card.frequency.unitPlural} completos",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF065F46)
                            )
                            Text(
                                "Nuevo saldo pendiente: ${MoneyFormatter.formatSoles(previewLedger.remainingCents)}",
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Nota (opcional)") },
                    placeholder = { Text("Ej. Adelanto de 3 meses") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                localError?.let { Text(it, color = TreasuryColors.Danger, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cents = MoneyFormatter.parseToCents(amountText)
                    if (cents == null || cents <= 0L) {
                        localError = "Ingresa un monto mayor a S/ 0.00."
                    } else {
                        onConfirm(cents, method, note.ifBlank { null })
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = TreasuryColors.Secondary)
            ) {
                Text("Confirmar pago")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}

private fun centsToDecimalInput(cents: Long): String {
    val safe = cents.coerceAtLeast(0L)
    val whole = safe / 100
    val dec = (safe % 100).toString().padStart(2, '0')
    return "$whole.$dec"
}

@Composable
private fun AddTransactionDialog(
    type: TransactionType,
    onDismiss: () -> Unit,
    onConfirm: (concept: String, amountCents: Long, date: LocalDate, note: String?) -> Unit
) {
    val today = remember { Clock.System.now().toLocalDateTime(TimeZone.currentSystemDefault()).date }
    var concept by remember { mutableStateOf("") }
    var amountText by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (type == TransactionType.EXPENSE) "Registrar Egreso / Gasto" else "Registrar Ingreso Extra",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = concept,
                    onValueChange = { concept = it; localError = null },
                    label = { Text("Concepto *") },
                    placeholder = {
                        Text(if (type == TransactionType.EXPENSE) "Ej. Compra de balón de gas" else "Ej. Saldo año anterior / Rifa")
                    },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it; localError = null },
                    label = { Text("Monto (S/) *") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text("Detalle / N° boleta (opcional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                localError?.let { Text(it, color = TreasuryColors.Danger, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cents = MoneyFormatter.parseToCents(amountText)
                    when {
                        concept.isBlank() -> localError = "Escribe el concepto del movimiento."
                        cents == null || cents <= 0L -> localError = "Ingresa un monto válido."
                        else -> onConfirm(concept, cents, today, note.ifBlank { null })
                    }
                },
                colors = ButtonDefaults.buttonColors(
                    containerColor = if (type == TransactionType.EXPENSE) TreasuryColors.Danger else TreasuryColors.Secondary
                )
            ) {
                Text("Guardar")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancelar") }
        }
    )
}
