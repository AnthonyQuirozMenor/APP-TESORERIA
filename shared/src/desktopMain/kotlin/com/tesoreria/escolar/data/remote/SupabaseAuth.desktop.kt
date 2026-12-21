package com.tesoreria.escolar.data.remote

import io.github.jan.supabase.auth.AuthConfig

actual fun AuthConfig.configurePlatformAuth() {
    httpCallbackConfig {
        htmlTitle = "Tesorería Escolar — Sesión iniciada"
    }
}
