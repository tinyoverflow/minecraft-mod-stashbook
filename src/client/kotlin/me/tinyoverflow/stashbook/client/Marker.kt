package me.tinyoverflow.stashbook.client

import com.mojang.blaze3d.platform.InputConstants
import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.core.Place
import me.tinyoverflow.stashbook.core.Stash
import me.tinyoverflow.stashbook.core.StorageKind
import me.tinyoverflow.stashbook.core.StoredContainer
import me.tinyoverflow.stashbook.core.WorldKey
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.gizmos.GizmoStyle
import net.minecraft.gizmos.Gizmos
import net.minecraft.network.chat.Component
import net.minecraft.world.phys.AABB

/** Die Behälter, die in der Welt umrandet sind. Jeder bleibt es, bis der Spieler ihn öffnet. */
object Marker {
    private const val COLOR = 0xffffc83d.toInt()
    private const val FILL = 0x30ffc83d
    private const val WIDTH = 4f
    val STYLE: GizmoStyle = GizmoStyle.strokeAndFill(COLOR, WIDTH, FILL)

    // Auf der Blockfläche würde der Umriss flimmern.
    private const val MARGIN = 0.02

    private class Mark(val stash: Stash, val place: Place)

    private val marks = LinkedHashMap<String, Mark>()

    /** Taste, die alle Markierungen entfernt. */
    lateinit var clearKey: KeyMapping
        private set

    /** Die Orte jedes Behälters. Entfernte Behälter und abgebaute Orte sind nicht mehr markiert. */
    private val current: Map<String, List<Place>>
        get() {
            if (marks.isEmpty()) return emptyMap()
            val places = marks.mapValues { (id, mark) -> mark.stash.get(id)?.let { places(it, mark.place) }.orEmpty() }
            marks.keys.removeAll { places.getValue(it).isEmpty() }
            return places.filterValues { it.isNotEmpty() }
        }

    val marked: Set<String> get() = current.keys

    fun isMarked(id: String): Boolean = marks.isNotEmpty() && id in marked

    /** Nur der Umriss, den Wände verdecken dürfen. Den anderen zeichnet [MarkerOverlay]. */
    fun register() {
        clearKey = KeyMappingHelper.registerKeyMapping(KeyMapping("key.stashbook.unmark", InputConstants.KEY_U, KeyMapping.Category.INVENTORY))
        ClientTickEvents.END_CLIENT_TICK.register(::clearOnKey)
        ClientTickEvents.END_CLIENT_TICK.register { drawInWorld() }
    }

    private fun clearOnKey(client: Minecraft) {
        var pressed = false
        while (clearKey.consumeClick()) pressed = true
        if (!pressed) return
        client.player?.sendOverlayMessage(Component.translatable(if (marked.isEmpty()) "stashbook.unmarked.none" else "stashbook.unmarked"))
        clear()
    }

    private fun drawInWorld() {
        if (Settings.markThroughWalls) return
        val world = WorldProbe.current ?: return
        for ((box, style) in outlines(world)) Gizmos.cuboid(box, style)
    }

    /** Alle Umrisse in der Welt, auch die des Einsortier-Modus. */
    fun outlines(world: WorldKey): List<Pair<AABB, GizmoStyle>> =
        boxes(world).map { it to STYLE } + Sorting.outlines(world)

    /** Markiert den Behälter oder hebt seine Markierung auf. `true`, wenn er danach markiert ist. */
    fun toggle(stash: Stash, hit: Hit): Boolean {
        if (isMarked(hit.container.id)) {
            marks -= hit.container.id
            return false
        }
        return mark(stash, hit)
    }

    /** `false`, wenn sein Ort nicht bekannt ist. */
    fun mark(stash: Stash, hit: Hit): Boolean {
        marks[hit.container.id] = Mark(stash, hit.place ?: return false)
        return true
    }

    fun boxes(world: WorldKey): List<AABB> = current.values.flatMap { outline(it, world) }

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
        marks -= container.id
    }

    fun clear() {
        marks.clear()
    }
}
