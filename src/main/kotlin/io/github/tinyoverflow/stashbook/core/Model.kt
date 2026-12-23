package io.github.tinyoverflow.stashbook.core

import java.time.Instant

/** Eine Welt eines Servers. Gleiche Dimension mit anderem Seed ist eine andere Welt. */
data class WorldKey(val server: String, val dimension: String, val seedHash: Long)

data class BlockPoint(val x: Int, val y: Int, val z: Int)

enum class StorageKind { CHEST, LARGE_CHEST, BARREL, SHULKER_BOX, ENDER_CHEST }

/** [id] ist die Registry-ID, [variant] unterscheidende Merkmale oder "". */
data class ItemKey(val id: String, val variant: String = "")

data class SlotEntry(val slot: Int, val item: ItemKey, val count: Int)

/** Inhalt eines Behälters beim letzten Öffnen. [pos] fehlt bei Endertruhen, [name] ohne sichtbaren Titel. */
data class StoredContainer(
    val id: String,
    val world: WorldKey,
    val pos: BlockPoint?,
    val kind: StorageKind,
    val name: String?,
    val size: Int,
    val slots: List<SlotEntry>,
    val lastSeen: Instant,
)
