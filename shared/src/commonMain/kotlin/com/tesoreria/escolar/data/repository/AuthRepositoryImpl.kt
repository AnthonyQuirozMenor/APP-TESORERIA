package com.tesoreria.escolar.data.repository

import com.tesoreria.escolar.data.local.SessionStorage
import com.tesoreria.escolar.data.remote.SupabaseHolder
import com.tesoreria.escolar.domain.model.SessionMode
import com.tesoreria.escolar.domain.model.UserSession
import com.tesoreria.escolar.domain.repository.AuthRepository
import com.tesoreria.escolar.domain.repository.SyncRepository
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.status.SessionStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive

class AuthRepositoryImpl(
    private val sessionStorage: SessionStorage,
    private val supabaseHolder: SupabaseHolder,
    private val syncRepository: SyncRepository
) : AuthRepository {

    private val supabaseClient get() = supabaseHolder.client
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val _session = MutableStateFlow(sessionStorage.loadSession())

    init {
        supabaseClient?.let { client ->
            scope.launch {
                client.auth.sessionStatus.collect { status ->
                    when (status) {
                        is SessionStatus.Authenticated -> {
                            val user = status.session.user
                            if (user != null) {
                                val displayName = user.userMetadata
                                    ?.get("full_name")
                                    ?.jsonPrimitive
                                    ?.contentOrNull
                                    ?: user.userMetadata?.get("name")?.jsonPrimitive?.contentOrNull
                                val updated = UserSession(
                                    mode = SessionMode.GOOGLE,
                                    userId = user.id,
                                    email = user.email,
                                    displayName = displayName,
                                    lastSyncEpochMs = sessionStorage.loadSession().lastSyncEpochMs
                                )
                                sessionStorage.saveSession(updated)
                                _session.value = updated

                                // Auto-claim guest data & sync on Google login
                                val syncResult = syncRepository.claimGuestDataAndSync(user.id)
                                syncResult.onSuccess { report ->
                                    val synced = updated.copy(lastSyncEpochMs = report.syncedAtEpochMs)
                                    sessionStorage.saveSession(synced)
                                    _session.value = synced
                                }
                            }
                        }
                        is SessionStatus.NotAuthenticated -> {
                            val local = sessionStorage.loadSession()
                            if (local.mode == SessionMode.GOOGLE) {
                                sessionStorage.clearAccountKeepGuest()
                                _session.value = sessionStorage.loadSession()
                            }
                        }
                        else -> Unit
                    }
                }
            }
        }
    }

    override fun observeSession(): Flow<UserSession> = _session.asStateFlow()

    override fun isCloudConfigured(): Boolean = supabaseClient != null

    override suspend fun continueAsGuest(): Result<UserSession> = runCatching {
        val current = _session.value
        val guest = if (current.mode == SessionMode.GOOGLE) current else UserSession(mode = SessionMode.GUEST)
        sessionStorage.saveSession(guest)
        _session.value = guest
        guest
    }

    override suspend fun signInWithGoogle(): Result<Unit> = runCatching {
        val client = supabaseClient
            ?: throw IllegalStateException(
                "Aún no se configuró SUPABASE_ANON_KEY en local.properties. Puedes seguir usando el modo Invitado sin internet."
            )
        client.auth.signInWith(Google)
    }

    override suspend fun refreshSession(): Result<UserSession> = runCatching {
        val client = supabaseClient
        if (client != null) {
            val currentUser = client.auth.currentUserOrNull()
            if (currentUser != null) {
                val updated = UserSession(
                    mode = SessionMode.GOOGLE,
                    userId = currentUser.id,
                    email = currentUser.email,
                    displayName = currentUser.userMetadata?.get("full_name")?.jsonPrimitive?.contentOrNull,
                    lastSyncEpochMs = sessionStorage.loadSession().lastSyncEpochMs
                )
                sessionStorage.saveSession(updated)
                _session.value = updated
                return@runCatching updated
            }
        }
        val stored = sessionStorage.loadSession()
        _session.value = stored
        stored
    }

    override suspend fun signOut(): Result<Unit> = runCatching {
        supabaseClient?.auth?.signOut()
        sessionStorage.clearAccountKeepGuest()
        _session.value = sessionStorage.loadSession()
    }
}
