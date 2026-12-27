package bo.com.fdx.mindfulnesslocal.feature.context

import bo.com.fdx.mindfulnesslocal.domain.model.SessionSnapshot
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncAuthState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncConnectionState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncNetworkPolicy
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncRepository
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncSignUpResult
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncStatusSnapshot
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveActiveSessionsUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveAllTechniquesUseCase
import bo.com.fdx.mindfulnesslocal.domain.usecase.ObserveTrashSessionsUseCase
import bo.com.fdx.mindfulnesslocal.model.CatalogCategory
import bo.com.fdx.mindfulnesslocal.model.CatalogItem
import bo.com.fdx.mindfulnesslocal.model.CatalogItemId
import bo.com.fdx.mindfulnesslocal.model.MeditationSession
import bo.com.fdx.mindfulnesslocal.model.MeditationSessionId
import bo.com.fdx.mindfulnesslocal.model.RecordSource
import bo.com.fdx.mindfulnesslocal.model.SessionStatus
import bo.com.fdx.mindfulnesslocal.model.TimePrecision
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeCatalogRepository
import bo.com.fdx.mindfulnesslocal.testing.fake.FakeMeditationRepository
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.Rule
import org.junit.rules.TestWatcher
import org.junit.runner.Description
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class ProjectContextViewModelTest {
    @get:Rule
    val mainDispatcherRule = ContextTestMainDispatcherRule()

    @Test
    fun aggregatesLiveDatabaseCountsAndSyncStatus() = runTest(mainDispatcherRule.dispatcher) {
        val now = Instant.parse("2026-09-01T12:00:00Z")
        val zoneId = ZoneId.of("America/La_Paz")
        val systemTechId = CatalogItemId("11111111-1111-4111-8111-111111111111")
        val customTechId = CatalogItemId("22222222-2222-4222-8222-222222222222")
        val meditationRepo = FakeMeditationRepository(
            listOf(
                SessionSnapshot(
                    MeditationSession(
                        id = MeditationSessionId("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa"),
                        localDate = LocalDate.of(2026, 9, 1),
                        startedAt = null,
                        endedAt = null,
                        timePrecision = TimePrecision.DATE_ONLY,
                        zoneId = zoneId,
                        plannedDurationSeconds = null,
                        actualDurationSeconds = 600,
                        techniqueId = systemTechId,
                        status = SessionStatus.COMPLETED,
                        shortNote = "Sintético activo",
                        gratitudeText = null,
                        source = RecordSource.MANUAL,
                        sourceReference = null,
                        createdAt = now,
                        updatedAt = now,
                        deletedAt = null,
                    ),
                    emptyList(),
                    emptyList(),
                    emptyList(),
                ),
            ),
        )
        val catalogRepo = FakeCatalogRepository(
            listOf(
                CatalogItem(
                    id = systemTechId,
                    category = CatalogCategory.TECHNIQUE,
                    canonicalKey = "vipassana",
                    displayName = "Vipassana",
                    description = "Atención plena.",
                    isSystem = true,
                    isActive = true,
                    sortOrder = 1,
                    createdAt = now,
                    updatedAt = now,
                ),
                CatalogItem(
                    id = customTechId,
                    category = CatalogCategory.TECHNIQUE,
                    canonicalKey = "sintetica",
                    displayName = "Sintética",
                    description = "Técnica sintética de prueba.",
                    isSystem = false,
                    isActive = true,
                    sortOrder = 2,
                    createdAt = now,
                    updatedAt = now,
                ),
            ),
        )
        val syncRepo = StaticSyncRepository(
            SyncStatusSnapshot(
                isConfigured = true,
                authState = SyncAuthState.SignedIn("uid-synthetic", "test@example.com"),
                networkPolicy = SyncNetworkPolicy.WIFI_ONLY,
                connectionState = SyncConnectionState.REALTIME_ACTIVE,
                pendingOutboxCount = 2,
                realtimeConnected = true,
            ),
        )

        val vm = ProjectContextViewModel(
            observeActiveSessions = ObserveActiveSessionsUseCase(meditationRepo),
            observeTrashSessions = ObserveTrashSessionsUseCase(meditationRepo),
            observeAllTechniques = ObserveAllTechniquesUseCase(catalogRepo),
            syncRepository = syncRepo,
            readContinuitySummary = {
                ContinuitySummarySnapshot(
                    automaticBackupEnabled = true,
                    lastVerifiedBackupAt = "2026-09-01T12:00:00Z",
                )
            },
            workDispatcher = mainDispatcherRule.dispatcher,
        )
        advanceUntilIdle()

        val state = vm.uiState.value
        assertEquals(1, state.activeSessionsCount)
        assertEquals(0, state.trashedSessionsCount)
        assertEquals(2, state.totalTechniquesCount)
        assertEquals(1, state.customTechniquesCount)
        assertEquals(2, state.syncStatus.pendingOutboxCount)
        assertTrue(state.autoBackupEnabled)
        assertEquals("2026-09-01T12:00:00Z", state.lastVerifiedBackupAt)
        assertTrue(state.ledgerItems.any { it.isWin })
        assertTrue(state.ledgerItems.any { !it.isWin })
    }
}

private class StaticSyncRepository(snapshot: SyncStatusSnapshot) : SyncRepository {
    private val flow = MutableStateFlow(snapshot)
    override fun observeSyncStatus(): Flow<SyncStatusSnapshot> = flow
    override suspend fun signInWithEmail(email: String, password: String) =
        DataResult.Success(SyncAuthState.SignedIn("u", email))
    override suspend fun signUpWithEmail(email: String, password: String) =
        DataResult.Success(SyncSignUpResult.ConfirmationRequired(email))
    override suspend fun signOut() = DataResult.Success(Unit)
    override suspend fun setNetworkPolicy(policy: SyncNetworkPolicy) = DataResult.Success(Unit)
    override suspend fun triggerSyncNow() = DataResult.Success(Unit)
    override fun notifyLocalDataChanged() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class ContextTestMainDispatcherRule(
    val dispatcher: TestDispatcher = StandardTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
