package app.icloudjelszavak.vault

import android.content.Context
import app.icloudjelszavak.apple.SyncedCredential
import java.util.UUID
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class VaultRepository(
    context: Context,
    private val keys: KeystoreVaultKey,
) {
    private val appContext = context.applicationContext
    private val sessionFile = appContext.noBackupFilesDir.resolve("apple-session.bin")
    private val secretKey by lazy { keys.getOrCreate() }
    private val store by lazy { VaultStore(appContext) }

    fun observeCredentials(): Flow<List<Credential>> =
        store.observe().map { rows -> CredentialLogic.sorted(rows.mapNotNull(::decrypt)) }

    suspend fun credentialsForAutofill(): List<Credential> = decryptAll()

    suspend fun find(id: String): Credential? = decryptAll().firstOrNull { it.id == id }

    fun readSession(): AppleSession? {
        if (!sessionFile.exists()) return null
        return try {
            CredentialJson.decodeSession(
                GcmAead.decrypt(secretKey, sessionFile.readBytes(), KeystoreVaultKey.SESSION_AAD),
            )
        } catch (_: Exception) {
            null
        }
    }

    fun saveSession(session: AppleSession) {
        sessionFile.writeBytes(
            GcmAead.encrypt(
                secretKey,
                CredentialJson.encodeSession(session),
                KeystoreVaultKey.SESSION_AAD,
            ),
        )
    }

    fun clearSession() {
        sessionFile.delete()
    }

    suspend fun replaceIcloud(accountSub: String, incoming: List<SyncedCredential>) {
        val existing = decryptAll()
        store.deleteIds(CredentialLogic.icloudIdsToReplace(existing, accountSub))
        val now = System.currentTimeMillis()
        incoming.forEach { item ->
            upsert(
                Credential(
                    id = UUID.randomUUID().toString(),
                    accountSub = accountSub,
                    title = item.title.ifBlank { DomainMatch.host(item.url) ?: item.username },
                    username = item.username.trim(),
                    password = item.password,
                    url = item.url,
                    notes = item.notes,
                    source = CredentialSource.ICLOUD,
                    updatedAtEpochMs = now,
                ),
            )
        }
    }

    suspend fun saveFromAutofill(username: String, password: String, url: String?) {
        val trimmedUser = username.trim()
        if (trimmedUser.isEmpty() || password.isEmpty()) return
        val existing = decryptAll()
        val incoming = Credential(
            id = UUID.randomUUID().toString(),
            accountSub = CredentialLogic.LOCAL_ACCOUNT,
            title = DomainMatch.host(url) ?: trimmedUser,
            username = trimmedUser,
            password = password,
            url = url,
            notes = null,
            source = CredentialSource.DEVICE,
            updatedAtEpochMs = System.currentTimeMillis(),
        )
        upsert(CredentialLogic.mergeDeviceSave(existing, incoming))
    }

    suspend fun wipeCredentials() {
        store.deleteAll()
    }

    private fun upsert(credential: Credential) {
        store.upsert(
            StoredCredential(
                id = credential.id,
                payload = GcmAead.encrypt(
                    secretKey,
                    CredentialJson.encodeCredential(credential),
                    KeystoreVaultKey.CREDENTIAL_AAD,
                ),
                updatedAtEpochMs = credential.updatedAtEpochMs,
            ),
        )
    }

    private fun decryptAll(): List<Credential> =
        CredentialLogic.sorted(store.readAll().mapNotNull(::decrypt))

    private fun decrypt(row: StoredCredential): Credential? = try {
        CredentialJson.decodeCredential(
            GcmAead.decrypt(secretKey, row.payload, KeystoreVaultKey.CREDENTIAL_AAD),
        )
    } catch (_: Exception) {
        null
    }
}
