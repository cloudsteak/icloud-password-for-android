package app.icloudjelszavak.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.icloudjelszavak.R
import app.icloudjelszavak.vault.CredentialLogic

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppRoot(
    viewModel: AppViewModel,
    onCopy: (String) -> Unit,
    onEnableAutofill: () -> Unit,
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var confirmSignOut by rememberSaveable { mutableStateOf(false) }
    var confirmWipe by rememberSaveable { mutableStateOf(false) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    if (state.session != null && state.unlocked) {
                        IconButton(onClick = { confirmSignOut = true }) {
                            Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = stringResource(R.string.sign_out))
                        }
                    }
                },
            )
        },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding)) {
            val wide = maxWidth >= 600.dp
            val showingDetail = !wide && state.unlocked && state.selectedId != null &&
                state.credentials.any { it.id == state.selectedId }
            BackHandler(enabled = showingDetail) { viewModel.onClearSelection() }
            Column(Modifier.fillMaxSize()) {
                when {
                    state.session == null -> SignInScreen(
                        wide = wide,
                        canOpenApple = state.canOpenApple,
                        autofillEnabled = state.autofillEnabled,
                        emphasizeBlocker = state.emphasizeBlocker,
                        message = state.message,
                        onSignIn = viewModel::onSignInClick,
                        onEnableAutofill = onEnableAutofill,
                        onWipe = { confirmWipe = true },
                        onDismissMessage = viewModel::dismissMessage,
                    )
                    !state.unlocked -> LockScreen(
                        email = state.session?.email,
                        message = state.message,
                        onUnlock = viewModel::requestUnlock,
                        onDismissMessage = viewModel::dismissMessage,
                    )
                    else -> VaultScreen(
                        wide = wide,
                        credentials = CredentialLogic.sorted(state.credentials),
                        query = state.query,
                        selectedId = state.selectedId,
                        autofillEnabled = state.autofillEnabled,
                        onQuery = viewModel::onQuery,
                        onSelect = viewModel::onSelect,
                        onBack = viewModel::onClearSelection,
                        onEnableAutofill = onEnableAutofill,
                        onCopy = onCopy,
                    )
                }
            }
        }
    }
    if (confirmSignOut) {
        AlertDialog(
            onDismissRequest = { confirmSignOut = false },
            title = { Text(stringResource(R.string.sign_out)) },
            text = { Text(stringResource(R.string.sign_out_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmSignOut = false
                    viewModel.signOut()
                }) { Text(stringResource(R.string.sign_out)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmSignOut = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
    if (confirmWipe) {
        AlertDialog(
            onDismissRequest = { confirmWipe = false },
            title = { Text(stringResource(R.string.wipe_device)) },
            text = { Text(stringResource(R.string.wipe_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmWipe = false
                    viewModel.requestWipe()
                }) { Text(stringResource(R.string.wipe_confirm)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmWipe = false }) { Text(stringResource(R.string.cancel)) }
            },
        )
    }
}

@Composable
private fun LockScreen(
    email: String?,
    message: UserMessage?,
    onUnlock: () -> Unit,
    onDismissMessage: () -> Unit,
) {
    Column(
        Modifier.fillMaxSize().padding(28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, androidx.compose.ui.Alignment.CenterVertically),
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null)
        Text(stringResource(R.string.unlock_title), style = MaterialTheme.typography.headlineSmall)
        Text(
            if (email.isNullOrBlank()) stringResource(R.string.signed_in_generic) else stringResource(R.string.signed_in_email, email),
            style = MaterialTheme.typography.bodyLarge,
        )
        Text(stringResource(R.string.unlock_subtitle), style = MaterialTheme.typography.bodyMedium)
        Button(onClick = onUnlock) { Text(stringResource(R.string.unlock_button)) }
        if (message != null) {
            Text(messageText(message), style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = onDismissMessage) { Text(stringResource(R.string.dismiss)) }
        }
    }
}
