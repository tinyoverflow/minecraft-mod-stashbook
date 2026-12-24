package io.github.tinyoverflow.stashbook.core

/** [group] ist der Unterserver. Welten derselben Gruppe teilen sich die Endertruhe. [name] hat der Spieler vergeben. */
data class KnownWorld(val key: WorldKey, val group: String, val name: String? = null)

const val MAX_WORLD_NAME = 32

private const val UUID_PATTERN = "[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}"
private val RANDOM_ID = Regex("(?<![a-z0-9])(?:$UUID_PATTERN|(?=[a-f]*[0-9])[0-9a-f]{8,})(?![a-z0-9])")

/** Name einer Dimension ohne ihre zufällige Kennung, oder `null`, wenn sie keine hat. */
fun worldTemplate(dimension: String): String? =
    if (RANDOM_ID.containsMatchIn(dimension)) RANDOM_ID.replace(dimension, "*") else null
