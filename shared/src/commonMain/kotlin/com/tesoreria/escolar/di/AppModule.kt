package com.tesoreria.escolar.di

import com.russhwolf.settings.Settings
import com.tesoreria.escolar.data.local.DatabaseDriverFactory
import com.tesoreria.escolar.data.local.PinSecurityManager
import com.tesoreria.escolar.data.local.SessionStorage
import com.tesoreria.escolar.data.remote.SupabaseClientProvider
import com.tesoreria.escolar.data.repository.AuthRepositoryImpl
import com.tesoreria.escolar.data.repository.SyncRepositoryImpl
import com.tesoreria.escolar.data.repository.TreasuryRepositoryImpl
import com.tesoreria.escolar.db.TreasuryDatabase
import com.tesoreria.escolar.domain.repository.AuthRepository
import com.tesoreria.escolar.domain.repository.SyncRepository
import com.tesoreria.escolar.domain.repository.TreasuryRepository
import com.tesoreria.escolar.domain.usecase.AddCardTransactionUseCase
import com.tesoreria.escolar.domain.usecase.AddOrAssignParentUseCase
import com.tesoreria.escolar.domain.usecase.CreateFundCardUseCase
import com.tesoreria.escolar.domain.usecase.ExportCardBalancePdfUseCase
import com.tesoreria.escolar.domain.usecase.RecordMemberPaymentUseCase
import com.tesoreria.escolar.domain.usecase.SyncWithGoogleUseCase
import com.tesoreria.escolar.presentation.viewmodel.AccountViewModel
import com.tesoreria.escolar.presentation.viewmodel.CardDetailViewModel
import com.tesoreria.escolar.presentation.viewmodel.DashboardViewModel
import org.koin.core.module.dsl.viewModel
import org.koin.dsl.module

val sharedModule = module {
    single { Settings() }
    single { SessionStorage(get()) }
    single { PinSecurityManager(get()) }
    single { TreasuryDatabase(get<DatabaseDriverFactory>().createDriver()) }
    single { SupabaseClientProvider.createHolder() }

    single<SyncRepository> { SyncRepositoryImpl(get(), get(), get()) }
    single<TreasuryRepository> { TreasuryRepositoryImpl(get(), get(), get()) }
    single<AuthRepository> { AuthRepositoryImpl(get(), get(), get()) }

    factory { CreateFundCardUseCase(get()) }
    factory { AddOrAssignParentUseCase(get()) }
    factory { RecordMemberPaymentUseCase(get()) }
    factory { AddCardTransactionUseCase(get()) }
    factory { ExportCardBalancePdfUseCase(get()) }
    factory { SyncWithGoogleUseCase(get(), get()) }

    viewModel { DashboardViewModel(get(), get(), get(), get()) }
    viewModel { CardDetailViewModel(get(), get(), get(), get(), get()) }
    viewModel { AccountViewModel(get(), get()) }
}
