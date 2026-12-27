package bo.com.fdx.mindfulnesslocal.feature.sync

import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncAuthState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncConnectionState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncNetworkPolicy
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncRepository
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncSignUpResult
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncStatusSnapshot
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
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class SyncAccountViewModelTest {
    @get:Rule
    val mainDispatcherRule = SyncTestMainDispatcherRule()

    @Test
    fun rejectsInvalidEmailOrShortPasswordBeforeCallingRepository() = runTest(mainDispatcherRule.dispatcher) {
        val repo = FakeSyncRepository()
        val vm = SyncAccountViewModel(repo, mainDispatcherRule.dispatcher)
        advanceUntilIdle()

        vm.onEmailChanged("correo-invalido")
        vm.onPasswordChanged("123456")
        vm.onSubmitAuth()
        advanceUntilIdle()

        assertEquals(0, repo.signInCalls)
        assertNotNull(vm.uiState.value.errorMessage)

        vm.onEmailChanged("usuario@example.com")
        vm.onPasswordChanged("123")
        vm.onSubmitAuth()
        advanceUntilIdle()

        assertEquals(0, repo.signInCalls)
        assertTrue(vm.uiState.value.errorMessage!!.contains("6"))
    }

    @Test
    fun signInUpdatesConnectedStateAndClearsPassword() = runTest(mainDispatcherRule.dispatcher) {
        val repo = FakeSyncRepository()
        val vm = SyncAccountViewModel(repo, mainDispatcherRule.dispatcher)
        advanceUntilIdle()

        vm.onEmailChanged("practica@example.com")
        vm.onPasswordChanged("secret123")
        vm.onSubmitAuth()
        advanceUntilIdle()

        assertEquals(1, repo.signInCalls)
        assertEquals("", vm.uiState.value.password)
        assertEquals(SyncConnectionState.REALTIME_ACTIVE, vm.uiState.value.status.connectionState)
        assertEquals(
            SyncAuthState.SignedIn("uid-synthetic", "practica@example.com"),
            vm.uiState.value.status.authState,
        )
        assertNull(vm.uiState.value.errorMessage)
        assertNotNull(vm.uiState.value.infoMessage)
    }

    @Test
    fun signUpConfirmationRequiredSwitchesBackToSignInWithHelpfulPrompt() = runTest(mainDispatcherRule.dispatcher) {
        val repo = FakeSyncRepository(signUpRequiresConfirmation = true)
        val vm = SyncAccountViewModel(repo, mainDispatcherRule.dispatcher)
        advanceUntilIdle()

        vm.onModeSelected(createAccount = true)
        vm.onEmailChanged("nuevo@example.com")
        vm.onPasswordChanged("clave1234")
        vm.onSubmitAuth()
        advanceUntilIdle()

        assertEquals(1, repo.signUpCalls)
        assertEquals(false, vm.uiState.value.isCreateAccountMode)
        assertEquals("", vm.uiState.value.password)
        assertTrue(vm.uiState.value.infoMessage!!.contains("nuevo@example.com"))
    }

    @Test
    fun wifiOnlyToggleAndSyncNowReflectWaitingStateCleanly() = runTest(mainDispatcherRule.dispatcher) {
        val repo = FakeSyncRepository(onWifi = false)
        val vm = SyncAccountViewModel(repo, mainDispatcherRule.dispatcher)
        advanceUntilIdle()

        vm.onEmailChanged("practica@example.com")
        vm.onPasswordChanged("clave1234")
        vm.onSubmitAuth()
        advanceUntilIdle()

        vm.onWifiOnlyToggled(true)
        advanceUntilIdle()

        assertEquals(SyncNetworkPolicy.WIFI_ONLY, vm.uiState.value.status.networkPolicy)
        assertTrue(vm.uiState.value.wifiOnlyEnabled)
        assertEquals(SyncConnectionState.WAITING_FOR_WIFI, vm.uiState.value.status.connectionState)

        vm.onSyncNowClicked()
        advanceUntilIdle()

        assertEquals(1, repo.syncNowCalls)
        assertTrue(vm.uiState.value.infoMessage!!.contains("Solo Wi-Fi"))
    }

    @Test
    fun unconfiguredSupabaseFailureShowsClearLocalPropertiesGuidance() = runTest(mainDispatcherRule.dispatcher) {
        val repo = FakeSyncRepository(isConfigured = false)
        val vm = SyncAccountViewModel(repo, mainDispatcherRule.dispatcher)
        advanceUntilIdle()

        vm.onEmailChanged("practica@example.com")
        vm.onPasswordChanged("clave1234")
        vm.onSubmitAuth()
        advanceUntilIdle()

        assertTrue(vm.uiState.value.errorMessage!!.contains("local.properties"))
    }

    @Test
    fun signOutPreservesFriendlyLocalSafetyMessage() = runTest(mainDispatcherRule.dispatcher) {
        val repo = FakeSyncRepository()
        val vm = SyncAccountViewModel(repo, mainDispatcherRule.dispatcher)
        advanceUntilIdle()

        vm.onEmailChanged("practica@example.com")
        vm.onPasswordChanged("clave1234")
        vm.onSubmitAuth()
        advanceUntilIdle()

        vm.onSignOutClicked()
        advanceUntilIdle()

        assertEquals(SyncAuthState.SignedOut, vm.uiState.value.status.authState)
        assertEquals(SyncConnectionState.SIGNED_OUT, vm.uiState.value.status.connectionState)
        assertTrue(vm.uiState.value.infoMessage!!.contains("local"))
    }
}

private class FakeSyncRepository(
    private val isConfigured: Boolean = true,
    private val onWifi: Boolean = true,
    private val signUpRequiresConfirmation: Boolean = false,
) : SyncRepository {
    var signInCalls = 0
    var signUpCalls = 0
    var syncNowCalls = 0

    private val state = MutableStateFlow(
        SyncStatusSnapshot(
            isConfigured = isConfigured,
            authState = SyncAuthState.SignedOut,
            networkPolicy = SyncNetworkPolicy.REALTIME_ALWAYS,
            connectionState = if (isConfigured) SyncConnectionState.SIGNED_OUT else SyncConnectionState.UNCONFIGURED,
        ),
    )

    override fun observeSyncStatus(): Flow<SyncStatusSnapshot> = state

    override suspend fun signInWithEmail(email: String, password: String): DataResult<SyncAuthState.SignedIn> {
        signInCalls++
        if (!isConfigured) {
            return DataResult.Failure(DataError.StorageFailure("signInWithEmail", "Sync"))
        }
        val signedIn = SyncAuthState.SignedIn("uid-synthetic", email)
        val policy = state.value.networkPolicy
        state.value = state.value.copy(
            authState = signedIn,
            connectionState = if (policy == SyncNetworkPolicy.WIFI_ONLY && !onWifi) {
                SyncConnectionState.WAITING_FOR_WIFI
            } else {
                SyncConnectionState.REALTIME_ACTIVE
            },
            realtimeConnected = policy != SyncNetworkPolicy.WIFI_ONLY || onWifi,
        )
        return DataResult.Success(signedIn)
    }

    override suspend fun signUpWithEmail(email: String, password: String): DataResult<SyncSignUpResult> {
        signUpCalls++
        if (!isConfigured) {
            return DataResult.Failure(DataError.StorageFailure("signUpWithEmail", "Sync"))
        }
        return if (signUpRequiresConfirmation) {
            DataResult.Success(SyncSignUpResult.ConfirmationRequired(email))
        } else {
            val signedIn = SyncAuthState.SignedIn("uid-synthetic", email)
            state.value = state.value.copy(
                authState = signedIn,
                connectionState = SyncConnectionState.REALTIME_ACTIVE,
                realtimeConnected = true,
            )
            DataResult.Success(SyncSignUpResult.SignedIn(signedIn))
        }
    }

    override suspend fun signOut(): DataResult<Unit> {
        state.value = state.value.copy(
            authState = SyncAuthState.SignedOut,
            connectionState = if (isConfigured) SyncConnectionState.SIGNED_OUT else SyncConnectionState.UNCONFIGURED,
            realtimeConnected = false,
        )
        return DataResult.Success(Unit)
    }

    override suspend fun setNetworkPolicy(policy: SyncNetworkPolicy): DataResult<Unit> {
        val signedIn = state.value.authState is SyncAuthState.SignedIn
        state.value = state.value.copy(
            networkPolicy = policy,
            connectionState = when {
                !isConfigured -> SyncConnectionState.UNCONFIGURED
                !signedIn -> SyncConnectionState.SIGNED_OUT
                policy == SyncNetworkPolicy.WIFI_ONLY && !onWifi -> SyncConnectionState.WAITING_FOR_WIFI
                else -> SyncConnectionState.REALTIME_ACTIVE
            },
            realtimeConnected = signedIn && (policy != SyncNetworkPolicy.WIFI_ONLY || onWifi),
        )
        return DataResult.Success(Unit)
    }

    override suspend fun triggerSyncNow(): DataResult<Unit> {
        syncNowCalls++
        return DataResult.Success(Unit)
    }

    override fun notifyLocalDataChanged() = Unit
}

@OptIn(ExperimentalCoroutinesApi::class)
class SyncTestMainDispatcherRule(
    val dispatcher: TestDispatcher = StandardTestDispatcher(),
) : TestWatcher() {
    override fun starting(description: Description) {
        Dispatchers.setMain(dispatcher)
    }

    override fun finished(description: Description) {
        Dispatchers.resetMain()
    }
}
