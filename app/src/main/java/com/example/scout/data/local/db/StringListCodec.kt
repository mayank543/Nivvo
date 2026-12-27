package com.example.scout.data.local.db

/**
 * Lossless, dependency-free codec for storing List<String> values inside a single TEXT column.
 *
 * Uses ASCII Unit Separator (U+001F) with backslash escaping so commas, quotes, pipes,
 * newlines, and Unicode characters round-trip safely.
 */
object StringListCodec {
    private const val ESCAPE = '\\'
    private const val SEPARATOR = '\u001F'

    fun encode(values: List<String>): String {
        if (values.isEmpty()) return ""
        return values.joinToString(separator = SEPARATOR.toString()) { item ->
            buildString(item.length) {
                for (ch in item) {
                    if (ch == ESCAPE || ch == SEPARATOR) {
                        append(ESCAPE)
                    }
                    append(ch)
                }
            }
        }
    }

    fun decode(encoded: String): List<String> {
        if (encoded.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var escaping = false

        for (ch in encoded) {
            if (escaping) {
                current.append(ch)
                escaping = false
            } else if (ch == ESCAPE) {
                escaping = true
            } else if (ch == SEPARATOR) {
                result.add(current.toString())
                current.setLength(0)
            } else {
                current.append(ch)
            }
        }
        result.add(current.toString())
        return result
    }
}
