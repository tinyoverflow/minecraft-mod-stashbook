package me.tinyoverflow.stashbook.core

import kotlin.math.roundToInt
import kotlin.math.sqrt

data class ItemTotal(val item: ItemKey, val count: Long)

/** Items einer Gruppe in der Reihenfolge der Ausgangsliste, [count] ist ihre Menge zusammen. */
data class ItemGroup<K>(val key: K, val items: List<ItemTotal>) {
    val count: Long = items.sumOf { it.count }
}

/** Gruppen nach Menge, die größte zuerst. */
fun <K> List<ItemTotal>.groupedBy(key: (ItemKey) -> K): List<ItemGroup<K>> =
    groupBy { key(it.item) }.map { (group, items) -> ItemGroup(group, items) }.sortedByDescending { it.count }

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

/** Zu jedem Item die Entfernung zum nächsten Behälter in dieser Welt, auch wenn es dort verpackt ist. */
fun distances(containers: List<StoredContainer>, current: WorldKey, player: BlockPoint): Map<ItemKey, Int> {
    val nearest = HashMap<ItemKey, Int>()
    for (container in containers) {
        val distance = container.places.filter { it.world == current }.minOfOrNull { it.pos.distanceTo(player) } ?: continue
        for (entry in container.slots) {
            nearest.merge(entry.item, distance, ::minOf)
            for (inner in entry.contents) nearest.merge(inner.item, distance, ::minOf)
        }
    }
    return nearest
}

/** Fundorte: aktuelle Welt nach Entfernung, dann Endertruhen ohne Ort, dann andere Welten desselben Servers nach Menge. */
fun locate(containers: List<StoredContainer>, item: ItemKey, current: WorldKey, player: BlockPoint): List<HitGroup> =
    locate(containers, current, player) { it == item }

/** Wie oben für alles, was [wanted] erfüllt, zum Beispiel ein Item mit beliebigen Merkmalen. */
fun locate(containers: List<StoredContainer>, current: WorldKey, player: BlockPoint, wanted: (ItemKey) -> Boolean): List<HitGroup> {
    val hits = containers.filter { it.server == current.server }.mapNotNull { hit(it, wanted, current, player) }
    return grouped(hits, current, compareByDescending { it.count }) { found -> found.sumOf { it.count } }
}

private fun grouped(hits: List<Hit>, current: WorldKey, order: Comparator<Hit>, weight: (List<Hit>) -> Long): List<HitGroup> {
    val (here, elsewhere) = hits.partition { it.distance != null }
    val (everywhere, away) = elsewhere.partition { it.place == null }

    return buildList {
        if (here.isNotEmpty()) add(HitGroup.Current(current, here.sortedBy { it.distance }))
        if (everywhere.isNotEmpty()) add(HitGroup.Everywhere(everywhere.sortedWith(order)))
        away.groupBy { it.place!!.world }
            .map { (world, found) -> HitGroup.Other(world, found.sortedWith(order)) }
            .sortedByDescending { weight(it.hits) }
            .forEach(::add)
    }
}

/** Alle passenden Behälter wie bei [locate] gruppiert. [Hit.count] zählt die belegten Plätze. */
fun overview(containers: List<StoredContainer>, current: WorldKey, player: BlockPoint, matches: (StoredContainer) -> Boolean): List<HitGroup> {
    val hits = containers.filter { it.server == current.server && matches(it) }.map { hit(it, it.slots.size.toLong(), false, current, player) }
    return grouped(hits, current, compareByDescending { it.container.lastSeen }) { it.size.toLong() }
}

/** [hits] sind die Behälter dieser Welt, zu denen der Spieler gehen muss. [missing] ist nach der Item-ID, was es dort nicht gibt. */
data class Errand(val hits: List<Hit>, val missing: Map<String, Long>)

/** Sucht zu jeder Item-ID so viele Behälter, bis die Menge reicht. Einer, der ohnehin auf dem Weg liegt, geht vor, dann der nächste. */
fun errand(containers: List<StoredContainer>, wanted: Map<String, Long>, current: WorldKey, player: BlockPoint): Errand {
    val chosen = LinkedHashMap<String, Hit>()
    val missing = LinkedHashMap<String, Long>()
    for ((id, amount) in wanted) {
        var left = amount
        val here = locate(containers, current, player) { it.id == id }.filterIsInstance<HitGroup.Current>().flatMap { it.hits }
        for (hit in here.sortedBy { it.container.id !in chosen }) {
            if (left <= 0) break
            left -= hit.count
            chosen.putIfAbsent(hit.container.id, hit)
        }
        if (left > 0) missing[id] = left
    }
    return Errand(chosen.values.sortedBy { it.distance }, missing)
}

private fun hit(container: StoredContainer, wanted: (ItemKey) -> Boolean, current: WorldKey, player: BlockPoint): Hit? {
    val loose = container.slots.sumOf { if (wanted(it.item)) it.count.toLong() else 0L }
    val packed = container.slots.sumOf { slot -> slot.contents.sumOf { if (wanted(it.item)) it.count.toLong() else 0L } * slot.count }
    if (loose + packed == 0L) return null
    return hit(container, loose + packed, packed = loose == 0L, current, player)
}

internal fun hit(container: StoredContainer, count: Long, packed: Boolean, current: WorldKey, player: BlockPoint): Hit {
    val nearest = container.places.filter { it.world == current }.minByOrNull { it.pos.distanceTo(player) }
    val place = nearest ?: container.places.firstOrNull().takeIf { container.kind != StorageKind.ENDER_CHEST }
    return Hit(container, count, place, nearest?.pos?.distanceTo(player), packed)
}

fun BlockPoint.distanceTo(other: BlockPoint): Int {
    val dx = (x - other.x).toDouble()
    val dy = (y - other.y).toDouble()
    val dz = (z - other.z).toDouble()
    return sqrt(dx * dx + dy * dy + dz * dz).roundToInt()
}
