package com.tesoreria.escolar

import androidx.compose.ui.window.ComposeUIViewController
import com.tesoreria.escolar.di.iosPlatformModule
import com.tesoreria.escolar.di.sharedModule
import org.koin.core.context.startKoin

fun MainViewController() = ComposeUIViewController {
    runCatching {
        startKoin {
            modules(sharedModule, iosPlatformModule())
        }
    }
    TreasuryApp()
}
