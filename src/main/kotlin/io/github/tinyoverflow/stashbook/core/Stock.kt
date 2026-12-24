package io.github.tinyoverflow.stashbook.core

import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ItemTotal(val item: ItemKey, val count: Long)

/**
 * [distance] ist nur in der aktuellen Welt bekannt, [place] fehlt bei Endertruhen ohne Ort in dieser Welt.
 * [packed] heißt, dass das Item nur in Shulker-Kisten oder Bündeln liegt.
 */
data class Hit(val container: StoredContainer, val count: Long, val place: Place?, val distance: Int?, val packed: Boolean)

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
        if (container.server != server) continue
        for (entry in container.slots) {
            counts.merge(entry.item, entry.count.toLong(), Long::plus)
            for (inner in entry.contents) counts.merge(inner.item, inner.count.toLong() * entry.count, Long::plus)
        }
    }
    return counts.map { (item, count) -> ItemTotal(item, count) }
        .sortedWith(compareByDescending<ItemTotal> { it.count }.thenBy { it.item.id }.thenBy { it.item.variant })
}

fun List<ItemTotal>.matching(query: String, nameOf: (ItemKey) -> String): List<ItemTotal> {
    val needle = query.trim().lowercase()
    if (needle.isEmpty()) return this
    return filter { needle in nameOf(it.item).lowercase() || needle in it.item.id.lowercase() }
}

/** Fundorte: aktuelle Welt nach Entfernung, dann Endertruhen ohne Ort, dann andere Welten desselben Servers nach Menge. */
fun locate(containers: List<StoredContainer>, item: ItemKey, current: WorldKey, player: BlockPoint): List<HitGroup> {
    val hits = containers.filter { it.server == current.server }.mapNotNull { hit(it, item, current, player) }
    val (here, elsewhere) = hits.partition { it.distance != null }
    val (everywhere, away) = elsewhere.partition { it.place == null }
    val byCount = compareByDescending<Hit> { it.count }

    return buildList {
        if (here.isNotEmpty()) add(HitGroup.Current(current, here.sortedBy { it.distance }))
        if (everywhere.isNotEmpty()) add(HitGroup.Everywhere(everywhere.sortedWith(byCount)))
        away.groupBy { it.place!!.world }
            .map { (world, found) -> HitGroup.Other(world, found.sortedWith(byCount)) }
            .sortedByDescending { group -> group.hits.sumOf { it.count } }
            .forEach(::add)
    }
}

private fun hit(container: StoredContainer, item: ItemKey, current: WorldKey, player: BlockPoint): Hit? {
    val loose = container.slots.sumOf { if (it.item == item) it.count.toLong() else 0L }
    val packed = container.slots.sumOf { it.packed(item) }
    if (loose + packed == 0L) return null
    val nearest = container.places.filter { it.world == current }.minByOrNull { it.pos.distanceTo(player) }
    val place = nearest ?: container.places.firstOrNull().takeIf { container.kind != StorageKind.ENDER_CHEST }
    return Hit(container, loose + packed, place, nearest?.pos?.distanceTo(player), packed = loose == 0L)
}

private fun BlockPoint.distanceTo(other: BlockPoint): Int {
    val dx = (x - other.x).toDouble()
    val dy = (y - other.y).toDouble()
    val dz = (z - other.z).toDouble()
    return sqrt(dx * dx + dy * dy + dz * dz).roundToInt()
}
