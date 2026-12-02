package app.icloudjelszavak.autofill

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import android.view.autofill.AutofillId
import android.view.autofill.AutofillManager
import androidx.activity.compose.setContent
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.icloudjelszavak.IcloudJelszavakApp
import app.icloudjelszavak.R
import app.icloudjelszavak.ui.theme.IcloudJelszavakTheme
import app.icloudjelszavak.vault.Credential
import app.icloudjelszavak.vault.DomainMatch
import kotlinx.coroutines.runBlocking

class AutofillAuthActivity : AppCompatActivity() {
    private var prompted = false
    private var authenticated = false
    private var picker by mutableStateOf<List<Credential>?>(null)
    private var lockedOut by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        authenticated = savedInstanceState?.getBoolean(STATE_AUTH) == true
        setContent {
            IcloudJelszavakTheme {
                Surface(Modifier.fillMaxSize()) {
                    when {
                        lockedOut -> Message(stringResource(R.string.no_screen_lock))
                        picker == null -> Message(stringResource(R.string.unlock_title))
                        else -> Picker(picker.orEmpty(), ::release)
                    }
                }
            }
        }
        if (authenticated && intent.getBooleanExtra(AutofillExtras.PICKER, false)) {
            showPicker()
        }
    }

    override fun onResume() {
        super.onResume()
        if (!authenticated && !prompted) {
            prompted = true
            prompt()
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_AUTH, authenticated)
    }

    private fun prompt() {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        val can = BiometricManager.from(this).canAuthenticate(authenticators)
        if (can != BiometricManager.BIOMETRIC_SUCCESS) {
            lockedOut = true
            return
        }
        val prompt = BiometricPrompt(
            this,
            mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    authenticated = true
                    onAuthenticated()
                }

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    setResult(RESULT_CANCELED)
                    finish()
                }
            },
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(getString(R.string.unlock_title))
                .setSubtitle(getString(R.string.unlock_subtitle))
                .setAllowedAuthenticators(authenticators)
                .build(),
        )
    }

    private fun onAuthenticated() {
        val credentialId = intent.getStringExtra(AutofillExtras.CREDENTIAL_ID)
        if (intent.getBooleanExtra(AutofillExtras.PICKER, false) || credentialId.isNullOrBlank()) {
            showPicker()
            return
        }
        val credential = runBlocking {
            (application as IcloudJelszavakApp).repository.find(credentialId)
        }
        if (credential == null) {
            setResult(RESULT_CANCELED)
            finish()
        } else {
            release(credential)
        }
    }

    private fun showPicker() {
        picker = runBlocking {
            (application as IcloudJelszavakApp).repository.credentialsForAutofill()
        }
    }

    private fun release(credential: Credential) {
        val dataset = IcloudAutofillService.datasetWithSecret(
            packageName = packageName,
            usernameIds = ids(AutofillExtras.USERNAME_IDS),
            passwordIds = ids(AutofillExtras.PASSWORD_IDS),
            credential = credential,
        )
        setResult(
            RESULT_OK,
            Intent().putExtra(AutofillManager.EXTRA_AUTHENTICATION_RESULT, dataset),
        )
        finish()
    }

    private fun ids(key: String): List<AutofillId> =
        intent.getParcelableArrayListExtra(key, AutofillId::class.java).orEmpty()

    companion object {
        private const val STATE_AUTH = "authenticated"
    }
}

@Composable
private fun Message(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun Picker(credentials: List<Credential>, onPick: (Credential) -> Unit) {
    LazyColumn(Modifier.fillMaxSize().padding(vertical = 8.dp)) {
        item {
            Text(
                stringResource(R.string.autofill_picker_subtitle),
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
                style = MaterialTheme.typography.titleMedium,
            )
        }
        items(credentials, key = { it.id }) { credential ->
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable { onPick(credential) }
                    .padding(horizontal = 20.dp, vertical = 14.dp),
            ) {
                Text(credential.title, style = MaterialTheme.typography.titleMedium)
                Text(credential.username, style = MaterialTheme.typography.bodyMedium)
                DomainMatch.host(credential.url)?.let { host ->
                    Text(host, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
