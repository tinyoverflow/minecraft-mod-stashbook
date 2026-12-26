package me.tinyoverflow.stashbook.core

/** Wohin ein Item gehört. [Hit.count] zählt hier nur lose Items, verpackte machen einen Behälter nicht zum Lager dafür. */
sealed interface SortTarget {
    data class Near(val hit: Hit) : SortTarget

    /** Alle Behälter in Reichweite mit Platz, auch solche mit Resten. Die größte Menge steht vorn. */
    data class Many(val hits: List<Hit>) : SortTarget {
        /** Anteil an der größten Menge, größer als 0 und höchstens 1. */
        fun share(hit: Hit): Float = hit.count.toFloat() / hits.first().count
    }

    /** In dieser Welt, aber außer Reichweite. */
    data class Far(val hit: Hit) : SortTarget

    /** In einer anderen Welt oder in einer Endertruhe, von der hier keine bekannt ist. */
    data class Away(val hit: Hit) : SortTarget

    data object Full : SortTarget
    data object None : SortTarget
}

/** Ein Behälter mit weniger als diesem Teil der größten Menge enthält nur Reste. */
private const val SHARE = 4

/** Der nächste Behälter mit Platz, der wirklich ein Lager für das Item ist. [range] in Blöcken, `null` ist unbegrenzt. Mit [all] stattdessen alle in Reichweite. */
fun storageFor(
    containers: List<StoredContainer>, item: ItemKey, stackSize: Int, current: WorldKey, player: BlockPoint, range: Int?, all: Boolean = false,
): SortTarget {
    val hits = containers.filter { it.server == current.server }.mapNotNull { container ->
        val loose = container.slots.sumOf { if (it.item == item) it.count.toLong() else 0L }
        if (loose == 0L) null else hit(container, loose, packed = false, current, player)
    }
    if (hits.isEmpty()) return SortTarget.None

    val (here, away) = hits.partition { it.distance != null }
    val (near, far) = here.filter { it.container.hasRoom(item, stackSize) }.partition { range == null || it.distance!! <= range }
    if (all && near.isNotEmpty()) return SortTarget.Many(near.sortedWith(compareByDescending<Hit> { it.count }.thenBy { it.distance }))
    near.nearestStorage()?.let { return SortTarget.Near(it) }
    far.nearestStorage()?.let { return SortTarget.Far(it) }
    if (here.isNotEmpty()) return SortTarget.Full
    return away.filter { it.container.hasRoom(item, stackSize) }.maxByOrNull { it.count }?.let(SortTarget::Away) ?: SortTarget.Full
}

/**
 * Zu jedem gesuchten Item alle Behälter in Reichweite mit Platz, die wirklich ein Lager dafür sind. Items ohne Lager fehlen.
 * [wanted] nennt zu jedem Item seine Stapelgröße.
 */
fun storagesFor(containers: List<StoredContainer>, wanted: Map<ItemKey, Int>, current: WorldKey, player: BlockPoint, range: Int?): Map<ItemKey, List<Hit>> {
    if (wanted.isEmpty()) return emptyMap()
    val found = HashMap<ItemKey, MutableList<Hit>>()
    for (container in containers) {
        if (container.server != current.server || container.places.none { it.world == current && (range == null || it.pos.distanceTo(player) <= range) }) continue
        val loose = HashMap<ItemKey, Long>()
        for (entry in container.slots) if (entry.item in wanted) loose.merge(entry.item, entry.count.toLong(), Long::plus)
        for ((item, count) in loose) {
            if (container.hasRoom(item, wanted.getValue(item))) found.getOrPut(item, ::ArrayList) += hit(container, count, packed = false, current, player)
        }
    }
    return found.mapValues { (_, hits) -> hits.storages() }
}

/** Ohne die Behälter, in denen nur Reste liegen. */
private fun List<Hit>.storages(): List<Hit> {
    val most = maxOfOrNull { it.count } ?: return emptyList()
    return filter { it.count * SHARE >= most }
}

private fun List<Hit>.nearestStorage(): Hit? = storages().minByOrNull { it.distance!! }

private fun StoredContainer.hasRoom(item: ItemKey, stackSize: Int): Boolean =
    slots.size < size || slots.any { it.item == item && it.count < stackSize }
