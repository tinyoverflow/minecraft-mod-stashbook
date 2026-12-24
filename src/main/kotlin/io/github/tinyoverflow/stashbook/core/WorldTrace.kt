package io.github.tinyoverflow.stashbook.core

import java.time.Instant

enum class Arrival { LOGIN, RESPAWN }

/** Was der Server beim Betreten einer Welt über sie verrät. Dient nur der Diagnose. */
data class WorldTrace(
    val time: Instant,
    val arrival: Arrival,
    val key: WorldKey,
    val dimensionType: String,
    val levels: List<String>,
    val brand: String?,
    val note: String?,
) {
    fun toLine(): String = listOf(
        time.toString(),
        arrival.name,
        key.server,
        key.dimension,
        "%016x".format(key.seedHash),
        dimensionType,
        levels.joinToString(","),
        brand ?: "-",
        note ?: "-",
    ).joinToString("\t") { field -> field.map { if (it == '\t' || it == '\n' || it == '\r') ' ' else it }.joinToString("") }
}
