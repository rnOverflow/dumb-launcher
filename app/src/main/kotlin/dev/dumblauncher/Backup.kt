package dev.dumblauncher

private const val HEADER = "dumb-launcher backup 1"

/** Everything the app has saved, as text: one "type, name, value" line for each. Kept simple, so it stays readable. */
fun encodeBackup(saved: Map<String, *>): String = saved.toSortedMap().mapNotNull { (key, value) ->
    val (type, text) = when (value) {
        is String -> "text" to escape(value)
        is Boolean -> "yesno" to "$value"
        is Int -> "int" to "$value"
        is Long -> "long" to "$value"
        is Set<*> -> "set" to value.map { escape("$it") }.sorted().joinToString("\t")
        else -> return@mapNotNull null
    }
    "$type\t${escape(key)}\t$text"
}.joinToString("\n", "$HEADER\n")

/** Null if any part of [text] is not a backup, so a damaged file never replaces good data. */
fun decodeBackup(text: String): Map<String, Any>? {
    val lines = text.removePrefix("\uFEFF").replace("\r\n", "\n").trimEnd('\n').split("\n")
    if (lines.size < 2 || lines[0] != HEADER) return null
    return lines.drop(1).associate { line ->
        val parts = line.split("\t", limit = 3)
        if (parts.size < 3) return null
        val (type, key, value) = parts
        unescape(key) to when (type) {
            "text" -> unescape(value)
            "yesno" -> value.toBooleanStrictOrNull() ?: return null
            "int" -> value.toIntOrNull() ?: return null
            "long" -> value.toLongOrNull() ?: return null
            "set" -> if (value.isEmpty()) emptySet() else value.split("\t").map(::unescape).toSet()
            else -> return null
        }
    }
}

private fun escape(text: String) =
    text.replace("\\", "\\\\").replace("\n", "\\n").replace("\t", "\\t").replace("\r", "\\r")

private fun unescape(text: String) = Regex("\\\\(.)").replace(text) {
    when (it.groupValues[1]) {
        "n" -> "\n"
        "t" -> "\t"
        "r" -> "\r"
        else -> it.groupValues[1]
    }
}
