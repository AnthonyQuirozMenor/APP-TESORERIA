package com.tesoreria.escolar

import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.tesoreria.escolar.di.desktopPlatformModule
import com.tesoreria.escolar.di.sharedModule
import org.koin.core.context.startKoin

fun main() {
    startKoin {
        modules(sharedModule, desktopPlatformModule())
    }
    application {
        Window(
            onCloseRequest = ::exitApplication,
            title = "Tesorería Escolar",
            state = rememberWindowState(width = 1080.dp, height = 760.dp)
        ) {
            TreasuryApp()
        }
    }
}
