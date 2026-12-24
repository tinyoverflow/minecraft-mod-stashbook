package io.github.tinyoverflow.stashbook

import io.github.tinyoverflow.stashbook.client.ContainerWatch
import io.github.tinyoverflow.stashbook.core.StorageKind
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext

/** Baut erfasste Behälter ab und prüft, was das Buch vergisst. */
class PresenceGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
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
        }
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
