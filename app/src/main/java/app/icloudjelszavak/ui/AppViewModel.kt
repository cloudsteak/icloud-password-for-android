package app.icloudjelszavak.ui

import android.app.Application
import android.view.autofill.AutofillManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import app.icloudjelszavak.IcloudJelszavakApp
import app.icloudjelszavak.apple.AppleAuthorizeUrl
import app.icloudjelszavak.apple.AppleIdTokenVerifier
import app.icloudjelszavak.apple.AppleJwksClient
import app.icloudjelszavak.apple.ApplePendingAuth
import app.icloudjelszavak.apple.AppleRedirectParser
import app.icloudjelszavak.apple.IcloudPasswordSync
import app.icloudjelszavak.apple.JwksFetchException
import app.icloudjelszavak.apple.PasswordSyncResult
import app.icloudjelszavak.apple.TokenRejectedException
import app.icloudjelszavak.vault.AppleSession
import app.icloudjelszavak.vault.Credential
import app.icloudjelszavak.vault.VaultRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class UserMessage {
    OpenedApple,
    BrowserMissing,
    SignInExpired,
    CodeNeedsServer,
    TokenRejected,
    KeysUnavailable,
    AppleDenied,
    AppleInvalid,
    NoScreenLock,
    Wiped,
}

sealed interface UiRequest {
    data class OpenUrl(val url: String) : UiRequest

    data object Unlock : UiRequest

    data object ConfirmWipe : UiRequest
}

data class UiState(
    val session: AppleSession? = null,
    val unlocked: Boolean = false,
    val credentials: List<Credential> = emptyList(),
    val query: String = "",
    val selectedId: String? = null,
    val autofillEnabled: Boolean = false,
    val emphasizeBlocker: Boolean = false,
    val message: UserMessage? = null,
    val canOpenApple: Boolean = false,
)

class AppViewModel(
    application: Application,
    private val repository: VaultRepository,
    private val pendingAuth: ApplePendingAuth,
    private val jwks: AppleJwksClient,
    private val verifier: AppleIdTokenVerifier,
    private val sync: IcloudPasswordSync,
) : AndroidViewModel(application) {
    private val config = (application as IcloudJelszavakApp).authConfig
    private val _state = MutableStateFlow(UiState(canOpenApple = config.canOpenApplePage))
    val state = _state
    private val _requests = MutableSharedFlow<UiRequest>(
        extraBufferCapacity = 1,
        onBufferOverflow = BufferOverflow.DROP_OLDEST,
    )
    val requests = _requests.asSharedFlow()

    init {
        val session = runCatching { repository.readSession() }.getOrNull()
        _state.update { it.copy(session = session) }
        viewModelScope.launch {
            repository.observeCredentials().collect { list ->
                _state.update { current ->
                    if (current.unlocked) current.copy(credentials = list) else current
                }
            }
        }
    }

    fun refreshAutofill() {
        val manager = getApplication<Application>().getSystemService(AutofillManager::class.java)
        _state.update { it.copy(autofillEnabled = manager?.hasEnabledAutofillServices() == true) }
    }

    fun onSignInClick() {
        if (!config.canOpenApplePage) {
            _state.update { it.copy(emphasizeBlocker = true) }
            return
        }
        val pending = pendingAuth.begin()
        val url = AppleAuthorizeUrl.build(config, pending.state, pending.nonce)
        _state.update { it.copy(message = UserMessage.OpenedApple) }
        _requests.tryEmit(UiRequest.OpenUrl(url))
    }

    fun onBrowserMissing() {
        pendingAuth.clear()
        _state.update { it.copy(message = UserMessage.BrowserMissing) }
    }

    fun onRedirect(uri: String) {
        viewModelScope.launch {
            val parsed = AppleRedirectParser.parse(uri) ?: return@launch
            val pending = pendingAuth.consume(parsed.state)
            if (pending == null) {
                show(UserMessage.SignInExpired)
                return@launch
            }
            if (!parsed.error.isNullOrBlank()) {
                show(if (parsed.error == "access_denied") UserMessage.AppleDenied else UserMessage.AppleInvalid)
                return@launch
            }
            val token = parsed.idToken
            if (token.isNullOrBlank()) {
                show(UserMessage.CodeNeedsServer)
                return@launch
            }
            try {
                val keys = withContext(Dispatchers.IO) { jwks.fetch() }
                val identity = verifier.verify(token, keys, config.servicesId, pending.nonce)
                val synced = sync.fetch(identity)
                if (synced is PasswordSyncResult.Synced) {
                    repository.replaceIcloud(identity.subject, synced.credentials)
                }
                repository.saveSession(AppleSession(identity.subject, identity.email))
                _state.update {
                    it.copy(
                        session = repository.readSession(),
                        unlocked = false,
                        message = null,
                        selectedId = null,
                        credentials = emptyList(),
                    )
                }
                _requests.tryEmit(UiRequest.Unlock)
            } catch (_: JwksFetchException) {
                show(UserMessage.KeysUnavailable)
            } catch (_: TokenRejectedException) {
                show(UserMessage.TokenRejected)
            }
        }
    }

    fun onBackground() {
        if (_state.value.session != null) {
            _state.update { it.copy(unlocked = false, credentials = emptyList(), selectedId = null) }
        }
    }

    fun requestUnlock() {
        if (_state.value.session != null && !_state.value.unlocked) {
            _requests.tryEmit(UiRequest.Unlock)
        }
    }

    fun onUnlocked() {
        viewModelScope.launch {
            val credentials = repository.credentialsForAutofill()
            _state.update { it.copy(unlocked = true, credentials = credentials) }
        }
    }

    fun onUnlockUnavailable() {
        show(UserMessage.NoScreenLock)
    }

    fun onQuery(query: String) {
        _state.update { it.copy(query = query) }
    }

    fun onSelect(id: String) {
        _state.update { it.copy(selectedId = id) }
    }

    fun onClearSelection() {
        _state.update { it.copy(selectedId = null) }
    }

    fun signOut() {
        repository.clearSession()
        pendingAuth.clear()
        _state.update {
            it.copy(session = null, unlocked = false, credentials = emptyList(), selectedId = null, query = "")
        }
    }

    fun requestWipe() {
        _requests.tryEmit(UiRequest.ConfirmWipe)
    }

    fun onWipeConfirmed() {
        viewModelScope.launch {
            repository.wipeCredentials()
            repository.clearSession()
            pendingAuth.clear()
            _state.update {
                UiState(
                    canOpenApple = config.canOpenApplePage,
                    message = UserMessage.Wiped,
                    autofillEnabled = it.autofillEnabled,
                )
            }
        }
    }

    fun dismissMessage() {
        _state.update { it.copy(message = null) }
    }

    private fun show(message: UserMessage) {
        _state.update { it.copy(message = message) }
    }
}

class AppViewModelFactory(private val app: IcloudJelszavakApp) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return AppViewModel(
            application = app,
            repository = app.repository,
            pendingAuth = app.pendingAuth,
            jwks = app.jwks,
            verifier = app.verifier,
            sync = app.sync,
        ) as T
    }
}
