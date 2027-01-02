package me.tinyoverflow.stashbook.core

import java.time.Instant
import java.util.UUID

/** Ein gerade geöffneter Behälter. [otherHalf] ist die zweite Hälfte einer großen Truhe. */
data class Capture(
    val place: Place,
    val otherHalf: BlockPoint?,
    val kind: StorageKind,
    val name: String?,
    val size: Int,
    val slots: List<SlotEntry>,
    val at: Instant,
) {
    val places: List<Place> get() = listOfNotNull(place, otherHalf?.let { Place(place.world, it) })
}

/** Alles, was über einen Server gespeichert wird. Ausgenommen heißt: Automatik erfasst es nicht wieder. */
data class StashState(
    val server: String,
    val containers: List<StoredContainer> = emptyList(),
    val worlds: List<KnownWorld> = emptyList(),
    val excluded: Set<Place> = emptySet(),
    val excludedEnder: Set<String> = emptySet(),
)

/** Index eines Servers. Entscheidet, was erfasst, zusammengeführt und vergessen wird. */
class Stash(initial: StashState) {
    private val server = initial.server
    private val containers = LinkedHashMap<String, StoredContainer>()
    private val byPlace = HashMap<Place, String>()
    private val groups = LinkedHashMap<WorldKey, String>()
    private val excluded = LinkedHashSet(initial.excluded)
    private val excludedEnder = LinkedHashSet(initial.excludedEnder)
    private val names = HashMap<WorldKey, String>()
    private var currentGroup: String? = null

    /** Die Welt, in der der Spieler gerade ist. */
    var world: WorldKey? = null
        private set

    /** Welten seit dem letzten LOGIN. Nur dabei schickt der Server seine Weltenliste, sie ist also älter als diese Besuche. */
    private val visited = HashSet<WorldKey>()

    init {
        for (known in initial.worlds) {
            groups[known.key] = known.group
            known.name?.let { names[known.key] = it }
        }
        initial.containers.forEach(::put)
    }

    val state: StashState
        get() = StashState(
            server, containers.values.toList(), groups.map { (key, group) -> KnownWorld(key, group, names[key]) },
            excluded.toSet(), excludedEnder.toSet(),
        )

    fun get(id: String): StoredContainer? = containers[id]

    fun find(place: Place, kind: StorageKind): StoredContainer? =
        if (kind == StorageKind.ENDER_CHEST) groups[place.world]?.let(::enderChest) else byPlace[place]?.let(containers::get)

    fun isExcluded(place: Place, kind: StorageKind): Boolean =
        if (kind == StorageKind.ENDER_CHEST) groups[place.world] in excludedEnder else place in excluded

    /** Nimmt den Behälter auf oder aktualisiert ihn. */
    fun track(capture: Capture) {
        if (capture.kind == StorageKind.ENDER_CHEST) excludedEnder -= groupOf(capture.place.world)
        else excluded -= capture.places.toSet()
        store(capture)
    }

    /** Aktualisiert einen schon erfassten Behälter, sonst `false`. */
    fun update(capture: Capture): Boolean {
        if (capture.places.none { find(it, capture.kind) != null }) return false
        store(capture)
        return true
    }

    fun label(id: String, labels: List<Label>) {
        val container = containers[id] ?: return
        containers[id] = container.copy(labels = labels.merged())
    }

    fun untrack(id: String) {
        val container = containers[id] ?: return
        drop(container)
        if (container.kind == StorageKind.ENDER_CHEST) excludedEnder += container.group else excluded += container.places
    }

    /** Am Ort steht kein Behälter mehr. Endertruhen verlieren nur den Ort. Gibt zurück, was damit ganz verschwunden ist. */
    fun removePlace(place: Place): List<StoredContainer> {
        excluded -= place
        return containers.values.toList().filter { leave(it, listOf(place)) }
    }

    /** `true`, wenn der Behälter damit ganz verschwunden ist. */
    private fun leave(container: StoredContainer, places: List<Place>): Boolean {
        val left = container.copy(places = container.places - places.toSet())
        if (left.places.size == container.places.size) return false
        val gone = left.places.isEmpty() && left.kind != StorageKind.ENDER_CHEST
        if (gone) drop(container) else replace(container, left)
        return gone
    }

    /** Orte der Welt, an denen ein Behälter stehen sollte. Der Wert sagt, ob dort eine Endertruhe erwartet wird. */
    fun placesIn(world: WorldKey): Map<Place, Boolean> = buildMap {
        for (place in excluded) if (place.world == world) put(place, false)
        for (container in containers.values) for (place in container.places) {
            if (place.world == world) put(place, container.kind == StorageKind.ENDER_CHEST)
        }
    }

    /** Zahl der erfassten Behälter an diesen Orten. */
    fun countAt(places: Set<Place>): Int = containers.values.count { container -> container.places.any { it in places } }

    /** Behälter dieser Welt. Endertruhen gehören zum ganzen Unterserver und zählen nicht. */
    fun countIn(world: WorldKey): Int =
        containers.values.count { it.kind != StorageKind.ENDER_CHEST && it.places.any { place -> place.world == world } }

    fun worldName(world: WorldKey): String? = names[world]

    /** Ohne sichtbare Zeichen gilt wieder der Vorschlagsname. */
    fun rename(world: WorldKey, name: String) {
        groupOf(world)
        val clean = cleanName(name)?.take(MAX_WORLD_NAME)
        if (clean == null) names -= world else names[world] = clean
    }

    /**
     * Löscht alles aus der Welt außer Endertruhen. Die Welt selbst bleibt bekannt: Sonst gälte sie bei der Rückkehr
     * als neu und könnte Nachbarwelten ablösen, und ihre Endertruhe gehörte nicht mehr dazu.
     */
    fun deleteWorld(world: WorldKey) {
        empty(world)
        names -= world
    }

    /** Löscht alles. Nur die aktuelle Welt bleibt bekannt. */
    fun clear() {
        containers.clear()
        byPlace.clear()
        excluded.clear()
        excludedEnder.clear()
        names.clear()
        groups.keys.retainAll { it == world }
    }

    /**
     * Der Spieler hat [world] betreten. [levels] ist die Weltenliste des Servers.
     * Löscht abgelaufene Vorgänger der Welt und gibt sie zurück.
     */
    fun arrive(world: WorldKey, arrival: Arrival, levels: List<String>): List<WorldKey> {
        this.world = world
        if (arrival == Arrival.LOGIN) visited.clear()
        visited += world
        val isNew = world !in groups
        val previous = currentGroup.takeIf { arrival == Arrival.RESPAWN }
        if (previous != null) {
            val known = groups[world]
            if (known == null) groups[world] = previous else merge(known, previous)
        }
        currentGroup = groupOf(world)
        // Nur eine nie gesehene Welt kann eine alte ablösen, sonst träfe es Nachbarinseln.
        val expired = if (isNew) predecessors(world, levels) else emptyList()
        for (old in expired) {
            merge(groups.getValue(old), groupOf(world))
            names.remove(old)?.let { names.putIfAbsent(world, it) }
            forget(old)
        }
        currentGroup = groupOf(world)
        return expired
    }

    private fun predecessors(world: WorldKey, levels: List<String>): List<WorldKey> {
        val template = worldTemplate(world.dimension) ?: return emptyList()
        // Fehlt schon die betretene Welt, ist die Liste unvollständig und beweist nichts.
        if (world.dimension !in levels) return emptyList()
        return groups.keys.filter { it !in visited && it.dimension !in levels && worldTemplate(it.dimension) == template }
    }

    private fun forget(world: WorldKey) {
        empty(world)
        groups -= world
    }

    private fun empty(world: WorldKey) {
        excluded.removeAll { it.world == world }
        containers.values.toList().forEach { container ->
            leave(container, container.places.filter { it.world == world })
        }
    }

    private fun groupOf(world: WorldKey): String = groups.getOrPut(world) { UUID.randomUUID().toString() }

    private fun enderChest(group: String): StoredContainer? =
        containers.values.firstOrNull { it.kind == StorageKind.ENDER_CHEST && it.group == group }

    private fun merge(from: String, into: String) {
        if (from == into) return
        for ((world, group) in groups.toList()) if (group == from) groups[world] = into
        val old = enderChest(from)
        val kept = enderChest(into)
        for (container in containers.values.filter { it.group == from }) containers[container.id] = container.copy(group = into)
        if (excludedEnder.remove(from) && kept == null) excludedEnder += into
        if (old == null) return
        excludedEnder -= into
        if (kept == null) return
        val newest = maxOf(old, kept, compareBy { it.lastSeen })
        containers -= old.id
        containers[kept.id] = newest.copy(id = kept.id, group = into, places = (kept.places + old.places).distinct(), labels = (kept.labels + old.labels).merged())
    }

    private fun store(capture: Capture) {
        val ender = capture.kind == StorageKind.ENDER_CHEST
        val known = capture.places.mapNotNull { find(it, capture.kind) }.distinctBy { it.id }
        val kept = known.firstOrNull()
        known.drop(1).forEach(::drop)
        // Steht dort jetzt eine andere Art, ist die frühere weg.
        for (other in containers.values.filter { (it.kind == StorageKind.ENDER_CHEST) != ender }) leave(other, capture.places)
        replace(
            kept,
            StoredContainer(
                id = kept?.id ?: UUID.randomUUID().toString(),
                server = server,
                group = groupOf(capture.place.world),
                places = if (ender) (known.flatMap { it.places } + capture.place).distinct() else capture.places,
                kind = capture.kind, name = capture.name, size = capture.size, slots = capture.slots, lastSeen = capture.at,
                labels = known.flatMap { it.labels }.merged(),
            ),
        )
    }

    private fun put(container: StoredContainer) {
        containers[container.id] = container
        if (container.kind != StorageKind.ENDER_CHEST) container.places.forEach { byPlace[it] = container.id }
    }

    /** Behält den Platz in der Reihenfolge. */
    private fun replace(old: StoredContainer?, new: StoredContainer) {
        old?.let(::unindex)
        put(new)
    }

    private fun drop(container: StoredContainer) {
        containers -= container.id
        unindex(container)
    }

    private fun unindex(container: StoredContainer) {
        if (container.kind != StorageKind.ENDER_CHEST) container.places.forEach(byPlace::remove)
    }
}
