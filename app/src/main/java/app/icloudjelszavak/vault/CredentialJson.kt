package app.icloudjelszavak.vault

import app.icloudjelszavak.json.MinimalJson

object CredentialJson {
    fun encodeCredential(credential: Credential): ByteArray = encode(
        mapOf(
            "id" to credential.id,
            "accountSub" to credential.accountSub,
            "title" to credential.title,
            "username" to credential.username,
            "password" to credential.password,
            "url" to credential.url,
            "notes" to credential.notes,
            "source" to credential.source.name,
            "updatedAtEpochMs" to credential.updatedAtEpochMs.toString(),
        ),
    )

    fun decodeCredential(bytes: ByteArray): Credential {
        val values = decode(bytes)
        return Credential(
            id = values.required("id"),
            accountSub = values.required("accountSub"),
            title = values.required("title"),
            username = values.required("username"),
            password = values.required("password"),
            url = values["url"],
            notes = values["notes"],
            source = CredentialSource.valueOf(values.required("source")),
            updatedAtEpochMs = values.required("updatedAtEpochMs").toLong(),
        )
    }

    fun encodeSession(session: AppleSession): ByteArray = encode(
        mapOf(
            "subject" to session.subject,
            "email" to session.email,
        ),
    )

    fun decodeSession(bytes: ByteArray): AppleSession {
        val values = decode(bytes)
        return AppleSession(subject = values.required("subject"), email = values["email"])
    }

    private fun encode(values: Map<String, String?>): ByteArray {
        val json = buildString {
            append('{')
            values.entries.forEachIndexed { index, (key, value) ->
                if (index > 0) append(',')
                append('"').append(escape(key)).append('"').append(':')
                if (value == null) {
                    append("null")
                } else {
                    append('"').append(escape(value)).append('"')
                }
            }
            append('}')
        }
        return json.toByteArray(Charsets.UTF_8)
    }

    private fun decode(bytes: ByteArray): Map<String, String?> {
        val parsed = MinimalJson.parseObject(bytes.toString(Charsets.UTF_8))
        return parsed.mapValues { (_, value) ->
            when (value) {
                null -> null
                is String -> value
                else -> value.toString()
            }
        }
    }

    private fun Map<String, String?>.required(key: String): String =
        this[key] ?: throw IllegalArgumentException(key)

    private fun escape(value: String): String = buildString(value.length) {
        value.forEach { ch ->
            when (ch) {
                '\\' -> append("\\\\")
                '"' -> append("\\\"")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(ch)
            }
        }
    }
}
