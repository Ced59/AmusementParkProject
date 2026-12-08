package apf.mobile.infrastructure.contract.pack

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement

/** Reject ambiguous member names and excessive nesting before the normal JSON parser. */
internal object PackStrictJson {
    fun parse(bytes: ByteArray, limit: Int): JsonElement {
        require(bytes.isNotEmpty() && bytes.size <= limit) { "size" }
        val text = bytes.decodeToString(throwOnInvalidSequence = true)
        Scanner(text).check()
        return Json.parseToJsonElement(text)
    }

    private class Scanner(private val text: String) {
        private var position = 0

        fun check() {
            value(0)
            whitespace()
            require(position == text.length) { "trailing_data" }
        }

        private fun whitespace() {
            while (position < text.length && text[position] in " \t\r\n") position++
        }

        private fun consume(c: Char): Boolean {
            whitespace()
            if (position == text.length || text[position] != c) return false
            position++
            return true
        }

        private fun expect(c: Char) { require(consume(c)) { "json_syntax" } }

        private fun value(depth: Int) {
            require(depth <= 32) { "json_depth" }
            whitespace()
            require(position < text.length) { "json_syntax" }
            when (text[position]) {
                '{' -> {
                    position++
                    if (consume('}')) return
                    val names = mutableSetOf<String>()
                    do {
                        whitespace()
                        require(position < text.length && text[position] == '"') { "json_key" }
                        require(names.add(string())) { "duplicate_member" }
                        expect(':')
                        value(depth + 1)
                    } while (consume(','))
                    expect('}')
                }
                '[' -> {
                    position++
                    if (consume(']')) return
                    do { value(depth + 1) } while (consume(','))
                    expect(']')
                }
                '"' -> string()
                else -> {
                    val start = position
                    while (position < text.length && text[position] !in " \t\r\n,]}") position++
                    val literal = text.substring(start, position)
                    require(literal in setOf("true", "false", "null") || number.matches(literal)) { "json_literal" }
                }
            }
        }

        private fun string(): String {
            val start = position++
            while (position < text.length) {
                val c = text[position++]
                when (c) {
                    '"' -> return Json.decodeFromString<String>(text.substring(start, position))
                    '\\' -> {
                        require(position < text.length) { "json_escape" }
                        val escape = text[position++]
                        if (escape == 'u') {
                            require(position + 4 <= text.length &&
                                text.substring(position, position + 4).all { it in "0123456789abcdefABCDEF" }) { "json_escape" }
                            position += 4
                        } else require(escape in "\"\\/bfnrt") { "json_escape" }
                    }
                    else -> require(c >= ' ') { "json_control" }
                }
            }
            throw IllegalArgumentException("unterminated_string")
        }
    }

    private val number = Regex("-?(0|[1-9][0-9]*)(\\.[0-9]+)?([eE][+-]?[0-9]+)?")
}
