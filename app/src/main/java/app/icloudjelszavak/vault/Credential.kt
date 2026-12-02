package app.icloudjelszavak.vault

enum class CredentialSource {
    ICLOUD,
    DEVICE,
}

data class AppleSession(
    val subject: String,
    val email: String?,
)

data class Credential(
    val id: String,
    val accountSub: String,
    val title: String,
    val username: String,
    val password: String,
    val url: String?,
    val notes: String?,
    val source: CredentialSource,
    val updatedAtEpochMs: Long,
) {
    override fun toString(): String = "Credential(id=$id, source=$source)"
}

object CredentialLogic {
    const val LOCAL_ACCOUNT = "local"

    fun matchesQuery(credential: Credential, query: String): Boolean {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return true
        return credential.title.lowercase().contains(needle) ||
            credential.username.lowercase().contains(needle) ||
            (credential.url?.lowercase()?.contains(needle) == true) ||
            (DomainMatch.host(credential.url)?.contains(needle) == true)
    }

    fun sorted(credentials: List<Credential>): List<Credential> =
        credentials.sortedBy { it.title.lowercase() }

    fun mergeDeviceSave(existing: List<Credential>, incoming: Credential): Credential {
        val match = existing.firstOrNull {
            it.username.equals(incoming.username, ignoreCase = true) &&
                DomainMatch.sameSite(it.url, incoming.url)
        } ?: return incoming
        return incoming.copy(
            id = match.id,
            accountSub = match.accountSub,
            source = match.source,
            notes = incoming.notes ?: match.notes,
        )
    }

    fun icloudIdsToReplace(existing: List<Credential>, accountSub: String): List<String> =
        existing.filter { it.source == CredentialSource.ICLOUD && it.accountSub == accountSub }
            .map { it.id }
}
