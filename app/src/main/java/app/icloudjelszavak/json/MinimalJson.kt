package app.icloudjelszavak.json

/**
 * Small JSON reader for Apple identity tokens and the public JWKS document.
 * The app does not take a JSON dependency on top of the platform.
 */
object MinimalJson {
    fun parseObject(text: String): Map<String, Any?> {
        val parser = Parser(text)
        val value = parser.parseValue()
        parser.skipWhitespace()
        if (!parser.end()) {
            throw IllegalArgumentException("A JSON objektum után még van szöveg.")
        }
        return value as? Map<String, Any?>
            ?: throw IllegalArgumentException("A gyökér nem objektum.")
    }

    private class Parser(private val text: String) {
        private var index = 0

        fun end(): Boolean = index >= text.length

        fun parseValue(): Any? {
            skipWhitespace()
            if (end()) throw IllegalArgumentException("Hiányzó JSON érték.")
            return when (val ch = text[index]) {
                '{' -> parseObject()
                '[' -> parseArray()
                '"' -> parseString()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (ch == '-' || ch.isDigit()) parseNumber() else error("Váratlan karakter: $ch")
            }
        }

        fun skipWhitespace() {
            while (!end() && text[index].isWhitespace()) index++
        }

        private fun parseObject(): Map<String, Any?> {
            expect('{')
            val map = linkedMapOf<String, Any?>()
            skipWhitespace()
            if (peek('}')) {
                index++
                return map
            }
            while (true) {
                skipWhitespace()
                val key = parseString()
                skipWhitespace()
                expect(':')
                val value = parseValue()
                map[key] = value
                skipWhitespace()
                when {
                    peek(',') -> index++
                    peek('}') -> {
                        index++
                        return map
                    }
                    else -> error("Hiányzó vessző vagy objektumzáró.")
                }
            }
        }

        private fun parseArray(): List<Any?> {
            expect('[')
            val list = mutableListOf<Any?>()
            skipWhitespace()
            if (peek(']')) {
                index++
                return list
            }
            while (true) {
                list += parseValue()
                skipWhitespace()
                when {
                    peek(',') -> index++
                    peek(']') -> {
                        index++
                        return list
                    }
                    else -> error("Hiányzó vessző vagy tömbzáró.")
                }
            }
        }

        private fun parseString(): String {
            expect('"')
            val out = StringBuilder()
            while (!end()) {
                val ch = text[index++]
                when (ch) {
                    '"' -> return out.toString()
                    '\\' -> {
                        if (end()) error("Csonka escape.")
                        when (val escaped = text[index++]) {
                            '"', '\\', '/' -> out.append(escaped)
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (index + 4 > text.length) error("Csonka unicode escape.")
                                val hex = text.substring(index, index + 4)
                                out.append(hex.toInt(16).toChar())
                                index += 4
                            }
                            else -> error("Ismeretlen escape.")
                        }
                    }
                    else -> out.append(ch)
                }
            }
            error("Lezáratlan sztring.")
        }

        private fun parseNumber(): Long {
            val start = index
            if (peek('-')) index++
            if (end() || !text[index].isDigit()) error("Hibás szám.")
            if (text[index] == '0') {
                index++
            } else {
                while (!end() && text[index].isDigit()) index++
            }
            if (!end() && (text[index] == '.' || text[index] == 'e' || text[index] == 'E')) {
                error("Csak egész számot fogadunk el.")
            }
            return text.substring(start, index).toLong()
        }

        private fun literal(token: String, value: Any?): Any? {
            if (!text.startsWith(token, index)) error("Hibás literál.")
            index += token.length
            return value
        }

        private fun expect(ch: Char) {
            if (end() || text[index] != ch) error("Várt karakter: $ch")
            index++
        }

        private fun peek(ch: Char): Boolean = !end() && text[index] == ch

        private fun error(message: String): Nothing = throw IllegalArgumentException(message)
    }
}
