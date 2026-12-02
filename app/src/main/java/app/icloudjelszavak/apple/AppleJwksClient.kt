package app.icloudjelszavak.apple

import java.net.HttpURLConnection
import java.net.URI

class JwksFetchException : Exception()

/**
 * Downloads Apple's published Sign in with Apple signing keys.
 * Redirects are refused so the request cannot leave appleid.apple.com.
 */
class AppleJwksClient {
    fun fetch(): List<RsaJwk> {
        val connection = (URI(JWKS_URL).toURL().openConnection() as HttpURLConnection).apply {
            instanceFollowRedirects = false
            connectTimeout = 15_000
            readTimeout = 15_000
            requestMethod = "GET"
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "iCloudJelszavak/1.0")
        }
        try {
            if (connection.responseCode != HttpURLConnection.HTTP_OK) throw JwksFetchException()
            if (!connection.url.host.equals(HOST, ignoreCase = true)) throw JwksFetchException()
            val bytes = connection.inputStream.use { stream -> stream.readNBytes(MAX_BYTES + 1) }
            if (bytes.size > MAX_BYTES) throw JwksFetchException()
            return AppleJwksParser.parse(bytes.toString(Charsets.UTF_8))
        } catch (error: JwksFetchException) {
            throw error
        } catch (_: Exception) {
            throw JwksFetchException()
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val HOST = "appleid.apple.com"
        const val JWKS_URL = "https://appleid.apple.com/auth/keys"
        const val MAX_BYTES = 64 * 1024
    }
}
