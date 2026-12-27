package me.tinyoverflow.stashbook.client

import me.tinyoverflow.stashbook.core.BlockPoint
import me.tinyoverflow.stashbook.core.HitGroup
import me.tinyoverflow.stashbook.core.errand
import me.tinyoverflow.stashbook.core.locate
import me.tinyoverflow.stashbook.core.totals
import net.minecraft.client.Minecraft
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.world.item.Item

/** Was hinter `me.tinyoverflow.stashbook.api` steckt. Andere Mods kennen nur Items, nicht ihre Merkmale. */
object StockAccess {
    private val position: BlockPoint? get() = Minecraft.getInstance().player?.blockPosition()?.toPoint()

    private var counts: Map<Item, Long> = emptyMap()
    private var countedAt = -1

    fun counts(): Map<Item, Long> {
        if (countedAt == Session.changes) return counts
        countedAt = Session.changes
        counts = Session.stash?.state?.let { state ->
            totals(state.containers, state.server).groupBy { it.item.id }.mapNotNull { (id, found) ->
                // Fehlt die Mod eines Items, kennt das Spiel es nicht mehr.
                BuiltInRegistries.ITEM.getOptional(Identifier.parse(id)).orElse(null)?.let { item -> item to found.sumOf { it.count } }
            }.toMap()
        }.orEmpty()
        return counts
    }

    fun locate(item: Item): List<HitGroup> {
        val id = id(item)
        return locate(Session.stash?.state?.containers ?: return emptyList(), WorldProbe.current ?: return emptyList(), position ?: return emptyList()) { it.id == id }
    }

    /** Markiert zusätzlich zu den schon markierten Behältern. Gibt zurück, wie viele es zu holen gibt und was in dieser Welt fehlt. */
    fun fetch(wanted: Map<Item, Long>): Pair<Int, Map<Item, Long>> {
        val stash = Session.stash ?: return 0 to wanted
        val errand = errand(stash.state.containers, wanted.mapKeys { id(it.key) }, WorldProbe.current ?: return 0 to wanted, position ?: return 0 to wanted)
        for (hit in errand.hits) Marker.mark(stash, hit)
        return errand.hits.size to wanted.keys.filter { id(it) in errand.missing }.associateWith { errand.missing.getValue(id(it)) }
    }

    private fun id(item: Item) = BuiltInRegistries.ITEM.getKey(item).toString()
}
