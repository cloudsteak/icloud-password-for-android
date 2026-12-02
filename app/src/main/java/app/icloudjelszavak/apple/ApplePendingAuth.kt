package app.icloudjelszavak.apple

import android.content.Context
import java.security.SecureRandom
import java.util.Base64

data class PendingAppleAuth(val state: String, val nonce: String)

class ApplePendingAuth(context: Context) {
    private val file = context.noBackupFilesDir.resolve("apple-auth-pending.txt")
    private val random = SecureRandom()

    fun begin(): PendingAppleAuth {
        val pending = PendingAppleAuth(token(), token())
        val expiresAt = System.currentTimeMillis() + TTL_MS
        file.writeText("${pending.state}\n${pending.nonce}\n$expiresAt")
        return pending
    }

    fun consume(state: String?): PendingAppleAuth? {
        val pending = read()
        file.delete()
        if (pending == null || state.isNullOrBlank() || pending.state != state) return null
        return PendingAppleAuth(state = pending.state, nonce = pending.nonce)
    }

    fun clear() {
        file.delete()
    }

    private fun read(): Stored? {
        if (!file.exists()) return null
        val lines = runCatching { file.readText() }.getOrNull()?.split('\n') ?: return null
        if (lines.size < 3) return null
        val expiresAt = lines[2].toLongOrNull() ?: return null
        if (expiresAt < System.currentTimeMillis()) return null
        if (lines[0].isBlank() || lines[1].isBlank()) return null
        return Stored(lines[0], lines[1])
    }

    private fun token(): String {
        val bytes = ByteArray(16)
        random.nextBytes(bytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    private data class Stored(val state: String, val nonce: String)

    private companion object {
        const val TTL_MS = 10 * 60 * 1000L
    }
}
