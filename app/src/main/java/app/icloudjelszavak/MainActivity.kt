package app.icloudjelszavak

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.icloudjelszavak.ui.AppRoot
import app.icloudjelszavak.ui.AppViewModel
import app.icloudjelszavak.ui.AppViewModelFactory
import app.icloudjelszavak.ui.UiRequest
import app.icloudjelszavak.ui.copySensitive
import app.icloudjelszavak.ui.theme.IcloudJelszavakTheme

class MainActivity : AppCompatActivity() {
    private var redirect by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        enableEdgeToEdge()
        acceptRedirect(intent)
        val factory = AppViewModelFactory(application as IcloudJelszavakApp)
        setContent {
            val model: AppViewModel = viewModel(factory = factory)
            val lifecycleOwner = LocalLifecycleOwner.current
            val redirectValue = redirect
            LaunchedEffect(redirectValue) {
                if (redirectValue != null) {
                    redirect = null
                    model.onRedirect(redirectValue)
                }
            }
            LaunchedEffect(lifecycleOwner) {
                lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    model.refreshAutofill()
                    model.requests.collect { request ->
                        when (request) {
                            is UiRequest.OpenUrl -> openApple(model, request.url)
                            UiRequest.Unlock -> promptUnlock(model)
                            UiRequest.ConfirmWipe -> promptWipe(model)
                        }
                    }
                }
            }
            DisposableEffect(lifecycleOwner, model) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_STOP) model.onBackground()
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
            IcloudJelszavakTheme {
                AppRoot(
                    viewModel = model,
                    onCopy = { value -> copySensitive(this, value) },
                    onEnableAutofill = ::requestAutofillService,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptRedirect(intent)
    }

    private fun acceptRedirect(intent: Intent?) {
        val uri = intent?.getStringExtra(EXTRA_REDIRECT) ?: return
        intent.removeExtra(EXTRA_REDIRECT)
        redirect = uri
    }

    private fun openApple(model: AppViewModel, url: String) {
        try {
            CustomTabsIntent.Builder()
                .setShowTitle(true)
                .setShareState(CustomTabsIntent.SHARE_STATE_OFF)
                .build()
                .launchUrl(this, Uri.parse(url))
        } catch (_: ActivityNotFoundException) {
            model.onBrowserMissing()
        }
    }

    private fun requestAutofillService() {
        val intent = Intent(Settings.ACTION_REQUEST_SET_AUTOFILL_SERVICE).apply {
            data = Uri.parse("package:$packageName")
        }
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    private fun promptUnlock(model: AppViewModel) {
        authenticate(
            onSuccess = model::onUnlocked,
            onUnavailable = model::onUnlockUnavailable,
            onError = {},
        )
    }

    private fun promptWipe(model: AppViewModel) {
        authenticate(
            onSuccess = model::onWipeConfirmed,
            onUnavailable = model::onWipeConfirmed,
            onError = {},
        )
    }

    private fun authenticate(
        onSuccess: () -> Unit,
        onUnavailable: () -> Unit,
        onError: () -> Unit,
    ) {
        val authenticators = BiometricManager.Authenticators.BIOMETRIC_STRONG or
            BiometricManager.Authenticators.DEVICE_CREDENTIAL
        if (BiometricManager.from(this).canAuthenticate(authenticators) != BiometricManager.BIOMETRIC_SUCCESS) {
            onUnavailable()
            return
        }
        val prompt = BiometricPrompt(
            this,
            mainExecutor,
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()

                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                    if (errorCode != BiometricPrompt.ERROR_USER_CANCELED &&
                        errorCode != BiometricPrompt.ERROR_NEGATIVE_BUTTON &&
                        errorCode != BiometricPrompt.ERROR_CANCELED
                    ) {
                        onError()
                    }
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

    companion object {
        const val EXTRA_REDIRECT = "app.icloudjelszavak.redirect"
    }
}

class AppleRedirectActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val target = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(MainActivity.EXTRA_REDIRECT, intent?.data?.toString())
        }
        startActivity(target)
        finish()
    }
}
