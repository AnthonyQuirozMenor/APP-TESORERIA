package com.tesoreria.escolar.data.remote

import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.Auth
import io.github.jan.supabase.auth.AuthConfig
import io.github.jan.supabase.createSupabaseClient
import io.github.jan.supabase.postgrest.Postgrest

expect fun AuthConfig.configurePlatformAuth()

class SupabaseHolder(val client: SupabaseClient?)

object SupabaseClientProvider {
    fun createHolder(): SupabaseHolder {
        if (!SupabaseBuildConfig.isConfigured) return SupabaseHolder(null)
        val client = createSupabaseClient(
            supabaseUrl = SupabaseBuildConfig.SUPABASE_URL,
            supabaseKey = SupabaseBuildConfig.SUPABASE_ANON_KEY
        ) {
            install(Auth) {
                configurePlatformAuth()
            }
            install(Postgrest)
        }
        return SupabaseHolder(client)
    }
}
