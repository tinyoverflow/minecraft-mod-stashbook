package me.tinyoverflow.stashbook.core

/** Sagt, wie genau eine Gruppe ein Item trifft: 0 gehört nicht dazu, „alle Holztreppen“ liegt über „alle Treppen“. */
fun interface Groups {
    fun rank(item: ItemKey, group: String): Int

    companion object {
        val NONE = Groups { _, _ -> 0 }
    }
}

/** Wohin ein Item gehört. [Hit.count] zählt hier nur lose Items, verpackte machen einen Behälter nicht zum Lager dafür. */
sealed interface SortTarget {
    data class Near(val hit: Hit) : SortTarget

    /**
     * Alle Behälter in Reichweite mit Platz, auch solche mit Resten. Die größte Menge steht vorn.
     * [labelled] tragen das genaueste Etikett für das Item und stehen noch davor.
     */
    data class Many(val hits: List<Hit>, val labelled: Set<String> = emptySet()) : SortTarget {
        private val most = hits.maxOf { it.count }.coerceAtLeast(1)

        /** Anteil an der größten Menge, größer als 0 und höchstens 1. Neben einem passenden Etikett ist der Rest höchstens halb so gut. */
        fun share(hit: Hit): Float = when {
            hit.container.id in labelled -> 1f
            labelled.isEmpty() -> hit.count.toFloat() / most
            else -> hit.count.coerceAtLeast(1).toFloat() / most / 2
        }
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

/** Ein Etikett genau für dieses Item geht jeder Gruppe vor. */
private const val EXACT = Int.MAX_VALUE

private fun StoredContainer.rank(item: ItemKey, groups: Groups): Int = labels.maxOfOrNull {
    when (it) {
        is Label.Single -> if (it.item == item) EXACT else 0
        is Label.Group -> if (item.id in it.without) 0 else groups.rank(item, it.id)
    }
} ?: 0

/** Aus einer Gruppe gestrichen und von keinem anderen Etikett gemeint. Dann zählt auch nicht, dass schon etwas davon darin liegt. */
private fun StoredContainer.excludes(item: ItemKey, groups: Groups): Boolean =
    labels.any { it is Label.Group && item.id in it.without && groups.rank(item, it.id) > 0 } && rank(item, groups) == 0

/** Nur was das genaueste Etikett trägt. Ohne Etikett zählt der Inhalt, und Reste fallen weg. */
private fun List<Hit>.best(item: ItemKey, groups: Groups): List<Hit> {
    val rank = maxOfOrNull { it.container.rank(item, groups) } ?: return emptyList()
    return if (rank > 0) filter { it.container.rank(item, groups) == rank } else storages()
}

/** Der nächste Behälter mit Platz, der das beste Etikett für das Item trägt oder wirklich ein Lager dafür ist. [range] in Blöcken, `null` ist unbegrenzt. Mit [all] stattdessen alle in Reichweite. */
fun storageFor(
    containers: List<StoredContainer>, item: ItemKey, stackSize: Int, current: WorldKey, player: BlockPoint, range: Int?, all: Boolean = false,
    groups: Groups = Groups.NONE,
): SortTarget {
    val hits = containers.filter { it.server == current.server }.mapNotNull { container ->
        val loose = container.slots.sumOf { if (it.item == item) it.count.toLong() else 0L }
        if (loose == 0L && container.rank(item, groups) == 0 || container.excludes(item, groups)) null else hit(container, loose, packed = false, current, player)
    }
    if (hits.isEmpty()) return SortTarget.None

    val (here, away) = hits.partition { it.distance != null }
    val (near, far) = here.filter { it.container.hasRoom(item, stackSize) }.partition { range == null || it.distance!! <= range }
    if (all && near.isNotEmpty()) {
        val best = near.best(item, groups).filter { it.container.rank(item, groups) > 0 }.mapTo(HashSet()) { it.container.id }
        return SortTarget.Many(near.sortedWith(compareByDescending<Hit> { it.container.id in best }.thenByDescending { it.count }.thenBy { it.distance }), best)
    }
    near.best(item, groups).minByOrNull { it.distance!! }?.let { return SortTarget.Near(it) }
    far.best(item, groups).minByOrNull { it.distance!! }?.let { return SortTarget.Far(it) }
    if (here.isNotEmpty()) return SortTarget.Full
    return away.filter { it.container.hasRoom(item, stackSize) }.best(item, groups).maxByOrNull { it.count }?.let(SortTarget::Away) ?: SortTarget.Full
}

/**
 * Zu jedem gesuchten Item alle Behälter in Reichweite mit Platz, die das beste Etikett dafür tragen oder wirklich ein Lager dafür sind. Items ohne Lager fehlen.
 * [wanted] nennt zu jedem Item seine Stapelgröße.
 */
fun storagesFor(
    containers: List<StoredContainer>, wanted: Map<ItemKey, Int>, current: WorldKey, player: BlockPoint, range: Int?, groups: Groups = Groups.NONE,
): Map<ItemKey, List<Hit>> {
    if (wanted.isEmpty()) return emptyMap()
    val found = HashMap<ItemKey, MutableList<Hit>>()
    for (container in containers) {
        if (container.server != current.server || container.places.none { it.world == current && (range == null || it.pos.distanceTo(player) <= range) }) continue
        val loose = HashMap<ItemKey, Long>()
        for (entry in container.slots) if (entry.item in wanted) loose.merge(entry.item, entry.count.toLong(), Long::plus)
        if (container.labels.isNotEmpty()) for (item in wanted.keys) if (container.rank(item, groups) > 0) loose.putIfAbsent(item, 0)
        for ((item, count) in loose) {
            if (container.excludes(item, groups)) continue
            if (container.hasRoom(item, wanted.getValue(item))) found.getOrPut(item, ::ArrayList) += hit(container, count, packed = false, current, player)
        }
    }
    return found.mapValues { (item, hits) -> hits.best(item, groups) }
}

/** Ohne die Behälter, in denen nur Reste liegen. */
private fun List<Hit>.storages(): List<Hit> {
    val most = maxOfOrNull { it.count } ?: return emptyList()
    return filter { it.count * SHARE >= most }
}

private fun StoredContainer.hasRoom(item: ItemKey, stackSize: Int): Boolean =
    slots.size < size || slots.any { it.item == item && it.count < stackSize }
