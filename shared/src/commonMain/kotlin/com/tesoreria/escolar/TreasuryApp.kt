package com.tesoreria.escolar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.tesoreria.escolar.data.local.PinSecurityManager
import com.tesoreria.escolar.domain.model.SessionMode
import com.tesoreria.escolar.presentation.theme.TreasuryTheme
import com.tesoreria.escolar.presentation.ui.AccountScreen
import com.tesoreria.escolar.presentation.ui.CardDetailScreen
import com.tesoreria.escolar.presentation.ui.DashboardScreen
import com.tesoreria.escolar.presentation.ui.PinLockScreen
import com.tesoreria.escolar.presentation.ui.PinMode
import com.tesoreria.escolar.presentation.ui.WelcomeScreen
import com.tesoreria.escolar.presentation.viewmodel.AccountViewModel
import com.tesoreria.escolar.presentation.viewmodel.CardDetailViewModel
import com.tesoreria.escolar.presentation.viewmodel.DashboardViewModel
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel

sealed interface AppRoute {
    data object Dashboard : AppRoute
    data class CardDetail(val cardId: String) : AppRoute
    data object Account : AppRoute
}

@Composable
fun TreasuryApp() {
    TreasuryTheme {
        val pinManager = koinInject<PinSecurityManager>()
        val dashboardViewModel = koinViewModel<DashboardViewModel>()
        val cardDetailViewModel = koinViewModel<CardDetailViewModel>()
        val accountViewModel = koinViewModel<AccountViewModel>()

        val dashboardState by dashboardViewModel.uiState.collectAsState()
        val backStack = remember { mutableStateListOf<AppRoute>(AppRoute.Dashboard) }
        var hasPin by remember { mutableStateOf(pinManager.hasPin()) }
        var activePinModal by remember { mutableStateOf<PinMode?>(if (pinManager.hasPin()) PinMode.UNLOCK else null) }

        fun popBack() {
            if (backStack.size > 1) {
                backStack.removeAt(backStack.lastIndex)
            }
        }

        // Full-screen Yape-style PIN overlay
        activePinModal?.let { pinMode ->
            PinLockScreen(
                mode = pinMode,
                canResetWithGoogle = dashboardState.session.isAuthenticated,
                onVerifyPin = { pinManager.verifyPin(it) },
                onPinUnlocked = { activePinModal = null },
                onPinCreated = { newPin ->
                    pinManager.savePin(newPin)
                    hasPin = true
                    activePinModal = null
                },
                onPinDisabled = {
                    pinManager.clearPin()
                    hasPin = false
                    activePinModal = null
                },
                onResetWithGoogle = {
                    pinManager.clearPin()
                    hasPin = false
                    activePinModal = null
                    dashboardViewModel.signInWithGoogle()
                },
                onCancel = if (pinMode == PinMode.UNLOCK) null else ({ activePinModal = null })
            )
            return@TreasuryTheme
        }

        if (dashboardState.session.mode == SessionMode.UNSET) {
            WelcomeScreen(
                isCloudConfigured = dashboardState.isCloudConfigured,
                onContinueAsGuest = dashboardViewModel::continueAsGuest,
                onSignInWithGoogle = dashboardViewModel::signInWithGoogle
            )
            return@TreasuryTheme
        }

        when (val current = backStack.last()) {
            AppRoute.Dashboard -> DashboardScreen(
                uiState = dashboardState,
                hasPin = hasPin,
                onLockApp = { if (hasPin) activePinModal = PinMode.UNLOCK },
                onOpenCard = { cardId ->
                    backStack.add(AppRoute.CardDetail(cardId))
                },
                onOpenAccount = { backStack.add(AppRoute.Account) },
                onSyncNow = dashboardViewModel::syncNow,
                onCreateCard = { title, desc, group, freq, periods, startDate, unitCents, multiply, onCreated ->
                    dashboardViewModel.createCard(
                        title = title,
                        description = desc,
                        groupLabel = group,
                        frequency = freq,
                        totalPeriods = periods,
                        startDate = startDate,
                        unitAmountCents = unitCents,
                        multiplyByChildren = multiply,
                        onCreated = onCreated
                    )
                },
                onClearMessages = dashboardViewModel::clearMessages
            )

            is AppRoute.CardDetail -> {
                val detailState by cardDetailViewModel.uiState.collectAsState()
                LaunchedEffect(current.cardId) {
                    cardDetailViewModel.loadCard(current.cardId)
                }
                CardDetailScreen(
                    uiState = detailState,
                    onBack = ::popBack,
                    onSearchChange = cardDetailViewModel::setSearchQuery,
                    onFilterChange = cardDetailViewModel::setFilter,
                    onAddParent = { existingId, name, phone, children, periods, onOk ->
                        cardDetailViewModel.addOrAssignParent(
                            cardId = current.cardId,
                            existingParentId = existingId,
                            fullName = name,
                            phone = phone,
                            childrenCount = children,
                            periodsCount = periods,
                            onSuccess = onOk
                        )
                    },
                    onUpdateMember = { memberId, children, periods, onOk ->
                        cardDetailViewModel.updateMemberChildren(memberId, children, periods, onOk)
                    },
                    onRemoveMember = cardDetailViewModel::removeMember,
                    onRecordPayment = { memberId, amountCents, method, note, onOk ->
                        cardDetailViewModel.recordPayment(memberId, amountCents, method, note, onOk)
                    },
                    onDeletePayment = cardDetailViewModel::deletePayment,
                    onAddTransaction = { type, concept, amountCents, date, note, onOk ->
                        cardDetailViewModel.addTransaction(current.cardId, type, concept, amountCents, date, note, onOk)
                    },
                    onDeleteTransaction = cardDetailViewModel::deleteTransaction,
                    onDeleteCard = {
                        cardDetailViewModel.deleteCard(current.cardId) {
                            popBack()
                        }
                    },
                    onExportPdf = cardDetailViewModel::exportPdf,
                    onClearMessages = cardDetailViewModel::clearMessages
                )
            }

            AppRoute.Account -> {
                val accountState by accountViewModel.uiState.collectAsState()
                AccountScreen(
                    uiState = accountState,
                    hasPin = hasPin,
                    onSetupOrChangePin = { activePinModal = PinMode.SETUP },
                    onDisablePin = { activePinModal = PinMode.DISABLE },
                    onLockApp = { if (hasPin) activePinModal = PinMode.UNLOCK },
                    onBack = ::popBack,
                    onLinkGoogle = accountViewModel::signInOrLinkWithGoogle,
                    onSyncNow = accountViewModel::syncNow,
                    onSignOut = accountViewModel::signOut,
                    onClearMessages = accountViewModel::clearMessages
                )
            }
        }
    }
}
