package com.tesoreria.escolar

import android.app.Application
import com.tesoreria.escolar.di.androidPlatformModule
import com.tesoreria.escolar.di.sharedModule
import org.koin.core.context.startKoin

class TreasuryApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        startKoin {
            modules(sharedModule, androidPlatformModule(this@TreasuryApplication))
        }
    }
}
