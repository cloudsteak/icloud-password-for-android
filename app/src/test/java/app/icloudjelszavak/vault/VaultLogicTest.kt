package app.icloudjelszavak.vault

import app.icloudjelszavak.autofill.FieldClassifier
import app.icloudjelszavak.autofill.IndexedInput
import app.icloudjelszavak.autofill.InputRole
import app.icloudjelszavak.autofill.LoginFieldSelection
import app.icloudjelszavak.autofill.SaveSelection
import java.security.SecureRandom
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class VaultLogicTest {
    @Test
    fun domainMatchIgnoresWwwAndRejectsLookalikes() {
        assertTrue(DomainMatch.matches("https://www.example.com/login", "login.example.com"))
        assertTrue(DomainMatch.matches("example.com", "example.com"))
        assertFalse(DomainMatch.matches("https://payments.example.com", "example.com"))
        assertFalse(DomainMatch.matches("https://example.com", "example.com.evil.test"))
        assertFalse(DomainMatch.matches("https://example.com", "notexample.com"))
        assertFalse(DomainMatch.matches("https://example.com", null))
        assertEquals("example.com", DomainMatch.host("https://www.example.com/path"))
    }

    @Test
    fun mergeKeepsExistingIdForTheSameAccount() {
        val existing = sample(id = "kept", username = "ada", url = "https://example.com")
        val incoming = sample(id = "new", username = "Ada", url = "login.example.com", password = "uj")
        val merged = CredentialLogic.mergeDeviceSave(listOf(existing), incoming)
        assertEquals("kept", merged.id)
        assertEquals("uj", merged.password)
        assertEquals(CredentialSource.ICLOUD, merged.source)
    }

    @Test
    fun searchDoesNotUseThePassword() {
        val credential = sample(id = "1", username = "ada", url = "https://example.com", password = "titkos-szo")
        assertTrue(CredentialLogic.matchesQuery(credential, "ada"))
        assertTrue(CredentialLogic.matchesQuery(credential, "example"))
        assertFalse(CredentialLogic.matchesQuery(credential, "titkos"))
    }

    @Test
    fun icloudReplacementOnlyRemovesThatAccount() {
        val ids = CredentialLogic.icloudIdsToReplace(
            listOf(
                sample(id = "a", username = "a", url = null, source = CredentialSource.ICLOUD, account = "sub-1"),
                sample(id = "b", username = "b", url = null, source = CredentialSource.DEVICE, account = "sub-1"),
                sample(id = "c", username = "c", url = null, source = CredentialSource.ICLOUD, account = "sub-2"),
            ),
            "sub-1",
        )
        assertEquals(listOf("a"), ids)
    }

    @Test
    fun credentialJsonRoundTripKeepsSecretAndToStringDoesNot() {
        val credential = sample(id = "1", username = "a\"b", url = null, password = "sor\nvége")
        val decoded = CredentialJson.decodeCredential(CredentialJson.encodeCredential(credential))
        assertEquals(credential, decoded)
        assertFalse(credential.toString().contains("sor"))
        val session = CredentialJson.decodeSession(CredentialJson.encodeSession(AppleSession("sub", null)))
        assertEquals("sub", session.subject)
        assertNull(session.email)
    }

    @Test
    fun gcmRoundTripAndTamper() {
        val key = aesKey()
        val aad = "credential-v1".toByteArray()
        val encrypted = GcmAead.encrypt(key, "jelszo".toByteArray(), aad)
        assertEquals("jelszo", GcmAead.decrypt(key, encrypted, aad).toString(Charsets.UTF_8))
        encrypted[encrypted.lastIndex] = encrypted[encrypted.lastIndex].inc()
        assertTrue(runCatching { GcmAead.decrypt(key, encrypted, aad) }.isFailure)
    }

    @Test
    fun fieldRolesAndSaveSelection() {
        assertEquals(InputRole.PASSWORD, FieldClassifier.role(listOf("password"), 0, null))
        assertEquals(InputRole.PASSWORD, FieldClassifier.role(emptyList(), 0x1 or 0xE0, null))
        assertEquals(InputRole.USERNAME, FieldClassifier.role(emptyList(), 0, "username email"))
        val selected = LoginFieldSelection.select(
            listOf(
                IndexedInput(InputRole.OTHER, isEdit = true, text = "ada"),
                IndexedInput(InputRole.PASSWORD, isEdit = true, text = "secret"),
            ),
        )
        assertEquals(listOf(0), selected.usernameIndexes)
        val saved = SaveSelection.choose(listOf("ada"), listOf("secret", "secret"), "example.com")
        assertEquals("secret", saved?.password)
        assertNull(SaveSelection.choose(listOf("ada"), listOf("one", "two"), null))
    }

    private fun aesKey(): SecretKey = KeyGenerator.getInstance("AES").apply { init(256, SecureRandom()) }.generateKey()

    private fun sample(
        id: String,
        username: String,
        url: String?,
        password: String = "secret",
        source: CredentialSource = CredentialSource.ICLOUD,
        account: String = "sub",
    ) = Credential(
        id = id,
        accountSub = account,
        title = "Cím",
        username = username,
        password = password,
        url = url,
        notes = null,
        source = source,
        updatedAtEpochMs = 1L,
    )
}
