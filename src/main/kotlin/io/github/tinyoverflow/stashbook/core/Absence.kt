package io.github.tinyoverflow.stashbook.core

data class Verdict(val remove: List<Place>, val wrongWorld: Boolean)

/** Entscheidet, wann ein Behälter wirklich weg ist und nicht nur kurz oder in einer verwechselten Welt fehlt. */
class Absence(private val holdMillis: Long = 5000) {
    private val missingSince = HashMap<Place, Long>()
    private var anySeen = false
    private var suspended = false

    /**
     * [present] nennt alle Orte in geladenen Chunks und ob dort der Behälter steht. Entfernt wird nur in [nearby].
     * [containers] zählt die Behälter an den Orten, eine große Truhe hat zwei.
     */
    fun check(
        present: Map<Place, Boolean>,
        now: Long,
        nearby: Set<Place> = present.keys,
        containers: (Set<Place>) -> Int = { it.size },
    ): Verdict {
        if (suspended) return NOTHING
        val missing = present.filterValues { !it }.keys
        if (missing.size < present.size) anySeen = true
        missingSince.keys.retainAll(missing)
        missing.forEach { missingSince.putIfAbsent(it, now) }

        val due = missing.filter { now - missingSince.getValue(it) >= holdMillis }
        if (due.isNotEmpty() && !anySeen && containers(missing) >= WRONG_WORLD_CONTAINERS) {
            suspended = true
            return Verdict(emptyList(), wrongWorld = true)
        }
        return Verdict(due.filter { it in nearby }, wrongWorld = false)
    }

    /** Der Spieler hat eine Welt betreten. */
    fun reset() {
        missingSince.clear()
        anySeen = false
        suspended = false
    }

    private companion object {
        const val WRONG_WORLD_CONTAINERS = 3
        val NOTHING = Verdict(emptyList(), wrongWorld = false)
    }
}
