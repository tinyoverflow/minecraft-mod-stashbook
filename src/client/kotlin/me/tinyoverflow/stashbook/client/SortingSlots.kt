package me.tinyoverflow.stashbook.client

import me.tinyoverflow.stashbook.core.ItemKey
import me.tinyoverflow.stashbook.core.Label
import me.tinyoverflow.stashbook.core.SlotEntry
import me.tinyoverflow.stashbook.core.storagesFor
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.GuiGraphicsExtractor
import net.minecraft.client.player.LocalPlayer
import net.minecraft.world.inventory.Slot

/** Hebt im offenen Behälter die Plätze des Inventars hervor, deren Items hierher gehören. */
object SortingSlots {
    /** Eine Shulker-Kiste oder ein Bündel gehört selbst nicht hierher, aber etwas darin. */
    enum class Mark { ITEM, CONTENT }

    private const val BORDER = 0xff000000.toInt() or Sorting.MOST
    private const val FILL = 0x90000000.toInt() or Sorting.MOST
    private const val SIZE = 16

    private data class Seen(val open: OpenContainer, val slots: List<SlotEntry>, val labels: List<Label>, val carried: Map<ItemKey, Int>, val range: Int?)

    private var seen: Seen? = null

    /** Alle Items, die in den offenen Behälter gehören. */
    private var welcome: Set<ItemKey> = emptySet()

    /** Nach dem Platz im Inventar. */
    var marks: Map<Int, Mark> = emptyMap()
        private set

    fun update(client: Minecraft, player: LocalPlayer) {
        val open = ContainerWatch.active?.takeIf { it.screen === client.gui.screen() && Sorting.wholeInventory }
        val live = open?.live()
        if (open == null || live == null) {
            seen = null
            marks = emptyMap()
            return
        }
        val now = Seen(open, live.slots, live.labels, Sorting.carried(player), Settings.sortRange)
        if (now != seen) {
            seen = now
            // Der Bestand kennt den offenen Behälter nur so, wie er beim Öffnen war.
            val containers = open.stash.state.containers.map { if (it.id == live.id) live else it }
            welcome = storagesFor(containers, now.carried, open.place.world, player.blockPosition().toPoint(), Settings.sortRange, ItemGroups)
                .filterValues { hits -> hits.any { it.container.id == live.id } }.keys
        }
        marks = buildMap {
            player.inventory.nonEquipmentItems.forEachIndexed { index, stack ->
                if (stack.isEmpty) return@forEachIndexed
                if (ItemTraits.key(stack) in welcome) put(index, Mark.ITEM)
                else if (ItemTraits.contents(stack).any { it.item in welcome }) put(index, Mark.CONTENT)
            }
        }
    }

    /** Unter dem Item, damit es gut zu erkennen bleibt. */
    @JvmStatic
    fun draw(g: GuiGraphicsExtractor, slot: Slot) {
        if (marks.isEmpty() || !slot.hasItem()) return
        val client = Minecraft.getInstance()
        if (slot.container !== client.player?.inventory || ContainerWatch.active?.screen !== client.gui.screen()) return
        val mark = marks[slot.containerSlot] ?: return
        if (mark == Mark.ITEM) g.fill(slot.x, slot.y, slot.x + SIZE, slot.y + SIZE, FILL)
        g.fill(slot.x - 1, slot.y - 1, slot.x + SIZE + 1, slot.y, BORDER)
        g.fill(slot.x - 1, slot.y + SIZE, slot.x + SIZE + 1, slot.y + SIZE + 1, BORDER)
        g.fill(slot.x - 1, slot.y, slot.x, slot.y + SIZE, BORDER)
        g.fill(slot.x + SIZE, slot.y, slot.x + SIZE + 1, slot.y + SIZE, BORDER)
    }
}
