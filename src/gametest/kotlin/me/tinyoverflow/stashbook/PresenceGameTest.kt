package me.tinyoverflow.stashbook

import me.tinyoverflow.stashbook.client.ContainerWatch
import me.tinyoverflow.stashbook.client.Notices
import me.tinyoverflow.stashbook.client.storageKind
import me.tinyoverflow.stashbook.core.StorageKind
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction

/** Baut erfasste Behälter ab und prüft, was das Buch vergisst. */
class PresenceGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.useGerman()
        context.worldBuilder().create().use { game ->
            context.platform(game)
            context.place(game, 2, 0, "minecraft:chest[facing=west,type=right]")
            context.place(game, 2, 1, "minecraft:chest[facing=west,type=left]")
            context.place(game, -2, 0, "minecraft:barrel")
            context.place(game, 0, 2, "minecraft:ender_chest")
            context.place(game, 0, -2, "minecraft:chest")
            for ((x, z) in listOf(2 to 0, -2 to 0, 0 to 2, 0 to -2)) track(context, x, z)
            context.onClient { check(tracked.size == 4) { "Erfasst: $tracked" } }

            context.place(game, 0, -2, "minecraft:air")
            context.waitTicks(40)
            context.onClient { check(tracked.size == 4) { "Zu früh entfernt" } }
            waitUntilGone(context)
            context.onClient { check(tracked.size == 3) { "Truhe noch da: $tracked" } }

            context.place(game, -2, 0, "minecraft:stone")
            context.place(game, 0, 2, "minecraft:air")
            context.place(game, 2, 1, "minecraft:air")
            waitUntilGone(context)
            context.onClient {
                check(tracked.map { it.kind }.toSet() == setOf(StorageKind.LARGE_CHEST, StorageKind.ENDER_CHEST)) { "Bestand: $tracked" }
                check(tracked.first { it.kind == StorageKind.LARGE_CHEST }.places.single().pos.z == 0) { "Hälfte: $tracked" }
                check(tracked.first { it.kind == StorageKind.ENDER_CHEST }.places.isEmpty()) { "Endertruhe: $tracked" }
            }
            context.place(game, 2, 0, "minecraft:air")
            waitUntilGone(context)
            context.onClient { check(tracked.single().kind == StorageKind.ENDER_CHEST) { "Bestand: $tracked" } }
            unseen(context, game)
            brokenByPlayer(context, game)
        }
    }

    /** Selbst abgebaute Behälter verschwinden sofort, aber erst wenn der Server zustimmt. */
    private fun brokenByPlayer(context: ClientGameTestContext, game: TestSingleplayerContext) {
        var protect = true
        PlayerBlockBreakEvents.BEFORE.register { _, _, _, _, _ -> !protect }
        game.server.runCommand("gamemode creative @a")
        context.place(game, 2, 0, "minecraft:chest[facing=west,type=right]")
        context.place(game, 2, 1, "minecraft:chest[facing=west,type=left]")
        track(context, 2, 0)
        context.waitFor { it.player!!.isCreative }

        breakBlock(context, 0)
        context.onClient {
            check(storageKind(it.level!!.getBlockState(BlockPos(2, FLOOR, 0))) != null) { "Truhe ist nicht geschützt" }
            check(tracked.last().places.size == 2) { "Geschützte Truhe entfernt: $tracked" }
        }
        protect = false
        breakBlock(context, 0)
        context.onClient { check(tracked.last().places.single().pos.z == 1) { "Hälfte noch da: $tracked" } }
        breakBlock(context, 1)
        context.onClient { check(tracked.single().kind == StorageKind.ENDER_CHEST) { "Nicht sofort entfernt: $tracked" } }
        context.expectToast(Notices.CONTAINERS, "Aus dem Buch entfernt: Große Truhe")
    }

    private fun breakBlock(context: ClientGameTestContext, z: Int) {
        context.onClient { it.gameMode!!.startDestroyBlock(BlockPos(2, FLOOR, z), Direction.UP) }
        context.waitTicks(5)
    }

    /** Manche Server verbergen Truhen, die der Spieler nicht sehen kann. Dann zählt ihr Fehlen nicht. */
    private fun unseen(context: ClientGameTestContext, game: TestSingleplayerContext) {
        context.place(game, 0, -4, "minecraft:chest")
        track(context, 0, -4)
        context.onClient { it.player!!.yRot = 0f }
        context.place(game, 0, -4, "minecraft:air")
        waitUntilGone(context)
        context.onClient { check(tracked.size == 2) { "Hinter dem Rücken entfernt" } }
        context.place(game, 0, -3, "minecraft:stone")
        context.onClient { it.player!!.yRot = 180f }
        waitUntilGone(context)
        context.onClient { check(tracked.size == 2) { "Hinter einer Wand entfernt" } }
        context.place(game, 0, -3, "minecraft:air")
        waitUntilGone(context)
        context.onClient { check(tracked.size == 1) { "Trotz freier Sicht noch da: $tracked" } }
    }

    private fun track(context: ClientGameTestContext, x: Int, z: Int) {
        context.openAt(x, z)
        context.onClient { ContainerWatch.toggle(checkNotNull(ContainerWatch.active)) }
        context.closeContainer()
    }

    /** Die Frist läuft in echter Zeit, Ticks können im Test schneller vergehen. */
    private fun waitUntilGone(context: ClientGameTestContext) {
        val end = System.currentTimeMillis() + 6500
        while (System.currentTimeMillis() < end) context.waitTick()
        context.waitTicks(25)
    }
}
