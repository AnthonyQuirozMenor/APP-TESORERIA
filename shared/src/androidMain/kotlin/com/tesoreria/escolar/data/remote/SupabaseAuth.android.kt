package com.tesoreria.escolar.data.remote

import android.content.Intent
import io.github.jan.supabase.auth.AuthConfig
import io.github.jan.supabase.auth.handleDeeplinks

actual fun AuthConfig.configurePlatformAuth() {
    scheme = "tesoreria"
    host = "auth-callback"
}

fun SupabaseHolder.handleAndroidDeepLink(intent: Intent?) {
    if (intent == null) return
    client?.handleDeeplinks(intent)
}
