package app.icloudjelszavak.autofill

enum class InputRole {
    USERNAME,
    PASSWORD,
    OTHER,
}

object FieldClassifier {
    fun role(hints: Collection<String>, inputType: Int, signal: String?): InputRole {
        val blob = buildString {
            hints.forEach { hint ->
                append(hint.lowercase())
                append(' ')
            }
            if (!signal.isNullOrBlank()) append(signal.lowercase())
        }
        if (containsPassword(blob) || passwordInputType(inputType)) return InputRole.PASSWORD
        if (containsUsername(blob)) return InputRole.USERNAME
        return InputRole.OTHER
    }

    private fun containsPassword(blob: String): Boolean =
        PASSWORD_MARKERS.any { blob.contains(it) }

    private fun containsUsername(blob: String): Boolean =
        USERNAME_MARKERS.any { blob.contains(it) }

    private fun passwordInputType(inputType: Int): Boolean {
        val clazz = inputType and CLASS_MASK
        val variation = inputType and VARIATION_MASK
        return when (clazz) {
            CLASS_TEXT -> variation == VARIATION_PASSWORD ||
                variation == VARIATION_VISIBLE_PASSWORD ||
                variation == VARIATION_WEB_PASSWORD
            CLASS_NUMBER -> variation == NUMBER_VARIATION_PASSWORD
            else -> false
        }
    }

    private const val CLASS_MASK = 0xF
    private const val VARIATION_MASK = 0xFF0
    private const val CLASS_TEXT = 0x1
    private const val CLASS_NUMBER = 0x2
    private const val VARIATION_PASSWORD = 0x80
    private const val VARIATION_VISIBLE_PASSWORD = 0x90
    private const val VARIATION_WEB_PASSWORD = 0xE0
    private const val NUMBER_VARIATION_PASSWORD = 0x10

    private val PASSWORD_MARKERS = listOf("password", "current-password", "new-password")
    private val USERNAME_MARKERS = listOf("username", "email", "e-mail", "user-name")
}

data class IndexedInput(
    val role: InputRole,
    val isEdit: Boolean,
    val text: String?,
)

data class FieldSelection(
    val usernameIndexes: List<Int>,
    val passwordIndexes: List<Int>,
)

object LoginFieldSelection {
    fun select(inputs: List<IndexedInput>): FieldSelection {
        val passwords = inputs.indices.filter { inputs[it].role == InputRole.PASSWORD }
        val hintedUsers = inputs.indices.filter { inputs[it].role == InputRole.USERNAME }
        val usernames = if (hintedUsers.isEmpty() && passwords.isNotEmpty()) {
            val otherEdits = inputs.indices.filter { inputs[it].isEdit && inputs[it].role == InputRole.OTHER }
            if (otherEdits.size == 1) otherEdits else emptyList()
        } else {
            hintedUsers
        }
        return FieldSelection(usernames, passwords)
    }
}

data class SaveDraft(
    val username: String,
    val password: String,
    val url: String?,
)

object SaveSelection {
    fun choose(usernameValues: List<String?>, passwordValues: List<String?>, url: String?): SaveDraft? {
        val username = usernameValues.firstOrNull { !it.isNullOrBlank() }?.trim() ?: return null
        val passwords = passwordValues.mapNotNull { value -> value?.takeIf { it.isNotEmpty() } }.distinct()
        if (passwords.size != 1) return null
        return SaveDraft(username = username, password = passwords.single(), url = url?.takeIf { it.isNotBlank() })
    }
}
