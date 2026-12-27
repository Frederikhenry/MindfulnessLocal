package bo.com.fdx.mindfulnesslocal.feature.sync

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import bo.com.fdx.mindfulnesslocal.domain.result.DataError
import bo.com.fdx.mindfulnesslocal.domain.result.DataResult
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncConnectionState
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncNetworkPolicy
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncRepository
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncSignUpResult
import bo.com.fdx.mindfulnesslocal.domain.sync.SyncStatusSnapshot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class SyncAccountUiState(
    val status: SyncStatusSnapshot = SyncStatusSnapshot(),
    val email: String = "",
    val password: String = "",
    val isCreateAccountMode: Boolean = false,
    val isSubmittingAuth: Boolean = false,
    val isTriggeringSync: Boolean = false,
    val infoMessage: String? = null,
    val errorMessage: String? = null,
) {
    val wifiOnlyEnabled: Boolean
        get() = status.networkPolicy == SyncNetworkPolicy.WIFI_ONLY
}

class SyncAccountViewModel(
    private val syncRepository: SyncRepository,
    private val workDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SyncAccountUiState())
    val uiState: StateFlow<SyncAccountUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch(workDispatcher) {
            syncRepository.observeSyncStatus()
                .catch { throwable ->
                    if (throwable is CancellationException) throw throwable
                    _uiState.update {
                        it.copy(errorMessage = "No se pudo leer el estado de sincronización.")
                    }
                }
                .collect { snapshot ->
                    _uiState.update { current ->
                        current.copy(status = snapshot)
                    }
                }
        }
    }

    fun onEmailChanged(value: String) {
        _uiState.update {
            it.copy(
                email = value,
                errorMessage = null,
                infoMessage = null,
            )
        }
    }

    fun onPasswordChanged(value: String) {
        _uiState.update {
            it.copy(
                password = value,
                errorMessage = null,
                infoMessage = null,
            )
        }
    }

    fun onModeSelected(createAccount: Boolean) {
        _uiState.update {
            it.copy(
                isCreateAccountMode = createAccount,
                errorMessage = null,
                infoMessage = null,
            )
        }
    }

    fun onSubmitAuth() {
        val current = _uiState.value
        if (current.isSubmittingAuth) return
        val cleanEmail = current.email.trim()
        if (!isValidEmailFormat(cleanEmail)) {
            _uiState.update {
                it.copy(errorMessage = "Ingresa un correo electrónico válido.")
            }
            return
        }
        if (current.password.length < MIN_PASSWORD_LENGTH) {
            _uiState.update {
                it.copy(errorMessage = "La contraseña debe tener al menos $MIN_PASSWORD_LENGTH caracteres.")
            }
            return
        }

        _uiState.update {
            it.copy(
                isSubmittingAuth = true,
                errorMessage = null,
                infoMessage = null,
            )
        }

        viewModelScope.launch(workDispatcher) {
            if (current.isCreateAccountMode) {
                when (val result = syncRepository.signUpWithEmail(cleanEmail, current.password)) {
                    is DataResult.Success -> when (val value = result.value) {
                        is SyncSignUpResult.ConfirmationRequired -> {
                            _uiState.update {
                                it.copy(
                                    isSubmittingAuth = false,
                                    isCreateAccountMode = false,
                                    password = "",
                                    infoMessage = "Revisa tu correo (${value.email}) para confirmar tu cuenta y luego inicia sesión.",
                                    errorMessage = null,
                                )
                            }
                        }
                        is SyncSignUpResult.SignedIn -> {
                            _uiState.update {
                                it.copy(
                                    isSubmittingAuth = false,
                                    password = "",
                                    infoMessage = "Cuenta creada y conectada (${value.session.email}). Tu historial se sincronizará automáticamente.",
                                    errorMessage = null,
                                )
                            }
                        }
                    }
                    is DataResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isSubmittingAuth = false,
                                errorMessage = mapAuthFailureMessage(
                                    error = result.error,
                                    isConfigured = _uiState.value.status.isConfigured,
                                    isSignUp = true,
                                ),
                            )
                        }
                    }
                }
            } else {
                when (val result = syncRepository.signInWithEmail(cleanEmail, current.password)) {
                    is DataResult.Success -> {
                        _uiState.update {
                            it.copy(
                                isSubmittingAuth = false,
                                password = "",
                                infoMessage = "Sesión iniciada (${result.value.email}). Sincronizando tus sesiones entre dispositivos.",
                                errorMessage = null,
                            )
                        }
                    }
                    is DataResult.Failure -> {
                        _uiState.update {
                            it.copy(
                                isSubmittingAuth = false,
                                errorMessage = mapAuthFailureMessage(
                                    error = result.error,
                                    isConfigured = _uiState.value.status.isConfigured,
                                    isSignUp = false,
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    fun onWifiOnlyToggled(wifiOnly: Boolean) {
        val targetPolicy = if (wifiOnly) {
            SyncNetworkPolicy.WIFI_ONLY
        } else {
            SyncNetworkPolicy.REALTIME_ALWAYS
        }
        viewModelScope.launch(workDispatcher) {
            when (syncRepository.setNetworkPolicy(targetPolicy)) {
                is DataResult.Success -> {
                    _uiState.update {
                        it.copy(
                            infoMessage = if (wifiOnly) {
                                "Modo Solo Wi-Fi activado. Los cambios se sincronizarán cuando estés en Wi-Fi."
                            } else {
                                "Sincronización automática activa en Wi-Fi o datos móviles."
                            },
                            errorMessage = null,
                        )
                    }
                }
                is DataResult.Failure -> {
                    _uiState.update {
                        it.copy(errorMessage = "No se pudo actualizar la preferencia de red.")
                    }
                }
            }
        }
    }

    fun onSyncNowClicked() {
        if (_uiState.value.isTriggeringSync) return
        _uiState.update {
            it.copy(
                isTriggeringSync = true,
                errorMessage = null,
                infoMessage = null,
            )
        }
        viewModelScope.launch(workDispatcher) {
            when (syncRepository.triggerSyncNow()) {
                is DataResult.Success -> {
                    val snapshot = _uiState.value.status
                    val message = when (snapshot.connectionState) {
                        SyncConnectionState.WAITING_FOR_WIFI ->
                            "Tu política está en Solo Wi-Fi. Se sincronizará automáticamente al conectarte a una red Wi-Fi."
                        SyncConnectionState.OFFLINE ->
                            "Sin conexión a internet. Tus cambios quedan guardados localmente y se subirán al reconectar."
                        SyncConnectionState.SIGNED_OUT ->
                            "Inicia sesión con tu correo para sincronizar en la nube."
                        SyncConnectionState.UNCONFIGURED ->
                            "Falta configurar las claves públicas de Supabase en local.properties."
                        else -> "Sincronización completada."
                    }
                    _uiState.update {
                        it.copy(
                            isTriggeringSync = false,
                            infoMessage = message,
                            errorMessage = null,
                        )
                    }
                }
                is DataResult.Failure -> {
                    _uiState.update {
                        it.copy(
                            isTriggeringSync = false,
                            errorMessage = "No se pudo completar la sincronización. Tus sesiones locales siguen a salvo en ancla.db.",
                        )
                    }
                }
            }
        }
    }

    fun onSignOutClicked() {
        viewModelScope.launch(workDispatcher) {
            when (syncRepository.signOut()) {
                is DataResult.Success -> {
                    _uiState.update {
                        it.copy(
                            password = "",
                            infoMessage = "Sesión cerrada. Tu historial local sigue intacto en este teléfono.",
                            errorMessage = null,
                        )
                    }
                }
                is DataResult.Failure -> {
                    _uiState.update {
                        it.copy(errorMessage = "No se pudo cerrar sesión correctamente.")
                    }
                }
            }
        }
    }

    fun dismissMessages() {
        _uiState.update {
            it.copy(
                infoMessage = null,
                errorMessage = null,
            )
        }
    }

    private fun mapAuthFailureMessage(
        error: DataError,
        isConfigured: Boolean,
        isSignUp: Boolean,
    ): String {
        if (!isConfigured) {
            return "Falta configurar SUPABASE_URL y SUPABASE_PUBLISHABLE_KEY en local.properties para conectar tu cuenta."
        }
        return when (error) {
            is DataError.InvalidData ->
                "Verifica que el correo sea válido y la contraseña tenga al menos $MIN_PASSWORD_LENGTH caracteres."
            else -> if (isSignUp) {
                "No se pudo crear la cuenta. Verifica tu conexión o si el correo ya está registrado."
            } else {
                "No se pudo iniciar sesión. Revisa tu correo, contraseña y conexión a internet."
            }
        }
    }

    private fun isValidEmailFormat(email: String): Boolean {
        val at = email.indexOf('@')
        if (at <= 0 || at >= email.length - 3) return false
        val dot = email.indexOf('.', at + 1)
        return dot > at + 1 && dot < email.length - 1 && !email.contains(' ')
    }

    companion object {
        const val MIN_PASSWORD_LENGTH = 6
    }
}
