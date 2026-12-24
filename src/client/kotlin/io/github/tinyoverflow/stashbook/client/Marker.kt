package io.github.tinyoverflow.stashbook.client

import io.github.tinyoverflow.stashbook.core.Hit
import io.github.tinyoverflow.stashbook.core.Place
import io.github.tinyoverflow.stashbook.core.Stash
import io.github.tinyoverflow.stashbook.core.StorageKind
import io.github.tinyoverflow.stashbook.core.StoredContainer
import io.github.tinyoverflow.stashbook.core.WorldKey
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.gizmos.GizmoStyle
import net.minecraft.gizmos.Gizmos
import net.minecraft.world.phys.AABB

/** Der eine Behälter, der in der Welt umrandet ist. Er bleibt es, bis der Spieler ihn öffnet. */
object Marker {
    private const val COLOR = 0xffffc83d.toInt()
    private const val FILL = 0x30ffc83d
    private const val WIDTH = 4f
    val STYLE: GizmoStyle = GizmoStyle.strokeAndFill(COLOR, WIDTH, FILL)

    // Auf der Blockfläche würde der Umriss flimmern.
    private const val MARGIN = 0.02

    private class Mark(val stash: Stash, val id: String, val place: Place)

    private var mark: Mark? = null

    /** Behälter und seine Orte. Entfernte Behälter und abgebaute Orte sind nicht mehr markiert. */
    private val current: Pair<StoredContainer, List<Place>>?
        get() {
            val mark = mark ?: return null
            val container = mark.stash.get(mark.id)
            val places = container?.let { places(it, mark.place) }.orEmpty()
            if (container != null && places.isNotEmpty()) return container to places
            this.mark = null
            return null
        }

    val marked: String? get() = current?.first?.id

    /** Nur der Umriss, den Wände verdecken dürfen. Den anderen zeichnet [MarkerOverlay]. */
    fun register() = ClientTickEvents.END_CLIENT_TICK.register {
        if (Settings.markThroughWalls) return@register
        val world = WorldProbe.current ?: return@register
        for ((box, style) in outlines(world)) Gizmos.cuboid(box, style)
    }

    /** Alle Umrisse in der Welt, auch der des Einsortier-Modus. */
    fun outlines(world: WorldKey): List<Pair<AABB, GizmoStyle>> =
        boxes(world).map { it to STYLE } + Sorting.boxes(world).map { it to Sorting.STYLE }

    /** Markiert den Behälter oder hebt seine Markierung auf. `true`, wenn er danach markiert ist. */
    fun toggle(stash: Stash, hit: Hit): Boolean {
        val place = hit.place ?: return false
        mark = if (marked == hit.container.id) null else Mark(stash, hit.container.id, place)
        return mark != null
    }

    fun boxes(world: WorldKey): List<AABB> = outline(current?.second.orEmpty(), world)

    /** Von mehreren Endertruhen ist nur die am Ort [chosen] gemeint. */
    fun places(container: StoredContainer, chosen: Place?): List<Place> =
        if (container.kind == StorageKind.ENDER_CHEST) container.places.filter { it == chosen } else container.places

    /** Beide Hälften einer großen Truhe ergeben einen Umriss. */
    fun outline(places: List<Place>, world: WorldKey): List<AABB> =
        listOfNotNull(places.filter { it.world == world }.map(::shape).reduceOrNull(AABB::minmax)?.inflate(MARGIN))

    /** Umriss des Blocks selbst: ein Fass füllt ihn aus, eine Truhe nicht. Nicht geladene Blöcke haben keine Form. */
    private fun shape(place: Place): AABB {
        val pos = BlockPos(place.pos.x, place.pos.y, place.pos.z)
        val level = Minecraft.getInstance().level
        val shape = level?.getBlockState(pos)?.getShape(level, pos)
        return if (shape == null || shape.isEmpty) AABB(pos) else shape.bounds().move(pos)
    }

    fun opened(container: StoredContainer) {
        if (container.id == mark?.id) clear()
    }

    fun clear() {
        mark = null
    }
}
