package app.icloudjelszavak.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.icloudjelszavak.R

@Composable
fun SignInScreen(
    wide: Boolean,
    canOpenApple: Boolean,
    autofillEnabled: Boolean,
    emphasizeBlocker: Boolean,
    message: UserMessage?,
    onSignIn: () -> Unit,
    onEnableAutofill: () -> Unit,
    onWipe: () -> Unit,
    onDismissMessage: () -> Unit,
) {
    val scroll = rememberScrollState()
    if (wide) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(28.dp),
            horizontalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Intro(canOpenApple, message, onSignIn, onDismissMessage)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                BlockerCard(emphasizeBlocker)
                PasswordFetchCard()
                AutofillCard(autofillEnabled, onEnableAutofill)
                TextButton(onClick = onWipe) { Text(stringResource(R.string.wipe_device)) }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scroll)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Intro(canOpenApple, message, onSignIn, onDismissMessage)
            BlockerCard(emphasizeBlocker)
            PasswordFetchCard()
            AutofillCard(autofillEnabled, onEnableAutofill)
            TextButton(onClick = onWipe) { Text(stringResource(R.string.wipe_device)) }
        }
    }
}

@Composable
private fun Intro(
    canOpenApple: Boolean,
    message: UserMessage?,
    onSignIn: () -> Unit,
    onDismissMessage: () -> Unit,
) {
    Text(
        stringResource(R.string.sign_in_headline),
        style = MaterialTheme.typography.headlineMedium,
        modifier = Modifier.semantics { heading() },
    )
    Text(stringResource(R.string.sign_in_intro), style = MaterialTheme.typography.bodyLarge)
    Text(stringResource(R.string.step_open), style = MaterialTheme.typography.bodyLarge)
    Text(stringResource(R.string.step_sign_in), style = MaterialTheme.typography.bodyLarge)
    Text(stringResource(R.string.step_autofill), style = MaterialTheme.typography.bodyLarge)
    Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth()) {
        Text(
            stringResource(
                if (canOpenApple) R.string.sign_in_button else R.string.sign_in_button_unavailable,
            ),
        )
    }
    Text(
        stringResource(if (canOpenApple) R.string.sign_in_ready else R.string.sign_in_not_configured),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    if (message != null) {
        Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(messageText(message), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = onDismissMessage) { Text(stringResource(R.string.dismiss)) }
            }
        }
    }
}

@Composable
private fun BlockerCard(emphasized: Boolean) {
    val colors = if (emphasized) {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    } else {
        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
    }
    Card(colors = colors) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.sign_in_blocker_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.sign_in_blocker_body), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun PasswordFetchCard() {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.fetch_blocker_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(stringResource(R.string.fetch_blocker_body), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
fun AutofillCard(enabled: Boolean, onEnable: () -> Unit, detailed: Boolean = true) {
    Card {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.autofill_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.semantics { heading() },
            )
            Text(
                stringResource(if (enabled) R.string.autofill_on else R.string.autofill_off),
                style = MaterialTheme.typography.bodyMedium,
            )
            if (detailed) {
                Text(stringResource(R.string.autofill_steps), style = MaterialTheme.typography.bodyMedium)
            }
            OutlinedButton(onClick = onEnable, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.autofill_enable))
            }
        }
    }
}

@Composable
fun messageText(message: UserMessage): String = stringResource(
    when (message) {
        UserMessage.OpenedApple -> R.string.msg_opened_apple
        UserMessage.BrowserMissing -> R.string.msg_no_browser
        UserMessage.SignInExpired -> R.string.msg_expired
        UserMessage.CodeNeedsServer -> R.string.msg_code_needs_server
        UserMessage.TokenRejected -> R.string.msg_token_rejected
        UserMessage.KeysUnavailable -> R.string.msg_keys_unavailable
        UserMessage.AppleDenied -> R.string.msg_apple_denied
        UserMessage.AppleInvalid -> R.string.msg_apple_invalid
        UserMessage.NoScreenLock -> R.string.no_screen_lock
        UserMessage.Wiped -> R.string.msg_wiped
    },
)
