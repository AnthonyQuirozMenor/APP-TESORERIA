package com.tesoreria.escolar.data.remote

import io.github.jan.supabase.auth.AuthConfig

actual fun AuthConfig.configurePlatformAuth() {
    scheme = "tesoreria"
    host = "auth-callback"
}
