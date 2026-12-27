package com.example.scout.domain.extraction

/**
 * Minimal, dependency-free RFC 8259 JSON parser used for JSON-LD extraction.
 * Returns Map<String, Any?>, List<Any?>, String, Double, Boolean, or null.
 * Throws [IllegalArgumentException] on malformed JSON.
 */
internal object SimpleJsonParser {

    fun parse(input: String): Any? {
        val reader = Reader(input)
        val value = reader.readValue()
        reader.skipWhitespace()
        if (!reader.isAtEnd()) {
            throw IllegalArgumentException("Unexpected trailing content at index ${reader.index}")
        }
        return value
    }

    private class Reader(private val text: String, private val maxDepth: Int = 32) {
        var index: Int = 0
            private set

        fun isAtEnd(): Boolean = index >= text.length

        fun skipWhitespace() {
            while (index < text.length && text[index].isWhitespace()) index++
        }

        fun readValue(depth: Int = 0): Any? {
            if (depth > maxDepth) throw IllegalArgumentException("JSON nesting too deep")
            skipWhitespace()
            if (isAtEnd()) throw IllegalArgumentException("Unexpected end of JSON")
            return when (val ch = text[index]) {
                '{' -> readObject(depth + 1)
                '[' -> readArray(depth + 1)
                '"' -> readString()
                't' -> readLiteral("true", true)
                'f' -> readLiteral("false", false)
                'n' -> readLiteral("null", null)
                '-', in '0'..'9' -> readNumber()
                else -> throw IllegalArgumentException("Unexpected character '$ch' at index $index")
            }
        }

        private fun readObject(depth: Int): Map<String, Any?> {
            index++ // skip '{'
            val map = linkedMapOf<String, Any?>()
            skipWhitespace()
            if (peek() == '}') {
                index++
                return map
            }
            while (true) {
                skipWhitespace()
                if (peek() != '"') throw IllegalArgumentException("Expected string key at index $index")
                val key = readString()
                skipWhitespace()
                if (peek() != ':') throw IllegalArgumentException("Expected ':' at index $index")
                index++
                map[key] = readValue(depth)
                skipWhitespace()
                when (peek()) {
                    ',' -> index++
                    '}' -> {
                        index++
                        return map
                    }
                    else -> throw IllegalArgumentException("Expected ',' or '}' at index $index")
                }
            }
        }

        private fun readArray(depth: Int): List<Any?> {
            index++ // skip '['
            val list = mutableListOf<Any?>()
            skipWhitespace()
            if (peek() == ']') {
                index++
                return list
            }
            while (true) {
                list.add(readValue(depth))
                skipWhitespace()
                when (peek()) {
                    ',' -> index++
                    ']' -> {
                        index++
                        return list
                    }
                    else -> throw IllegalArgumentException("Expected ',' or ']' at index $index")
                }
            }
        }

        private fun readString(): String {
            index++ // skip opening '"'
            val out = StringBuilder()
            while (index < text.length) {
                val ch = text[index++]
                when (ch) {
                    '"' -> return out.toString()
                    '\\' -> {
                        if (index >= text.length) throw IllegalArgumentException("Unterminated escape")
                        when (val esc = text[index++]) {
                            '"', '\\', '/' -> out.append(esc)
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                if (index + 4 > text.length) throw IllegalArgumentException("Bad unicode escape")
                                val code = text.substring(index, index + 4).toInt(16)
                                out.append(code.toChar())
                                index += 4
                            }
                            else -> throw IllegalArgumentException("Invalid escape '\\$esc'")
                        }
                    }
                    else -> out.append(ch)
                }
            }
            throw IllegalArgumentException("Unterminated string literal")
        }

        private fun readNumber(): Double {
            val start = index
            if (peek() == '-') index++
            while (index < text.length && text[index].isDigit()) index++
            if (peek() == '.') {
                index++
                while (index < text.length && text[index].isDigit()) index++
            }
            if (peek() == 'e' || peek() == 'E') {
                index++
                if (peek() == '+' || peek() == '-') index++
                while (index < text.length && text[index].isDigit()) index++
            }
            return text.substring(start, index).toDoubleOrNull()
                ?: throw IllegalArgumentException("Invalid number at index $start")
        }

        private fun readLiteral(expected: String, value: Any?): Any? {
            if (!text.startsWith(expected, startIndex = index)) {
                throw IllegalArgumentException("Expected '$expected' at index $index")
            }
            index += expected.length
            return value
        }

        private fun peek(): Char? = if (index < text.length) text[index] else null
    }
}
