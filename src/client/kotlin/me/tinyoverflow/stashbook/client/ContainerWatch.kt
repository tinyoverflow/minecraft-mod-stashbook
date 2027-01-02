package me.tinyoverflow.stashbook.client

import me.tinyoverflow.stashbook.core.BlockPoint
import me.tinyoverflow.stashbook.core.Capture
import me.tinyoverflow.stashbook.core.Place
import me.tinyoverflow.stashbook.core.SlotEntry
import me.tinyoverflow.stashbook.core.Stash
import me.tinyoverflow.stashbook.core.StorageKind
import me.tinyoverflow.stashbook.core.StoredContainer
import me.tinyoverflow.stashbook.core.cleanName
import me.tinyoverflow.stashbook.mixin.ContainerFrameAccessor
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents
import net.fabricmc.fabric.api.event.player.UseBlockCallback
import net.fabricmc.fabric.api.event.player.UseEntityCallback
import net.fabricmc.fabric.api.event.player.UseItemCallback
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.BlockPos
import net.minecraft.core.HolderLookup
import net.minecraft.network.chat.contents.TranslatableContents
import net.minecraft.world.InteractionResult
import net.minecraft.world.inventory.Slot
import net.minecraft.world.item.ItemStack
import net.minecraft.world.level.block.BarrelBlock
import net.minecraft.world.level.block.ChestBlock
import net.minecraft.world.level.block.EnderChestBlock
import net.minecraft.world.level.block.ShulkerBoxBlock
import net.minecraft.world.level.block.state.BlockState
import net.minecraft.world.level.block.state.properties.ChestType
import java.time.Instant
import java.time.temporal.ChronoUnit

/** Die Lagerart eines Blocks oder `null`, wenn er kein Lager ist. */
fun storageKind(state: BlockState): StorageKind? = when (state.block) {
    is ChestBlock -> if (state.getValue(ChestBlock.TYPE) == ChestType.SINGLE) StorageKind.CHEST else StorageKind.LARGE_CHEST
    is BarrelBlock -> StorageKind.BARREL
    is ShulkerBoxBlock -> StorageKind.SHULKER_BOX
    is EnderChestBlock -> StorageKind.ENDER_CHEST
    else -> null
}

/** Eine offene Behälteransicht, die zu einem angeklickten Lagerblock gehört. */
class OpenContainer internal constructor(
    val screen: AbstractContainerScreen<*>,
    val stash: Stash,
    val place: Place,
    val otherHalf: BlockPoint?,
    val kind: StorageKind,
    private val slots: List<Slot>,
    private val registries: HolderLookup.Provider,
) {
    val containerId: Int = screen.menu.containerId
    internal var contentSeen = false

    /** Bleibt auch offen, wenn sich die Fenstergröße ändert. */
    val labelNote = LabelNote(this)

    private val places = listOfNotNull(place, otherHalf?.let { Place(place.world, it) })
    val entry: StoredContainer? get() = places.firstNotNullOfOrNull { stash.find(it, kind) }
    val tracked: Boolean get() = entry != null
    val excluded: Boolean get() = places.any { stash.isExcluded(it, kind) }

    /** Aktueller Inhalt oder `null`, solange der Server ihn noch nicht geschickt hat. */
    fun snapshot(): Capture? {
        if (!contentSeen) return null
        val entries = slots.mapIndexedNotNull { index, slot ->
            val stack = slot.item
            if (stack.isEmpty) null
            else SlotEntry(index, ItemTraits.key(stack), stack.count, ItemTraits.contents(stack), ItemData.encode(stack, registries))
        }
        return Capture(place, otherHalf, kind, name(), slots.size, entries, Instant.now().truncatedTo(ChronoUnit.MILLIS))
    }

    /** Jede Sorte, die gerade darin liegt, einmal. */
    fun kinds(): List<ItemStack> = slots.map { it.item }.filter { !it.isEmpty }.distinctBy(ItemTraits::key)

    /** Der bekannte Behälter, aber mit dem, was gerade darin zu sehen ist. */
    fun live(): StoredContainer? {
        if (!contentSeen) return null
        return entry?.copy(slots = slots.mapIndexedNotNull { index, slot ->
            slot.item.takeUnless { it.isEmpty }?.let { SlotEntry(index, ItemTraits.key(it), it.count) }
        })
    }

    /** Übersetzte Standardtitel sind kein eigener Name, das Buch zeigt dafür den Blocknamen. */
    private fun name(): String? {
        val standard = (screen.title.contents as? TranslatableContents)?.key?.startsWith("container.") == true
        return if (standard) null else cleanName(screen.title.string)
    }
}

/**
 * Verbindet den Klick auf einen Lagerblock mit der Ansicht, die danach aufgeht.
 * Menüs von Servern bleiben außen vor, weil ihnen der Klick oder die passende Größe fehlt.
 */
object ContainerWatch {
    private const val CLICK_VALID_MILLIS = 3000L

    private class Click(val place: Place, val otherHalf: BlockPoint?, val kind: StorageKind, val at: Long)

    private var click: Click? = null

    var active: OpenContainer? = null
        private set

    fun register() {
        UseBlockCallback.EVENT.register { _, level, _, hit ->
            if (level.isClientSide) click = click(hit.blockPos, level.getBlockState(hit.blockPos))
            InteractionResult.PASS
        }
        // Was danach aufgeht, gehört zu dieser neueren Handlung und nicht mehr zum Block.
        UseEntityCallback.EVENT.register { _, level, _, _, _ ->
            if (level.isClientSide) forgetClick()
            InteractionResult.PASS
        }
        UseItemCallback.EVENT.register { _, level, _ ->
            if (level.isClientSide) forgetClick()
            InteractionResult.PASS
        }
        ScreenEvents.AFTER_INIT.register { client, screen, _, _ -> if (screen is AbstractContainerScreen<*>) opened(client, screen) }
    }

    fun forgetClick() {
        click = null
    }

    private fun click(pos: BlockPos, state: BlockState): Click? {
        val world = WorldProbe.current ?: return null
        val kind = storageKind(state) ?: return null
        val half = if (kind == StorageKind.LARGE_CHEST) ChestBlock.getConnectedBlockPos(pos, state).toPoint() else null
        return Click(Place(world, pos.toPoint()), half, kind, System.currentTimeMillis())
    }

    private fun opened(client: Minecraft, screen: AbstractContainerScreen<*>) {
        // Beim Ändern der Fenstergröße meldet sich dieselbe Ansicht noch einmal.
        active?.takeIf { it.screen === screen }?.let { return attach(it) }
        active = null
        val clicked = click?.takeIf { System.currentTimeMillis() - it.at <= CLICK_VALID_MILLIS }
        click = null
        val stash = Session.stash
        val player = client.player
        val level = client.level
        if (clicked == null || stash == null || player == null || level == null) return

        val slots = screen.menu.slots.filter { it.container !== player.inventory }
        if (slots.size != if (clicked.kind == StorageKind.LARGE_CHEST) 54 else 27) return
        val open = OpenContainer(screen, stash, clicked.place, clicked.otherHalf, clicked.kind, slots, level.registryAccess())
        active = open
        open.entry?.let {
            Marker.opened(it)
            Sorting.opened(it)
        }
        attach(open)
    }

    /** Fabric verwirft bei jeder Größenänderung alle Anmeldungen und Buttons einer Ansicht. */
    private fun attach(open: OpenContainer) {
        ScreenEvents.remove(open.screen).register(::closed)
        val frame = open.screen as ContainerFrameAccessor
        if (Settings.showBookmark) BookmarkButton.attach(open, frame.leftPos, frame.topPos)
        if (Settings.showLabels) LabelButton.attach(open, frame)
    }

    /** Klick auf das Lesezeichen. */
    fun toggle(open: OpenContainer) {
        val entry = open.entry
        if (entry != null) {
            open.stash.untrack(entry.id)
            Notices.removed(listOf(entry))
        } else {
            track(open, open.snapshot() ?: return)
        }
        Session.changed(open.stash)
    }

    /** Ohne Meldung: Wer gerade ein Etikett vergibt, sieht es schon an seinem Lesezeichen. */
    fun track(open: OpenContainer) {
        open.stash.track(open.snapshot() ?: return)
        Session.changed(open.stash)
    }

    private fun track(open: OpenContainer, capture: Capture) {
        open.stash.track(capture)
        open.entry?.let(Notices::added)
    }

    /** Ob an dieser Stelle etwas von Stashbook über den Plätzen liegt. */
    @JvmStatic
    fun covers(screen: AbstractContainerScreen<*>, x: Double, y: Double): Boolean = active?.takeIf { it.screen === screen }?.labelNote?.covers(x, y) == true

    private fun closed(screen: Screen) {
        val open = active?.takeIf { it.screen === screen } ?: return
        active = null
        refresh(open)
    }

    /** Der Server hat den vollständigen Inhalt geschickt. */
    @JvmStatic
    fun contentArrived(containerId: Int) {
        val open = active?.takeIf { it.containerId == containerId } ?: return
        open.contentSeen = true
        refresh(open)
    }

    private fun refresh(open: OpenContainer) {
        val tracked = open.tracked
        if (!tracked && (!Settings.autoTrack || open.excluded)) return
        val capture = open.snapshot() ?: return
        if (tracked) open.stash.update(capture) else track(open, capture)
        Session.changed(open.stash)
    }
}

internal fun BlockPos.toPoint() = BlockPoint(x, y, z)
