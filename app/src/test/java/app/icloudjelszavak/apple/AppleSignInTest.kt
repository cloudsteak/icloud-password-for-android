package app.icloudjelszavak.apple

import app.icloudjelszavak.json.MinimalJson
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AppleSignInTest {
    @Test
    fun authorizeUrlStaysOnAppleIdentityEndpoint() {
        val url = AppleAuthorizeUrl.build(
            AppleAuthConfig("com.example.service", "https://example.com/callback"),
            state = "state-1",
            nonce = "nonce-1",
        )
        assertTrue(url.startsWith("https://appleid.apple.com/auth/authorize?"))
        assertTrue(url.contains("response_type=code+id_token"))
        assertTrue(url.contains("response_mode=fragment"))
        assertFalse(url.contains("scope="))
        assertFalse(url.contains("password"))
        assertFalse(url.contains("client_secret"))
        assertEquals("appleid.apple.com", java.net.URI(url).host)
    }

    @Test
    fun incompleteConfigCannotOpenApple() {
        assertEquals(
            SignInLaunchBlocker.MissingDeveloperRegistration,
            AppleAuthConfig("", "").launchBlocker,
        )
        assertFalse(AppleAuthConfig("id", "http://example.com/cb").canOpenApplePage)
        assertFalse(AppleAuthConfig("id", "https://localhost/cb").canOpenApplePage)
        assertFalse(AppleAuthConfig("id", "https://127.0.0.1/cb").canOpenApplePage)
        assertTrue(AppleAuthConfig("id", "https://example.com/cb").canOpenApplePage)
    }

    @Test
    fun redirectParserReadsQueryAndFragment() {
        val parsed = AppleRedirectParser.parse(
            "icloudjelszavak://apple-callback?state=abc#id_token=token-1&code=code-1",
        )
        assertEquals("abc", parsed?.state)
        assertEquals("token-1", parsed?.idToken)
        assertEquals("code-1", parsed?.code)
        assertNull(AppleRedirectParser.parse("icloudjelszavak://apple-callback"))
    }

    @Test
    fun verifierAcceptsMatchingRs256Token() {
        val keys = identityKeys()
        val verifier = AppleIdTokenVerifier(nowEpochSeconds = { 1_700_000_000 })
        val jwt = signedJwt(
            keys,
            """{"alg":"RS256","kid":"kid-1","typ":"JWT"}""",
            """{"iss":"https://appleid.apple.com","sub":"user-1","aud":"service.id","nonce":"n-1","exp":1700000100,"email":"a@icloud.com"}""",
        )
        val identity = verifier.verify(jwt, listOf(keys.jwk), "service.id", "n-1")
        assertEquals("user-1", identity.subject)
        assertEquals("a@icloud.com", identity.email)
    }

    @Test
    fun verifierRejectsNoneAlgorithmWrongAudienceExpiredNonceAndTamper() {
        val keys = identityKeys()
        val verifier = AppleIdTokenVerifier(nowEpochSeconds = { 1_700_000_000 })
        val header = """{"alg":"RS256","kid":"kid-1"}"""
        val good = """{"iss":"https://appleid.apple.com","sub":"user-1","aud":"service.id","nonce":"n-1","exp":1700000100}"""
        assertFailure(TokenFailure.UnsupportedAlgorithm) {
            verifier.verify(signedJwt(keys, """{"alg":"none","kid":"kid-1"}""", good), listOf(keys.jwk), "service.id", "n-1")
        }
        assertFailure(TokenFailure.BadAudience) {
            verifier.verify(signedJwt(keys, header, good), listOf(keys.jwk), "other", "n-1")
        }
        assertFailure(TokenFailure.BadNonce) {
            verifier.verify(signedJwt(keys, header, good), listOf(keys.jwk), "service.id", "other")
        }
        assertFailure(TokenFailure.Expired) {
            verifier.verify(
                signedJwt(keys, header, """{"iss":"https://appleid.apple.com","sub":"user-1","aud":"service.id","nonce":"n-1","exp":1699990000}"""),
                listOf(keys.jwk),
                "service.id",
                "n-1",
            )
        }
        val jwt = signedJwt(keys, header, good)
        val parts = jwt.split('.')
        val flipped = if (parts[2][0] == 'A') 'B' else 'A'
        val tampered = "${parts[0]}.${parts[1]}.$flipped${parts[2].substring(1)}"
        assertFailure(TokenFailure.BadSignature) {
            verifier.verify(tampered, listOf(keys.jwk), "service.id", "n-1")
        }
    }

    @Test
    fun passwordFetchIsBlockedWithoutCallingAPrivateApi() {
        val result = IcloudPasswordSync().fetch(
            AppleIdentity(subject = "user-1", email = null, audience = "service.id"),
        )
        assertTrue(result is PasswordSyncResult.Blocked)
        assertEquals(PasswordSyncBlocker.NoPublicKeychainApi, (result as PasswordSyncResult.Blocked).blocker)
    }

    @Test
    fun jwksParserReadsRsaKey() {
        val keys = identityKeys()
        val n = Base64.getUrlEncoder().withoutPadding().encodeToString(keys.publicKey.modulus.toByteArray().dropWhile { it == 0.toByte() }.toByteArray())
        val e = Base64.getUrlEncoder().withoutPadding().encodeToString(keys.publicKey.publicExponent.toByteArray().dropWhile { it == 0.toByte() }.toByteArray())
        val parsed = AppleJwksParser.parse("""{"keys":[{"kty":"RSA","kid":"kid-1","n":"$n","e":"$e","alg":"RS256"}]}""")
        assertEquals(keys.jwk.modulus, parsed.single().modulus)
        assertEquals("kid-1", parsed.single().kid)
    }

    @Test
    fun minimalJsonReadsObjects() {
        val parsed = MinimalJson.parseObject("""{"a":"b","n":2,"ok":true,"z":null}""")
        assertEquals("b", parsed["a"])
        assertEquals(2L, parsed["n"])
        assertEquals(true, parsed["ok"])
        assertNull(parsed["z"])
    }

    private fun assertFailure(expected: TokenFailure, block: () -> Unit) {
        try {
            block()
        } catch (error: TokenRejectedException) {
            assertEquals(expected, error.failure)
            return
        }
        throw AssertionError("Várt elutasítás: $expected")
    }

    private fun signedJwt(keys: IdentityKeys, headerJson: String, payloadJson: String): String {
        val header = b64(headerJson.toByteArray())
        val payload = b64(payloadJson.toByteArray())
        val signer = Signature.getInstance("SHA256withRSA")
        signer.initSign(keys.privateKey)
        signer.update("$header.$payload".toByteArray(Charsets.US_ASCII))
        return "$header.$payload.${b64(signer.sign())}"
    }

    private fun b64(bytes: ByteArray): String = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    private fun identityKeys(): IdentityKeys {
        val generator = KeyPairGenerator.getInstance("RSA")
        generator.initialize(2048)
        val pair = generator.generateKeyPair()
        val publicKey = pair.public as RSAPublicKey
        return IdentityKeys(
            privateKey = pair.private,
            publicKey = publicKey,
            jwk = RsaJwk("kid-1", publicKey.modulus, publicKey.publicExponent),
        )
    }

    private data class IdentityKeys(
        val privateKey: java.security.PrivateKey,
        val publicKey: RSAPublicKey,
        val jwk: RsaJwk,
    )
}
