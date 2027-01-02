package me.tinyoverflow.stashbook.core

import java.time.Instant

/** Eine Welt eines Servers. Gleiche Dimension mit anderem Seed ist eine andere Welt. */
data class WorldKey(val server: String, val dimension: String, val seedHash: Long)

data class BlockPoint(val x: Int, val y: Int, val z: Int)

enum class StorageKind { CHEST, LARGE_CHEST, BARREL, SHULKER_BOX, ENDER_CHEST }

/** [id] ist die Registry-ID, [variant] unterscheidende Merkmale oder "". */
data class ItemKey(val id: String, val variant: String = "")

/** Was der Spieler einem Behälter zugedacht hat, auch wenn gerade nichts davon darin liegt. */
sealed interface Label {
    /** [data] ist ein Beispiel, damit auch ein verzaubertes Buch noch seinen Namen hat. Gleich ist, was dasselbe Item meint. */
    class Single(val item: ItemKey, val data: StackData? = null) : Label {
        override fun equals(other: Any?) = other is Single && other.item == item
        override fun hashCode() = item.hashCode()
        override fun toString() = "Single($item)"
    }

    /** Eine Gruppe wie „alle Holztreppen“. Was dazugehört, weiß nur die Client-Schicht. [without] nennt Registry-IDs, die der Spieler ausgenommen hat. */
    data class Group(val id: String, val without: Set<String> = emptySet()) : Label {
        /** Schließt das Item aus oder nimmt es wieder auf. */
        fun toggle(item: String) = copy(without = if (item in without) without - item else without + item)
    }

    /** Ob beide dasselbe Item oder dieselbe Gruppe meinen, auch mit anderen Ausnahmen. */
    fun isSame(other: Label): Boolean = if (this is Group && other is Group) id == other.id else this == other
}

/** Jedes Etikett einmal, bei gleichen Gruppen gelten die Ausnahmen der ersten. */
internal fun List<Label>.merged(): List<Label> = filterIndexed { index, label -> take(index).none(label::isSame) }

/** Ein Ort in einer bestimmten Welt. */
data class Place(val world: WorldKey, val pos: BlockPoint)

/** Das vollständige Item der Client-Schicht. Der Kern reicht es nur durch. */
interface StackData

data class ItemCount(val item: ItemKey, val count: Int)

/** [contents] ist der Inhalt einer einzelnen Verpackung (Shulker-Kiste, Bündel), auch verschachtelt. */
data class SlotEntry(
    val slot: Int,
    val item: ItemKey,
    val count: Int,
    val contents: List<ItemCount> = emptyList(),
    val data: StackData? = null,
) {
    fun packed(item: ItemKey): Long = contents.sumOf { if (it.item == item) it.count.toLong() else 0L } * count
}

/**
 * Inhalt eines Behälters beim letzten Öffnen, [name] fehlt ohne sichtbaren Titel.
 * [places] sind bei großen Truhen beide Hälften, bei Endertruhen alle bekannten Orte, auch keiner.
 * [group] ist der Unterserver, zu dem die Endertruhe gehört.
 * [labels] bleiben beim erneuten Erfassen erhalten.
 */
data class StoredContainer(
    val id: String,
    val server: String,
    val group: String,
    val places: List<Place>,
    val kind: StorageKind,
    val name: String?,
    val size: Int,
    val slots: List<SlotEntry>,
    val lastSeen: Instant,
    val labels: List<Label> = emptyList(),
)
