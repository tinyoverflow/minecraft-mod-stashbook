package io.github.tinyoverflow.stashbook

import io.github.tinyoverflow.stashbook.client.WorldProbe
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.minecraft.world.level.Level
import java.nio.file.Files

/** Betritt eine Welt, wechselt in den Nether und prüft die Diagnosedatei. */
class WorldProbeGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        Files.deleteIfExists(WorldProbe.file)
        context.worldBuilder().create().use { game ->
            game.server.runCommand("execute in minecraft:the_nether run tp @a 0 100 0")
            context.waitFor { it.level?.dimension() == Level.NETHER }
            context.runOnClient<RuntimeException> { it.connection!!.sendCommand("stashbook world Test") }
            context.waitTick()

            val rows = Files.readAllLines(WorldProbe.file).map { it.split("\t") }
            check(rows.size == 3) { "3 Zeilen erwartet: $rows" }
            check(rows.map { it[1] } == listOf("LOGIN", "RESPAWN", "RESPAWN")) { "Ankunft: $rows" }
            check(rows.map { it[3] } == listOf("minecraft:overworld", "minecraft:the_nether", "minecraft:the_nether")) { "Dimension: $rows" }
            check(rows.map { it[4] }.distinct().size == 1) { "Seed-Hash: $rows" }
            check(rows.all { it[2].startsWith("singleplayer:") && it[2].length > "singleplayer:".length }) { "Server: $rows" }
            check(rows.map { it[8] } == listOf("-", "-", "Test")) { "Notiz: $rows" }
        }
        context.runOnClient<RuntimeException> { check(WorldProbe.current == null) { "Welt nach dem Verlassen noch gesetzt" } }
    }
}
