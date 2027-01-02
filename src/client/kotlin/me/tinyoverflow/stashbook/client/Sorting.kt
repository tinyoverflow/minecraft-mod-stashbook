package me.tinyoverflow.stashbook.client

import com.mojang.blaze3d.platform.InputConstants
import me.tinyoverflow.stashbook.client.book.Labels
import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.core.ItemKey
import me.tinyoverflow.stashbook.core.SortTarget
import me.tinyoverflow.stashbook.core.Stash
import me.tinyoverflow.stashbook.core.StoredContainer
import me.tinyoverflow.stashbook.core.WorldKey
import me.tinyoverflow.stashbook.core.distanceTo
import me.tinyoverflow.stashbook.core.storageFor
import me.tinyoverflow.stashbook.core.storagesFor
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.client.input.KeyEvent
import net.minecraft.client.player.LocalPlayer
import net.minecraft.client.resources.sounds.SimpleSoundInstance
import net.minecraft.gizmos.GizmoStyle
import net.minecraft.network.chat.Component
import net.minecraft.sounds.SoundEvents
import net.minecraft.util.ARGB
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.phys.AABB

/** Der Einsortier-Modus: umrandet den Behälter, in den das Item in der Hand gehört, alle passenden nach Menge gefärbt oder die Lager für das ganze Inventar. */
object Sorting {
    val RANGES = listOf(32, 64, 128, null)
    const val DEFAULT_RANGE = 64

    private const val RECHECK_TICKS = 20

    // Die beste Kiste und die mit der größten Menge haben dieselbe Farbe: Blau heißt immer „hier gehört es hin“.
    const val MOST = 0x4fd8f0
    // Violett statt Gelb in der Mitte, Gold gehört der Markierung aus dem Buch.
    private const val MEDIUM = 0xb04dff
    private const val LITTLE = 0xff3838
    val STYLE: GizmoStyle = style(MOST)

    private class Wanted(val item: ItemKey, val stackSize: Int)

    lateinit var key: KeyMapping
        private set

    var active = false
        private set
    var target: SortTarget? = null
        private set

    /** Item, auf das der Spieler im Inventar gezeigt hat. Es gilt, bis seine Kiste offen war oder die Hand wechselt. */
    private var pointed: Wanted? = null
    private var held: ItemKey? = null
    private var chosenFor: ItemKey? = null
    private var stale = false
    private var ticks = 0

    /** Zu jedem Item im Inventar seine Lager in der Nähe. Nur in dieser Ansicht gefüllt. */
    private var storages: Map<ItemKey, List<Hit>> = emptyMap()
    private var carried: Map<ItemKey, Int>? = null
    val inventoryHits: List<Hit> get() = storages.values.flatten().distinctBy { it.container.id }

    fun register() {
        key = KeyMappingHelper.registerKeyMapping(KeyMapping("key.stashbook.sort", InputConstants.KEY_N, KeyMapping.Category.INVENTORY))
        ClientTickEvents.END_CLIENT_TICK.register(::tick)
    }

    private fun tick(client: Minecraft) {
        var pressed = false
        while (key.consumeClick()) pressed = true
        val player = client.player ?: return
        SortingSlots.update(client, player)
        if (client.gui.screen() != null) return
        if (pressed) toggle(player)
        if (active) follow(client, player)
    }

    private fun toggle(player: LocalPlayer) {
        if (active) {
            stop()
            if (!Notices.sortingOff()) say(player, Component.translatable("stashbook.sort.off"))
            return
        }
        active = true
        held = wanted(player.mainHandItem)?.item
        if (!Notices.sortingOn() && held == null && Settings.sortView != SortView.INVENTORY) say(player, Component.translatable("stashbook.sort.on"))
    }

    fun stop() {
        active = false
        pointed = null
        choose(null, null)
        forgetInventory()
    }

    private fun forgetInventory() {
        storages = emptyMap()
        carried = null
    }

    /** Der Bestand hat sich geändert, die Wahl muss neu getroffen werden. */
    fun stockChanged() {
        stale = true
    }

    /** Taste über einem Platz im Inventar oder einer Kiste. `true`, wenn sie damit verbraucht ist. */
    @JvmStatic
    fun keyPressed(event: KeyEvent, slot: Slot?): Boolean {
        if (!key.matches(event)) return false
        val client = Minecraft.getInstance()
        val player = client.player ?: return false
        pointed = wanted(slot?.item ?: return false) ?: return false
        held = wanted(player.mainHandItem)?.item
        if (!active) Notices.sortingOn(slot.item)
        active = true
        stale = true
        chosenFor = null
        client.soundManager.play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1f))
        return true
    }

    fun opened(container: StoredContainer) {
        if (shown.any { it.container.id == container.id }) pointed = null
    }

    private val near: Hit? get() = (target as? SortTarget.Near)?.hit

    /** Alles, was gerade umrandet ist. */
    private val shown: List<Hit> get() = (target as? SortTarget.Many)?.hits ?: near?.let(::listOf) ?: inventoryHits

    /** Alles, was der Spieler bei sich hat, auch in Shulker-Kisten und Bündeln, mit Stapelgröße. Rüstung und Zweithand gehören nicht dazu. */
    fun carried(player: LocalPlayer): Map<ItemKey, Int> = buildMap {
        for (stack in player.inventory.nonEquipmentItems) if (!stack.isEmpty) ItemTraits.stackSizes(stack, this)
    }

    /** Gilt die Ansicht für das ganze Inventar? Ein Item, auf das der Spieler gezeigt hat, geht vor. */
    val wholeInventory: Boolean get() = active && Settings.sortView == SortView.INVENTORY && pointed == null

    private fun followInventory(player: LocalPlayer, stash: Stash, world: WorldKey) {
        if (target != null) choose(null, null)
        ticks++
        val now = carried(player)
        if (now == carried && !stale && ticks % RECHECK_TICKS != 0) return
        val before = if (carried == null) null else storages.keys
        carried = now
        stale = false
        storages = storagesFor(stash.state.containers, now, world, player.blockPosition().toPoint(), Settings.sortRange, ItemGroups)
        // Beim Laufen ändert sich die Anzahl ständig, gemeldet werden nur Anfang und Ende.
        if (before == null || before.isNotEmpty() && storages.isEmpty()) say(player, when (val count = inventoryHits.size) {
            0 -> Component.translatable("stashbook.sort.inventory.none")
            1 -> Component.translatable("stashbook.sort.inventory.one")
            else -> Component.translatable("stashbook.sort.inventory.other", count)
        })
    }

    private fun wanted(stack: ItemStack) = if (stack.isEmpty) null else Wanted(ItemTraits.key(stack), stack.maxStackSize)

    private fun follow(client: Minecraft, player: LocalPlayer) {
        val stash = Session.stash ?: return
        val world = WorldProbe.current ?: return
        val inHand = wanted(player.mainHandItem)
        if (inHand?.item != held) {
            held = inHand?.item
            pointed = null
        }
        if (wholeInventory) return followInventory(player, stash, world)
        forgetInventory()
        val wanted = pointed ?: inHand ?: return choose(null, null)
        ticks++
        if (wanted.item == chosenFor && !stale && !outdated(player, world)) return

        val position = player.blockPosition().toPoint()
        val next = storageFor(stash.state.containers, wanted.item, wanted.stackSize, world, position, Settings.sortRange, Settings.sortView == SortView.ALL, ItemGroups)
        val news = wanted.item != chosenFor || !same(next, target)
        choose(wanted.item, next)
        if (news) announce(client, player, stash, next)
    }

    /**
     * Eine nahe Kiste bleibt gewählt, solange sie in Reichweite ist, sonst spränge die Markierung beim Laufen.
     * Alles andere wird ab und zu geprüft, der Spieler könnte inzwischen näher sein.
     */
    private fun outdated(player: LocalPlayer, world: WorldKey): Boolean {
        val hit = near ?: return ticks % RECHECK_TICKS == 0
        val place = hit.place?.takeIf { it.world == world } ?: return true
        val range = Settings.sortRange ?: return false
        return place.pos.distanceTo(player.blockPosition().toPoint()) > range
    }

    private fun same(a: SortTarget, b: SortTarget?): Boolean = a::class == b?.let { it::class } && hit(a)?.container?.id == hit(b)?.container?.id

    private fun hit(target: SortTarget?): Hit? = when (target) {
        is SortTarget.Near -> target.hit
        is SortTarget.Many -> target.hits.first()
        is SortTarget.Far -> target.hit
        is SortTarget.Away -> target.hit
        SortTarget.Full, SortTarget.None, null -> null
    }

    private fun choose(item: ItemKey?, next: SortTarget?) {
        chosenFor = item
        target = next
        stale = false
        ticks = 0
    }

    private fun announce(client: Minecraft, player: LocalPlayer, stash: Stash, target: SortTarget) {
        val labels = Labels(client, emptyList(), stash::worldName)
        fun where(hit: Hit) = "${labels.name(hit.container)} · ${labels.place(hit)}"
        say(player, when (target) {
            is SortTarget.Near -> Component.literal(where(target.hit))
            is SortTarget.Many -> where(target.hits.first()).let { most ->
                if (target.hits.size == 1) Component.literal(most)
                else Component.translatable("stashbook.sort.many", labels.count(target.hits.size.toLong()), most)
            }
            is SortTarget.Far -> Component.translatable("stashbook.sort.far", where(target.hit))
            is SortTarget.Away -> target.hit.place
                ?.let { Component.translatable("stashbook.sort.world", labels.world(it.world)) }
                ?: Component.translatable("stashbook.sort.only", labels.name(target.hit.container))
            SortTarget.Full -> Component.translatable("stashbook.sort.full")
            SortTarget.None -> Component.translatable("stashbook.sort.none")
        })
    }

    private fun say(player: LocalPlayer, message: Component) = player.sendOverlayMessage(message)

    /** Umrisse der Ziele. Hat der Spieler einen Behälter im Buch markiert, bleibt es dort bei jener Markierung. */
    fun outlines(world: WorldKey): List<Pair<AABB, GizmoStyle>> {
        val target = target
        return shown.flatMap { hit ->
            // Der Bestand kann neuer sein als die Wahl.
            val container = Session.stash?.get(hit.container.id)?.takeIf { !Marker.isMarked(it.id) } ?: return@flatMap emptyList()
            val style = if (target is SortTarget.Many) style(color(target.share(hit))) else STYLE
            Marker.outline(Marker.places(container, hit.place), world).map { it to style }
        }
    }

    /** Farbe für den Anteil an der größten Menge. */
    fun color(share: Float): Int =
        if (share < 0.5f) ARGB.linearLerp(share * 2, LITTLE, MEDIUM) and 0xffffff
        else ARGB.linearLerp(share * 2 - 1, MEDIUM, MOST) and 0xffffff

    private fun style(color: Int) = GizmoStyle.strokeAndFill(0xff000000.toInt() or color, 4f, 0x30000000 or color)
}
