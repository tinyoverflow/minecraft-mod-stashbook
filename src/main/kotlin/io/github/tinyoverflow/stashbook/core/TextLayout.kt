package io.github.tinyoverflow.stashbook.core

private const val ELLIPSIS = "…"
private const val SCREEN_MARGIN = 16

/** Kürzt auf [maxWidth] und hängt bei Bedarf „…“ an. */
fun fitText(text: String, maxWidth: Int, width: (String) -> Int): String {
    if (width(text) <= maxWidth) return text
    var end = text.length
    while (end > 0) {
        end = text.offsetByCodePoints(end, -1)
        val candidate = text.substring(0, end).trimEnd() + ELLIPSIS
        if (width(candidate) <= maxWidth) return candidate
    }
    return ""
}

/** Bricht an Leerzeichen um. Was nicht in [maxLines] passt, wird mit „…“ gekürzt. */
fun wrapText(text: String, maxWidth: Int, width: (String) -> Int, maxLines: Int = 2): List<String> {
    val lines = mutableListOf<String>()
    var rest = text.trim()
    while (rest.isNotEmpty() && lines.size < maxLines - 1 && width(rest) > maxWidth) {
        var end = -1
        var space = rest.indexOf(' ')
        while (space >= 0 && width(rest.substring(0, space)) <= maxWidth) {
            end = space
            space = rest.indexOf(' ', space + 1)
        }
        if (end < 0) break
        lines += rest.substring(0, end)
        rest = rest.substring(end).trimStart()
    }
    if (rest.isNotEmpty()) lines += fitText(rest, maxWidth, width)
    return lines
}

/** Verkleinert das Buch, wenn es mit Rand nicht auf den Bildschirm passt, vergrößert es aber nie. */
fun bookScale(guiWidth: Int, guiHeight: Int, bookWidth: Int, bookHeight: Int): Float = minOf(
    1f,
    (guiWidth - SCREEN_MARGIN).toFloat() / bookWidth,
    (guiHeight - SCREEN_MARGIN).toFloat() / bookHeight,
)
