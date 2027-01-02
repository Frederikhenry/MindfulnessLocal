package bo.com.fdx.mindfulnesslocal.sync

import bo.com.fdx.mindfulnesslocal.data.sync.SyncMetadataKeys
import bo.com.fdx.mindfulnesslocal.database.AnclaDatabase
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncAuthState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncConnectionState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncNetworkPolicy
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncRepository
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncSignUpResult
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncStatusSnapshot
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncedHabitPreferences
import java.time.Instant
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.decodeFromJsonElement

class AnclaSyncManager(
    private val config: SupabaseConfig,
    private val database: AnclaDatabase,
    private val authStore: AuthSessionStore,
    private val preferencesStore: SyncPreferencesStore,
    private val connectivitySource: ConnectivityStateSource,
    private val authClient: SupabaseAuthClient = SupabaseAuthClient(config),
    private val postgrestClient: SupabasePostgrestClient = SupabasePostgrestClient(config),
    private val realtimeClient: SupabaseRealtimeClient = SupabaseRealtimeClient(config),
    private val workScheduler: SyncWorkScheduler = NoOpSyncWorkScheduler,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val nowEpochMs: () -> Long = { System.currentTimeMillis() },
) : SyncRepository {
    private val mergeEngine = RoomSyncMergeEngine(database, postgrestClient, nowEpochMs)
    private val syncMutex = Mutex()
    private val started = AtomicBoolean(false)
    private val scope = CoroutineScope(SupervisorJob() + ioDispatcher)

    private val authSessionFlow = MutableStateFlow(authStore.read())
    private val prefsFlow = MutableStateFlow(preferencesStore.read())
    private val isSyncingFlow = MutableStateFlow(false)
    private val lastErrorFlow = MutableStateFlow<String?>(null)
    private val lastSyncedEpochFlow = MutableStateFlow<Long?>(null)
    private val syncedHabitPreferencesFlow = MutableStateFlow<SyncedHabitPreferences?>(
        prefsFlow.value.let { prefs ->
            val goal = prefs.pendingHabitWeeklyGoalDays
            val capsule = prefs.pendingShowGratitudeCapsule
            val ts = prefs.pendingHabitUpdatedAtEpochMs
            if (goal != null && capsule != null && ts != null) {
                SyncedHabitPreferences(goal, capsule, ts)
            } else {
                null
            }
        },
    )

    private val statusFlow: Flow<SyncStatusSnapshot> = combine(
        authSessionFlow,
        prefsFlow,
        connectivitySource.availability,
        database.syncDao().observeOutboxCount(),
        combine(isSyncingFlow, lastErrorFlow, realtimeClient.isConnected, lastSyncedEpochFlow) { syncing, err, rt, lastSync ->
            RuntimeState(syncing, err, rt, lastSync)
        },
    ) { session, prefs, network, pendingCount, runtime ->
        val authState = if (session != null) {
            SyncAuthState.SignedIn(userId = session.userId, email = session.email)
        } else {
            SyncAuthState.SignedOut
        }
        val connectionState = when {
            !config.isConfigured -> SyncConnectionState.UNCONFIGURED
            session == null -> SyncConnectionState.SIGNED_OUT
            !network.hasInternet -> SyncConnectionState.OFFLINE
            !network.isSyncAllowed(prefs.networkPolicy) -> SyncConnectionState.WAITING_FOR_WIFI
            runtime.isSyncing -> SyncConnectionState.SYNCING
            runtime.lastError != null -> SyncConnectionState.ERROR
            runtime.realtimeConnected -> SyncConnectionState.REALTIME_ACTIVE
            else -> SyncConnectionState.CONNECTING
        }
        SyncStatusSnapshot(
            isConfigured = config.isConfigured,
            authState = authState,
            networkPolicy = prefs.networkPolicy,
            connectionState = connectionState,
            pendingOutboxCount = pendingCount,
            lastSyncedAtEpochMs = runtime.lastSyncedEpochMs,
            lastError = runtime.lastError,
            realtimeConnected = runtime.realtimeConnected,
        )
    }

    fun start() {
        if (!started.compareAndSet(false, true)) return

        scope.launch {
            val savedEpoch = runCatching {
                database.syncDao().getMetadata(SyncMetadataKeys.LAST_SYNCED_EPOCH_MS)?.toLongOrNull()
            }.getOrNull()
            if (savedEpoch != null) {
                lastSyncedEpochFlow.value = savedEpoch
            }
            val currentSession = authSessionFlow.value
            if (currentSession != null) {
                mergeEngine.ensureInitialUserLink(currentSession.userId)
            }
            evaluateConnectionAndSync()
        }

        scope.launch {
            connectivitySource.availability.collect {
                evaluateConnectionAndSync()
            }
        }

        scope.launch {
            realtimeClient.events.collect { event ->
                runCatching {
                    syncMutex.withLock {
                        if (event.table == "user_preferences" && event.eventType != "DELETE") {
                            event.record?.let { record ->
                                val dto = SyncJson.decodeFromJsonElement<RemoteUserPreferencesDto>(record)
                                applyRemoteUserPreferences(dto)
                            }
                        } else {
                            mergeEngine.applyRealtimeEvent(event)
                        }
                        lastSyncedEpochFlow.value = nowEpochMs()
                        lastErrorFlow.value = null
                    }
                }
            }
        }
    }

    override fun observeSyncStatus(): Flow<SyncStatusSnapshot> = statusFlow

    override fun observeSyncedHabitPreferences(): Flow<SyncedHabitPreferences?> = syncedHabitPreferencesFlow

    override suspend fun publishSyncedHabitPreferences(
        weeklyGoalDays: Int,
        showGratitudeCapsuleOnHome: Boolean,
        updatedAtEpochMs: Long,
    ): DataResult<Unit> = withContext(ioDispatcher) {
        val nextPrefs = prefsFlow.value.copy(
            pendingHabitWeeklyGoalDays = weeklyGoalDays.coerceIn(3, 7),
            pendingShowGratitudeCapsule = showGratitudeCapsuleOnHome,
            pendingHabitUpdatedAtEpochMs = updatedAtEpochMs.coerceAtLeast(0L),
        )
        preferencesStore.write(nextPrefs)
        prefsFlow.value = nextPrefs
        syncedHabitPreferencesFlow.value = SyncedHabitPreferences(
            weeklyGoalDays = nextPrefs.pendingHabitWeeklyGoalDays!!,
            showGratitudeCapsuleOnHome = nextPrefs.pendingShowGratitudeCapsule!!,
            updatedAtEpochMs = nextPrefs.pendingHabitUpdatedAtEpochMs!!,
        )

        val session = authSessionFlow.value
        val network = connectivitySource.refreshNow()
        if (config.isConfigured && session != null && network.isSyncAllowed(nextPrefs.networkPolicy)) {
            syncInternal()
        } else {
            DataResult.Success(Unit)
        }
    }

    override suspend fun signInWithEmail(
        email: String,
        password: String,
    ): DataResult<SyncAuthState.SignedIn> = withContext(ioDispatcher) {
        if (!config.isConfigured) {
            return@withContext failure("signInWithEmail", "Falta configurar Supabase en local.properties.")
        }
        val cleanEmail = email.trim()
        if (!isValidEmail(cleanEmail) || password.length < 6) {
            return@withContext DataResult.Failure(
                DataError.InvalidData(
                    operation = "signInWithEmail",
                    entity = "SyncAuth",
                    cause = IllegalArgumentException("Ingresa un correo válido y contraseña de al menos 6 caracteres."),
                ),
            )
        }
        try {
            val session = authClient.signInWithEmail(cleanEmail, password)
            authStore.write(session)
            authSessionFlow.value = session
            mergeEngine.ensureInitialUserLink(session.userId)
            lastErrorFlow.value = null
            val syncResult = syncInternal()
            if (syncResult is DataResult.Failure) {
                lastErrorFlow.value = syncResult.error.safeMessage
            }
            connectRealtimeIfAllowed()
            DataResult.Success(SyncAuthState.SignedIn(session.userId, session.email))
        } catch (ex: SupabaseApiException) {
            failure("signInWithEmail", ex.safeMessage, ex)
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Throwable) {
            failure("signInWithEmail", "No se pudo iniciar sesión.", ex)
        }
    }

    override suspend fun signUpWithEmail(
        email: String,
        password: String,
    ): DataResult<SyncSignUpResult> = withContext(ioDispatcher) {
        if (!config.isConfigured) {
            return@withContext failure("signUpWithEmail", "Falta configurar Supabase en local.properties.")
        }
        val cleanEmail = email.trim()
        if (!isValidEmail(cleanEmail) || password.length < 6) {
            return@withContext DataResult.Failure(
                DataError.InvalidData(
                    operation = "signUpWithEmail",
                    entity = "SyncAuth",
                    cause = IllegalArgumentException("Ingresa un correo válido y contraseña de al menos 6 caracteres."),
                ),
            )
        }
        try {
            when (val result = authClient.signUpWithEmail(cleanEmail, password)) {
                is AuthClientResult.EmailConfirmationPending ->
                    DataResult.Success(SyncSignUpResult.ConfirmationRequired(result.email))
                is AuthClientResult.Authenticated -> {
                    val session = result.session
                    authStore.write(session)
                    authSessionFlow.value = session
                    mergeEngine.ensureInitialUserLink(session.userId)
                    lastErrorFlow.value = null
                    syncInternal()
                    connectRealtimeIfAllowed()
                    DataResult.Success(
                        SyncSignUpResult.SignedIn(SyncAuthState.SignedIn(session.userId, session.email)),
                    )
                }
            }
        } catch (ex: SupabaseApiException) {
            failure("signUpWithEmail", ex.safeMessage, ex)
        } catch (ex: CancellationException) {
            throw ex
        } catch (ex: Throwable) {
            failure("signUpWithEmail", "No se pudo crear la cuenta.", ex)
        }
    }

    override suspend fun signOut(): DataResult<Unit> = withContext(ioDispatcher) {
        val previous = authStore.read()
        realtimeClient.disconnect()
        workScheduler.cancelSyncWork()
        authStore.clear()
        authSessionFlow.value = null
        lastErrorFlow.value = null
        lastSyncedEpochFlow.value = null
        syncedHabitPreferencesFlow.value = null
        val clearedPrefs = prefsFlow.value.copy(
            pendingHabitWeeklyGoalDays = null,
            pendingShowGratitudeCapsule = null,
            pendingHabitUpdatedAtEpochMs = null,
        )
        preferencesStore.write(clearedPrefs)
        prefsFlow.value = clearedPrefs
        mergeEngine.clearSyncBinding()
        if (previous != null) {
            authClient.signOutBestEffort(previous.accessToken)
        }
        DataResult.Success(Unit)
    }

    override suspend fun setNetworkPolicy(policy: SyncNetworkPolicy): DataResult<Unit> = withContext(ioDispatcher) {
        val next = prefsFlow.value.copy(networkPolicy = policy)
        preferencesStore.write(next)
        prefsFlow.value = next
        evaluateConnectionAndSync()
        DataResult.Success(Unit)
    }

    override suspend fun triggerSyncNow(): DataResult<Unit> = withContext(ioDispatcher) {
        syncInternal()
    }

    override fun notifyLocalDataChanged() {
        val session = authSessionFlow.value ?: return
        val policy = prefsFlow.value.networkPolicy
        val network = connectivitySource.refreshNow()
        if (!config.isConfigured) return
        if (!network.isSyncAllowed(policy)) {
            workScheduler.scheduleDeferredSync(policy)
            return
        }
        scope.launch {
            if (authSessionFlow.value?.userId == session.userId) {
                syncInternal()
            }
        }
    }

    private suspend fun evaluateConnectionAndSync() {
        val session = authSessionFlow.value
        val policy = prefsFlow.value.networkPolicy
        val network = connectivitySource.refreshNow()
        if (!config.isConfigured || session == null) {
            realtimeClient.disconnect()
            return
        }
        if (!network.isSyncAllowed(policy)) {
            realtimeClient.disconnect()
            if (database.syncDao().countOutbox() > 0 || database.syncDao().listUnsyncedTombstones().isNotEmpty()) {
                workScheduler.scheduleDeferredSync(policy)
            }
            return
        }
        connectRealtimeIfAllowed()
        syncInternal()
    }

    private fun connectRealtimeIfAllowed() {
        val session = authSessionFlow.value ?: return
        val policy = prefsFlow.value.networkPolicy
        val network = connectivitySource.availability.value
        if (config.isConfigured && network.isSyncAllowed(policy)) {
            realtimeClient.connect(session.accessToken)
        } else {
            realtimeClient.disconnect()
        }
    }

    private suspend fun syncInternal(): DataResult<Unit> {
        if (!config.isConfigured) return DataResult.Success(Unit)
        val initialSession = authSessionFlow.value ?: return DataResult.Success(Unit)
        val policy = prefsFlow.value.networkPolicy
        val network = connectivitySource.refreshNow()
        if (!network.isSyncAllowed(policy)) {
            workScheduler.scheduleDeferredSync(policy)
            return DataResult.Success(Unit)
        }

        return syncMutex.withLock {
            isSyncingFlow.value = true
            try {
                var activeSession = ensureFreshToken(initialSession)
                mergeEngine.ensureInitialUserLink(activeSession.userId)
                try {
                    mergeEngine.pushPendingMutations(activeSession.userId, activeSession.accessToken)
                    mergeEngine.pullIncremental(activeSession.accessToken)
                    syncUserPreferencesLocked(activeSession.userId, activeSession.accessToken)
                } catch (apiEx: SupabaseApiException) {
                    if (!apiEx.isUnauthorized) throw apiEx
                    activeSession = refreshAndPersist(activeSession.refreshToken)
                    mergeEngine.pushPendingMutations(activeSession.userId, activeSession.accessToken)
                    mergeEngine.pullIncremental(activeSession.accessToken)
                    syncUserPreferencesLocked(activeSession.userId, activeSession.accessToken)
                }
                lastErrorFlow.value = null
                lastSyncedEpochFlow.value = nowEpochMs()
                connectRealtimeIfAllowed()
                DataResult.Success(Unit)
            } catch (ex: SupabaseApiException) {
                lastErrorFlow.value = ex.safeMessage
                workScheduler.scheduleDeferredSync(policy)
                failure("triggerSyncNow", ex.safeMessage, ex)
            } catch (ex: CancellationException) {
                throw ex
            } catch (ex: Throwable) {
                val msg = "No se pudo completar la sincronización."
                lastErrorFlow.value = msg
                workScheduler.scheduleDeferredSync(policy)
                failure("triggerSyncNow", msg, ex)
            } finally {
                isSyncingFlow.value = false
            }
        }
    }

    private fun ensureFreshToken(session: StoredAuthSession): StoredAuthSession {
        if (session.expiresAtEpochMs - nowEpochMs() > TOKEN_REFRESH_MARGIN_MS) {
            return session
        }
        return refreshAndPersist(session.refreshToken)
    }

    private fun syncUserPreferencesLocked(userId: String, accessToken: String) {
        val currentPrefs = prefsFlow.value
        val remote = runCatching { postgrestClient.pullUserPreferences(accessToken) }.getOrNull()
        val remoteEpoch = remote?.updatedAt?.let { raw ->
            runCatching { Instant.parse(normalizePgTimestamp(raw)).toEpochMilli() }.getOrNull()
        } ?: 0L

        val pendingGoal = currentPrefs.pendingHabitWeeklyGoalDays
        val pendingCapsule = currentPrefs.pendingShowGratitudeCapsule
        val pendingTs = currentPrefs.pendingHabitUpdatedAtEpochMs

        if (pendingGoal != null && pendingCapsule != null && pendingTs != null && pendingTs >= remoteEpoch) {
            val dto = RemoteUserPreferencesDto(
                userId = userId,
                weeklyGoalDays = pendingGoal,
                showGratitudeCapsule = pendingCapsule,
                updatedAt = Instant.ofEpochMilli(pendingTs).toString(),
            )
            val pushed = runCatching { postgrestClient.upsertUserPreferences(accessToken, dto) }.getOrDefault(false)
            if (pushed) {
                val cleared = prefsFlow.value.copy(
                    pendingHabitWeeklyGoalDays = null,
                    pendingShowGratitudeCapsule = null,
                    pendingHabitUpdatedAtEpochMs = null,
                )
                preferencesStore.write(cleared)
                prefsFlow.value = cleared
                syncedHabitPreferencesFlow.value = SyncedHabitPreferences(pendingGoal, pendingCapsule, pendingTs)
            }
        } else if (remote != null) {
            applyRemoteUserPreferences(remote)
        }
    }

    private fun applyRemoteUserPreferences(dto: RemoteUserPreferencesDto) {
        val epoch = runCatching { Instant.parse(normalizePgTimestamp(dto.updatedAt)).toEpochMilli() }
            .getOrDefault(0L)
        syncedHabitPreferencesFlow.value = SyncedHabitPreferences(
            weeklyGoalDays = dto.weeklyGoalDays.coerceIn(3, 7),
            showGratitudeCapsuleOnHome = dto.showGratitudeCapsule,
            updatedAtEpochMs = epoch,
        )
    }

    private fun refreshAndPersist(refreshToken: String): StoredAuthSession {
        val refreshed = authClient.refreshSession(refreshToken)
        authStore.write(refreshed)
        authSessionFlow.value = refreshed
        realtimeClient.updateAccessToken(refreshed.accessToken)
        return refreshed
    }

    private fun isValidEmail(email: String): Boolean =
        email.contains("@") && email.indexOf('@') > 0 && email.indexOf('.', email.indexOf('@')) > email.indexOf('@') + 1

    private fun failure(operation: String, message: String, cause: Throwable? = null): DataResult.Failure =
        DataResult.Failure(
            DataError.StorageFailure(
                operation = operation,
                entity = "Sync",
                cause = cause ?: IllegalStateException(message),
            ),
        )

    private data class RuntimeState(
        val isSyncing: Boolean,
        val lastError: String?,
        val realtimeConnected: Boolean,
        val lastSyncedEpochMs: Long?,
    )

    private companion object {
        const val TOKEN_REFRESH_MARGIN_MS = 60_000L
    }
}
