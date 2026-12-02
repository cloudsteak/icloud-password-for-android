package app.icloudjelszavak.apple

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Official Sign in with Apple authorize request for a non-Apple platform.
 * Identity only: no password scope exists, and none is requested.
 */
data class AppleAuthConfig(
    val servicesId: String,
    val redirectUri: String,
) {
    val launchBlocker: SignInLaunchBlocker?
        get() {
            if (servicesId.isBlank() || redirectUri.isBlank()) {
                return SignInLaunchBlocker.MissingDeveloperRegistration
            }
            val uri = runCatching { URI(redirectUri) }.getOrNull()
                ?: return SignInLaunchBlocker.RedirectNotPublicHttps
            if (!uri.scheme.equals("https", ignoreCase = true)) {
                return SignInLaunchBlocker.RedirectNotHttps
            }
            if (!uri.rawFragment.isNullOrEmpty()) {
                return SignInLaunchBlocker.RedirectNotPublicHttps
            }
            val host = uri.host?.lowercase() ?: return SignInLaunchBlocker.RedirectNotPublicHttps
            val localhost = host == "localhost" || host.endsWith(".localhost")
            val ip = host.all { it.isDigit() || it == '.' || it == ':' }
            if (host.isBlank() || localhost || ip) {
                return SignInLaunchBlocker.RedirectNotPublicHttps
            }
            return null
        }

    val canOpenApplePage: Boolean
        get() = launchBlocker == null

    companion object {
        fun fromBuildConfig(servicesId: String, redirectUri: String) = AppleAuthConfig(
            servicesId = servicesId.trim(),
            redirectUri = redirectUri.trim(),
        )
    }
}

enum class SignInLaunchBlocker {
    MissingDeveloperRegistration,
    RedirectNotHttps,
    RedirectNotPublicHttps,
}

object AppleAuthorizeUrl {
    const val AUTHORIZE_ENDPOINT = "https://appleid.apple.com/auth/authorize"

    fun build(config: AppleAuthConfig, state: String, nonce: String): String {
        require(config.canOpenApplePage) { "Az Apple oldal csak teljes konfigurációval nyitható meg." }
        require(state.isNotBlank() && !state.contains('&') && !state.contains(' '))
        require(nonce.isNotBlank())
        val query = listOf(
            "client_id" to config.servicesId,
            "redirect_uri" to config.redirectUri,
            "response_type" to "code id_token",
            "response_mode" to "fragment",
            "state" to state,
            "nonce" to nonce,
        ).joinToString("&") { (key, value) ->
            "${encode(key)}=${encode(value)}"
        }
        return "$AUTHORIZE_ENDPOINT?$query"
    }

    private fun encode(value: String): String = URLEncoder.encode(value, StandardCharsets.UTF_8)
}

data class AppleRedirect(
    val state: String?,
    val code: String?,
    val idToken: String?,
    val error: String?,
)

object AppleRedirectParser {
    fun parse(uri: String?): AppleRedirect? {
        if (uri.isNullOrBlank()) return null
        val parsed = runCatching { URI(uri) }.getOrNull() ?: return null
        val params = linkedMapOf<String, String>()
        absorb(parsed.rawQuery, params)
        absorb(parsed.rawFragment, params)
        if (params.isEmpty()) return null
        return AppleRedirect(
            state = params["state"],
            code = params["code"],
            idToken = params["id_token"],
            error = params["error"],
        )
    }

    private fun absorb(raw: String?, into: MutableMap<String, String>) {
        if (raw.isNullOrBlank()) return
        raw.split('&').forEach { part ->
            if (part.isEmpty()) return@forEach
            val divider = part.indexOf('=')
            val key = urlDecode(if (divider >= 0) part.substring(0, divider) else part)
            val value = urlDecode(if (divider >= 0) part.substring(divider + 1) else "")
            if (key.isNotEmpty()) into.putIfAbsent(key, value)
        }
    }

    private fun urlDecode(value: String): String =
        URLDecoder.decode(value, StandardCharsets.UTF_8)
}
