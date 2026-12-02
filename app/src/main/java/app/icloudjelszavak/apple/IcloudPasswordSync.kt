package app.icloudjelszavak.apple

/**
 * Reads the signed-in user's own iCloud passwords.
 *
 * Sign in with Apple yields an identity token whose only scopes are name and email.
 * Apple does not publish a Keychain or Passwords scope, an Android SDK, or a REST API
 * that returns the user's iCloud Keychain to a third-party app. The private sync
 * protocol is intentionally not implemented here.
 */
class IcloudPasswordSync {
    fun fetch(identity: AppleIdentity): PasswordSyncResult {
        require(identity.subject.isNotBlank())
        return PasswordSyncResult.Blocked(PasswordSyncBlocker.NoPublicKeychainApi)
    }
}

sealed class PasswordSyncResult {
    data class Blocked(val blocker: PasswordSyncBlocker) : PasswordSyncResult()

    data class Synced(val credentials: List<SyncedCredential>) : PasswordSyncResult()
}

enum class PasswordSyncBlocker {
    NoPublicKeychainApi,
}

data class SyncedCredential(
    val title: String,
    val username: String,
    val password: String,
    val url: String?,
    val notes: String?,
)
