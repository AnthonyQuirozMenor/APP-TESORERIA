package com.tesoreria.escolar

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.tesoreria.escolar.data.remote.SupabaseHolder
import com.tesoreria.escolar.data.remote.handleAndroidDeepLink
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

class MainActivity : ComponentActivity(), KoinComponent {

    private val supabaseHolder: SupabaseHolder by inject()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        supabaseHolder.handleAndroidDeepLink(intent)
        setContent {
            TreasuryApp()
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        supabaseHolder.handleAndroidDeepLink(intent)
    }
}
