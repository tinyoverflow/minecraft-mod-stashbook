package io.github.tinyoverflow.stashbook.core

import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ItemTotal(val item: ItemKey, val count: Long)

/** [distance] ist nur in der aktuellen Welt bekannt. */
data class Hit(val container: StoredContainer, val count: Long, val distance: Int?)

sealed interface HitGroup {
    val hits: List<Hit>

    data class Current(val world: WorldKey, override val hits: List<Hit>) : HitGroup
    data class Everywhere(override val hits: List<Hit>) : HitGroup
    data class Other(val world: WorldKey, override val hits: List<Hit>) : HitGroup
}

/** Gesamtbestand eines Servers, größte Menge zuerst. */
fun totals(containers: List<StoredContainer>, server: String): List<ItemTotal> {
    val counts = HashMap<ItemKey, Long>()
    for (container in containers) {
        if (container.world.server != server) continue
        for (entry in container.slots) counts.merge(entry.item, entry.count.toLong(), Long::plus)
    }
    return counts.map { (item, count) -> ItemTotal(item, count) }
        .sortedWith(compareByDescending<ItemTotal> { it.count }.thenBy { it.item.id }.thenBy { it.item.variant })
}

fun List<ItemTotal>.matching(query: String, nameOf: (ItemKey) -> String): List<ItemTotal> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return this
    return filter { needle in nameOf(it.item).lowercase() || needle in it.item.id.lowercase() }
}

/** Fundorte: aktuelle Welt nach Entfernung, dann Endertruhen, dann andere Welten desselben Servers nach Menge. */
fun locate(containers: List<StoredContainer>, item: ItemKey, current: WorldKey, player: BlockPoint): List<HitGroup> {
    val hits = containers.filter { it.world.server == current.server }.mapNotNull { container ->
        val count = container.slots.sumOf { if (it.item == item) it.count.toLong() else 0L }
        val distance = container.pos?.takeIf { container.world == current }?.distanceTo(player)
        if (count > 0) Hit(container, count, distance) else null
    }
    val (ender, placed) = hits.partition { it.container.kind == StorageKind.ENDER_CHEST }
    val byWorld = placed.groupBy { it.container.world }
    val byCount = compareByDescending<Hit> { it.count }

    return buildList {
        byWorld[current]?.let { found -> add(HitGroup.Current(current, found.sortedBy { it.distance ?: Int.MAX_VALUE })) }
        if (ender.isNotEmpty()) add(HitGroup.Everywhere(ender.sortedWith(byCount)))
        byWorld.filterKeys { it != current }
            .map { (world, found) -> HitGroup.Other(world, found.sortedWith(byCount)) }
            .sortedByDescending { group -> group.hits.sumOf { it.count } }
            .forEach(::add)
    }
}

private fun BlockPoint.distanceTo(other: BlockPoint): Int {
    val dx = (x - other.x).toDouble()
    val dy = (y - other.y).toDouble()
    val dz = (z - other.z).toDouble()
    return sqrt(dx * dx + dy * dy + dz * dz).roundToInt()
}
