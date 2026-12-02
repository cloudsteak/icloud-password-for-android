package app.icloudjelszavak.apple

import app.icloudjelszavak.json.MinimalJson
import java.math.BigInteger
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.util.Base64

data class AppleIdentity(
    val subject: String,
    val email: String?,
    val audience: String,
)

enum class TokenFailure {
    Malformed,
    UnsupportedAlgorithm,
    UnknownKey,
    BadSignature,
    BadIssuer,
    BadAudience,
    Expired,
    BadNonce,
    MissingSubject,
}

class TokenRejectedException(val failure: TokenFailure) : Exception()

data class RsaJwk(
    val kid: String,
    val modulus: BigInteger,
    val exponent: BigInteger,
)

object AppleJwksParser {
    fun parse(json: String): List<RsaJwk> {
        val root = MinimalJson.parseObject(json)
        val keys = root["keys"] as? List<*> ?: throw IllegalArgumentException("Hiányzó keys.")
        return keys.mapNotNull { item ->
            val key = item as? Map<*, *> ?: return@mapNotNull null
            val kty = key["kty"] as? String ?: return@mapNotNull null
            if (!kty.equals("RSA", ignoreCase = true)) return@mapNotNull null
            val kid = key["kid"] as? String ?: return@mapNotNull null
            val n = key["n"] as? String ?: return@mapNotNull null
            val e = key["e"] as? String ?: return@mapNotNull null
            RsaJwk(
                kid = kid,
                modulus = BigInteger(1, base64Url(n)),
                exponent = BigInteger(1, base64Url(e)),
            )
        }
    }
}

class AppleIdTokenVerifier(
    private val nowEpochSeconds: () -> Long = { System.currentTimeMillis() / 1000 },
) {
    fun verify(
        jwt: String,
        keys: List<RsaJwk>,
        expectedAudience: String,
        expectedNonce: String,
    ): AppleIdentity {
        val parts = jwt.split('.')
        if (parts.size != 3 || parts.any { it.isEmpty() }) {
            throw TokenRejectedException(TokenFailure.Malformed)
        }
        val header = parseObject(parts[0])
        val algorithm = header["alg"] as? String
        if (algorithm != "RS256") {
            throw TokenRejectedException(TokenFailure.UnsupportedAlgorithm)
        }
        val kid = header["kid"] as? String ?: throw TokenRejectedException(TokenFailure.UnknownKey)
        val jwk = keys.firstOrNull { it.kid == kid } ?: throw TokenRejectedException(TokenFailure.UnknownKey)
        if (!verifySignature(parts[0], parts[1], parts[2], jwk)) {
            throw TokenRejectedException(TokenFailure.BadSignature)
        }
        val claims = parseObject(parts[1])
        val issuer = claims["iss"] as? String
        if (issuer != "https://appleid.apple.com") {
            throw TokenRejectedException(TokenFailure.BadIssuer)
        }
        if (!audienceMatches(claims["aud"], expectedAudience)) {
            throw TokenRejectedException(TokenFailure.BadAudience)
        }
        val expires = (claims["exp"] as? Long) ?: throw TokenRejectedException(TokenFailure.Expired)
        if (expires + CLOCK_SKEW_SECONDS < nowEpochSeconds()) {
            throw TokenRejectedException(TokenFailure.Expired)
        }
        val nonce = claims["nonce"] as? String
        if (nonce != expectedNonce) {
            throw TokenRejectedException(TokenFailure.BadNonce)
        }
        val subject = claims["sub"] as? String
        if (subject.isNullOrBlank()) {
            throw TokenRejectedException(TokenFailure.MissingSubject)
        }
        val email = (claims["email"] as? String)?.takeIf { it.isNotBlank() }
        return AppleIdentity(subject = subject, email = email, audience = expectedAudience)
    }

    private fun parseObject(segment: String): Map<String, Any?> {
        val json = runCatching { String(base64Url(segment), Charsets.UTF_8) }.getOrElse {
            throw TokenRejectedException(TokenFailure.Malformed)
        }
        return runCatching { MinimalJson.parseObject(json) }.getOrElse {
            throw TokenRejectedException(TokenFailure.Malformed)
        }
    }

    private fun audienceMatches(audience: Any?, expected: String): Boolean = when (audience) {
        is String -> audience == expected
        is List<*> -> audience.contains(expected)
        else -> false
    }

    private fun verifySignature(header: String, payload: String, signature: String, jwk: RsaJwk): Boolean {
        return runCatching {
            val publicKey = KeyFactory.getInstance("RSA").generatePublic(
                RSAPublicKeySpec(jwk.modulus, jwk.exponent),
            )
            val verifier = Signature.getInstance("SHA256withRSA")
            verifier.initVerify(publicKey)
            verifier.update("$header.$payload".toByteArray(Charsets.US_ASCII))
            verifier.verify(base64Url(signature))
        }.getOrDefault(false)
    }

    private companion object {
        const val CLOCK_SKEW_SECONDS = 60L
    }
}

internal fun base64Url(value: String): ByteArray {
    val normalized = value.replace('-', '+').replace('_', '/')
    val padding = (4 - normalized.length % 4) % 4
    return Base64.getDecoder().decode(normalized + "=".repeat(padding))
}
