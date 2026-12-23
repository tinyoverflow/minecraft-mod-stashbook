package io.github.tinyoverflow.stashbook.core

private val FORMAT_CODE = Regex("§.", RegexOption.DOT_MATCHES_ALL)
private val WHITESPACE = Regex("\\s+")

private val INVISIBLE = setOf(
    Character.PRIVATE_USE,
    Character.CONTROL,
    Character.FORMAT,
    Character.UNASSIGNED,
    Character.SURROGATE,
).map { it.toInt() }.toSet()

/**
 * Entfernt alles, was Server-Packs durch Bitmaps ersetzen können, sowie Formatierung.
 * `null` heißt: nichts Sichtbares übrig, der Aufrufer zeigt den Blocknamen.
 */
fun cleanName(raw: String): String? {
    val visible = StringBuilder()
    FORMAT_CODE.replace(raw, "").codePoints().forEach { point ->
        when {
            Character.isWhitespace(point) -> visible.append(' ')
            Character.getType(point) !in INVISIBLE -> visible.appendCodePoint(point)
        }
    }
    return WHITESPACE.replace(visible, " ").trim().ifEmpty { null }
}
