package io.github.tinyoverflow.stashbook.core

data class Verdict(val remove: List<Place>, val wrongWorld: Boolean)

/** Entscheidet, wann ein Behälter wirklich weg ist und nicht nur kurz oder in einer verwechselten Welt fehlt. */
class Absence(private val holdMillis: Long = 5000) {
    /** Wie lange der Spieler schon sieht, dass der Behälter fehlt. */
    private val missingFor = HashMap<Place, Long>()
    private var lastVisible = emptySet<Place>()
    private var lastCheck = 0L
    private var anySeen = false
    private var suspended = false

    /**
     * [present] nennt alle Orte in geladenen Chunks und ob dort der Behälter steht.
     * Die Frist läuft nur, solange der Ort in [visible] ist. Wegsehen hält sie an.
     * [containers] zählt die Behälter an den Orten, eine große Truhe hat zwei.
     */
    fun check(
        present: Map<Place, Boolean>,
        now: Long,
        visible: Set<Place> = present.keys,
        containers: (Set<Place>) -> Int = { it.size },
    ): Verdict {
        if (suspended) return NOTHING
        val missing = present.filterValues { !it }.keys
        if (missing.size < present.size) anySeen = true
        missingFor.keys.retainAll(missing)
        val seen = missing.filterTo(HashSet()) { it in visible }
        for (place in seen) if (place in lastVisible) missingFor.merge(place, now - lastCheck, Long::plus)
        lastVisible = seen
        lastCheck = now

        val due = seen.filter { (missingFor[it] ?: 0) >= holdMillis }
        if (due.isNotEmpty() && !anySeen && containers(missing) >= WRONG_WORLD_CONTAINERS) {
            suspended = true
            return Verdict(emptyList(), wrongWorld = true)
        }
        return Verdict(due, wrongWorld = false)
    }

    /** Der Spieler hat eine Welt betreten. */
    fun reset() {
        missingFor.clear()
        lastVisible = emptySet()
        anySeen = false
        suspended = false
    }

    private companion object {
        const val WRONG_WORLD_CONTAINERS = 3
        val NOTHING = Verdict(emptyList(), wrongWorld = false)
    }
}
