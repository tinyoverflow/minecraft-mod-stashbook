package io.github.tinyoverflow.stashbook

import io.github.tinyoverflow.stashbook.client.ContainerWatch
import io.github.tinyoverflow.stashbook.client.ItemTraits
import io.github.tinyoverflow.stashbook.client.Session
import io.github.tinyoverflow.stashbook.client.StashStore
import io.github.tinyoverflow.stashbook.client.WorldProbe
import io.github.tinyoverflow.stashbook.core.Arrival
import io.github.tinyoverflow.stashbook.core.Capture
import io.github.tinyoverflow.stashbook.core.ItemCount
import io.github.tinyoverflow.stashbook.core.ItemKey
import io.github.tinyoverflow.stashbook.core.StorageKind
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.fabricmc.fabric.api.event.player.UseBlockCallback
import net.fabricmc.fabric.api.event.player.UseEntityCallback
import net.fabricmc.fabric.api.event.player.UseItemCallback
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.ContainerScreen
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.Registries
import net.minecraft.network.chat.Component
import net.minecraft.world.InteractionHand
import net.minecraft.world.inventory.ChestMenu
import net.minecraft.world.inventory.ContainerInput
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.ItemStackTemplate
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.BundleContents
import net.minecraft.world.item.component.ItemContainerContents
import net.minecraft.world.item.enchantment.Enchantments
import net.minecraft.world.level.Level
import net.minecraft.world.phys.EntityHitResult

/** Öffnet echte Behälter und prüft, was die Mod erkennt. */
class CaptureGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.worldBuilder().create().use { game ->
            context.platform(game)
            storageBlocks(context, game)
            otherBlocks(context, game)
            names(context, game)
            foreignMenus(context, game)
            closedBeforeContent(context, game)
            contentOnClose(context, game)
            context.onClient(::traits)
            worldChange(context, game)
        }
    }

    private fun snapshot(context: ClientGameTestContext): Capture =
        context.computeOnClient<Capture, RuntimeException> { checkNotNull(ContainerWatch.active?.snapshot()) { "Behälter nicht erkannt" } }

    private fun storageBlocks(context: ClientGameTestContext, game: TestSingleplayerContext) {
        val blocks = mapOf(
            "chest" to StorageKind.CHEST, "trapped_chest" to StorageKind.CHEST, "waxed_oxidized_copper_chest" to StorageKind.CHEST,
            "barrel" to StorageKind.BARREL, "red_shulker_box" to StorageKind.SHULKER_BOX, "ender_chest" to StorageKind.ENDER_CHEST,
        )
        for ((block, kind) in blocks) {
            context.place(game, 2, 0, "minecraft:$block")
            context.openAt(2, 0)
            val seen = snapshot(context)
            check(seen.kind == kind && seen.size == 27 && seen.otherHalf == null) { "$block: $seen" }
            check(seen.place.pos.x == 2 && seen.place.world.dimension == "minecraft:overworld") { "$block: ${seen.place}" }
            check(seen.name == null) { "$block hat den Namen ${seen.name}" }
            context.closeContainer()
            context.onClient { check(ContainerWatch.active == null) { "$block nach dem Schließen noch offen" } }
        }
        context.place(game, 2, 0, "minecraft:chest[facing=west,type=right]")
        context.place(game, 2, 1, "minecraft:chest[facing=west,type=left]")
        for ((z, other) in listOf(0 to 1, 1 to 0)) {
            context.openAt(2, z)
            val large = snapshot(context)
            check(large.kind == StorageKind.LARGE_CHEST && large.size == 54) { "Große Truhe: $large" }
            check(large.place.pos.z == z && large.otherHalf?.z == other) { "Hälften: $large" }
            context.closeContainer()
        }
        context.place(game, 2, 1, "minecraft:air")
        context.place(game, 2, 0, "minecraft:air")
    }

    private fun otherBlocks(context: ClientGameTestContext, game: TestSingleplayerContext) {
        for (block in listOf("furnace", "hopper", "dropper")) {
            context.place(game, 2, 0, "minecraft:$block")
            context.openAt(2, 0)
            context.onClient { check(ContainerWatch.active == null) { "$block gilt als Lager" } }
            context.closeContainer()
        }
    }

    private fun names(context: ClientGameTestContext, game: TestSingleplayerContext) {
        for ((title, name) in mapOf("Quarzlager" to "Quarzlager", "\uE001" to null)) {
            context.place(game, 2, 0, "minecraft:air")
            context.place(game, 2, 0, "minecraft:chest{CustomName:\"$title\"}")
            context.openAt(2, 0)
            val seen = snapshot(context).name
            check(seen == name) { "Titel $title wird zu $seen" }
            context.closeContainer()
        }
    }

    private fun showMenu(client: Minecraft, rows: Int) {
        val inventory = client.player!!.inventory
        val menu = if (rows == 3) ChestMenu.threeRows(77, inventory) else ChestMenu.sixRows(77, inventory)
        client.player!!.containerMenu = menu
        client.gui.setScreen(ContainerScreen(menu, inventory, Component.literal("Menü")))
    }

    /** Meldet nur den Klick, ohne dass der Server davon erfährt. */
    private fun clickOnly(client: Minecraft) {
        UseBlockCallback.EVENT.invoker().interact(client.player!!, client.level!!, InteractionHand.MAIN_HAND, hitAt(2, 0))
    }

    private fun foreignMenus(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.place(game, 2, 0, "minecraft:chest")
        context.onClient { client ->
            showMenu(client, rows = 3)
            check(ContainerWatch.active == null) { "Menü ohne Klick gilt als Behälter" }
            client.gui.setScreen(null)
            clickOnly(client)
            showMenu(client, rows = 6)
            check(ContainerWatch.active == null) { "Menü mit fremder Größe gilt als Behälter" }
            client.gui.setScreen(null)
            showMenu(client, rows = 3)
            check(ContainerWatch.active == null) { "Alter Klick wirkt noch" }
            client.gui.setScreen(null)
            val player = client.player!!
            val later = mapOf<String, () -> Unit>(
                "Klick auf ein Wesen" to { UseEntityCallback.EVENT.invoker().interact(player, client.level!!, InteractionHand.MAIN_HAND, player, EntityHitResult(player)) },
                "Benutzen eines Items" to { UseItemCallback.EVENT.invoker().interact(player, client.level!!, InteractionHand.MAIN_HAND) },
                "Weltwechsel" to { WorldProbe.current!!.let { Session.arrive(it, Arrival.RESPAWN, emptyList()) } },
            )
            for ((name, action) in later) {
                clickOnly(client)
                action()
                showMenu(client, rows = 3)
                check(ContainerWatch.active == null) { "$name: Alter Klick wirkt noch" }
                client.gui.setScreen(null)
            }
        }
        context.waitTicks(2)
    }

    private fun closedBeforeContent(context: ClientGameTestContext, game: TestSingleplayerContext) {
        fill(context, game)
        context.onClient { client ->
            clickOnly(client)
            showMenu(client, rows = 3)
            check(ContainerWatch.active != null && ContainerWatch.active?.snapshot() == null) { "Leerer Inhalt gilt als echt" }
            client.gui.setScreen(null)
            check(tracked.single().slots.size == 2) { "Inhalt überschrieben: ${tracked.single()}" }
        }
        context.waitTicks(2)
    }

    /** Truhe mit Steinen und Diamanten, einmal von Hand erfasst. */
    private fun fill(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.place(game, 2, 0, "minecraft:air")
        context.place(game, 2, 0, "minecraft:chest{Items:[{Slot:0b,id:\"minecraft:stone\",count:5},{Slot:26b,id:\"minecraft:diamond\",count:3}]}")
        context.openAt(2, 0)
        context.onClient { Session.stash!!.track(ContainerWatch.active!!.snapshot()!!) }
        context.closeContainer()
        context.onClient {
            val slots = tracked.single().slots
            check(slots.map { it.slot to it.count } == listOf(0 to 5, 26 to 3)) { "Plätze: $slots" }
            check(slots.all { it.data != null }) { "Item-Daten fehlen" }
        }
    }

    private fun contentOnClose(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.openAt(2, 0)
        context.onClient {
            val player = it.player!!
            it.gameMode!!.handleContainerInput(player.containerMenu.containerId, 0, 0, ContainerInput.QUICK_MOVE, player)
        }
        context.waitTicks(3)
        context.closeContainer()
        context.onClient { check(tracked.single().slots.map { it.item.id } == listOf("minecraft:diamond")) { "Stand: ${tracked.single()}" } }
    }

    private fun traits(client: Minecraft) {
        val registries = client.connection!!.registryAccess()
        fun book(level: Int) = ItemStack(Items.ENCHANTED_BOOK).also {
            it.enchant(registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), level)
        }
        val renamed = ItemStack(Items.LAPIS_LAZULI).apply { set(DataComponents.CUSTOM_NAME, Component.literal("Mana")) }
        check(ItemTraits.key(renamed) == ItemKey("minecraft:lapis_lazuli")) { "${ItemTraits.key(renamed)}" }
        check(ItemTraits.key(book(1)) == ItemTraits.key(book(1)) && ItemTraits.key(book(1)) != ItemTraits.key(book(2))) { "Bücher" }
        val special = ItemStack(Items.PAPER).apply { set(DataComponents.ITEM_MODEL, net.minecraft.resources.Identifier.parse("x:karte")) }
        check(ItemTraits.key(special) != ItemTraits.key(ItemStack(Items.PAPER))) { "Eigenes Modell" }

        val bundle = ItemStack(Items.BUNDLE)
        bundle.set(DataComponents.BUNDLE_CONTENTS, BundleContents(listOf(ItemStackTemplate(Items.DIAMOND, 5))))
        val box = ItemStack(Items.SHULKER_BOX)
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(listOf(ItemStack(Items.DIAMOND, 2), bundle)))
        val found = ItemTraits.contents(box).toSet()
        check(found == setOf(ItemCount(ItemKey("minecraft:diamond"), 7), ItemCount(ItemKey("minecraft:bundle"), 1))) { "Inhalt: $found" }
    }

    private fun worldChange(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.openAt(2, 0)
        context.onClient {
            check(tracked.single().slots.size == 1) { "Vorher: ${tracked.single()}" }
            val player = it.player!!
            it.gameMode!!.handleContainerInput(player.containerMenu.containerId, 26, 0, ContainerInput.QUICK_MOVE, player)
        }
        context.waitTicks(3)
        game.server.runCommand("execute in minecraft:the_nether run tp @a 0 100 0")
        context.waitFor { it.level?.dimension() == Level.NETHER && it.gui.screen() == null }
        context.waitTicks(5)
        context.onClient {
            check(ContainerWatch.active == null) { "Behälter nach Weltwechsel noch offen" }
            check(tracked.single().places.single().world.dimension == "minecraft:overworld") { "Welt: ${tracked.single()}" }
            check(tracked.single().slots.isEmpty()) { "Inhalt: ${tracked.single()}" }
        }
        savedAfterLeaving(context)
    }

    /** Beim Beenden des Spiels schließt die Truhe erst nach dem Verlassen des Servers. */
    private fun savedAfterLeaving(context: ClientGameTestContext) = context.onClient {
        val stash = Session.stash!!
        val server = stash.state.server
        Session.leave()
        stash.untrack(stash.state.containers.single().id)
        Session.changed(stash)
        val folder = FabricLoader.getInstance().gameDir.resolve("stashbook").resolve("servers")
        check(StashStore(folder).load(server).state.containers.isEmpty()) { "Letzte Änderung fehlt in der Datei" }
    }
}
