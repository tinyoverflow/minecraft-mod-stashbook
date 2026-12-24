package io.github.tinyoverflow.stashbook

import io.github.tinyoverflow.stashbook.client.Session
import io.github.tinyoverflow.stashbook.core.StoredContainer
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen
import net.minecraft.core.BlockPos
import net.minecraft.core.Direction
import net.minecraft.world.InteractionHand
import net.minecraft.world.phys.BlockHitResult
import net.minecraft.world.phys.Vec3

/** Höhe der Testplattform. Der Spieler steht auf 0/0, Behälter kommen daneben. */
internal const val FLOOR = 100

internal val tracked: List<StoredContainer> get() = checkNotNull(Session.stash) { "Kein Bestand geladen" }.state.containers

internal fun ClientGameTestContext.platform(game: TestSingleplayerContext, dimension: String = "minecraft:overworld") {
    game.server.runCommand("execute in $dimension run forceload add 0 0")
    game.server.runCommand("execute in $dimension run fill -5 ${FLOOR - 1} -5 5 ${FLOOR - 1} 5 minecraft:stone")
    game.server.runCommand("execute in $dimension run fill -5 $FLOOR -5 5 ${FLOOR + 3} 5 minecraft:air")
    game.server.runCommand("execute in $dimension run tp @a 0.5 $FLOOR 0.5")
    waitFor { it.player != null && it.level!!.dimension().identifier().toString() == dimension && it.player!!.blockPosition() == BlockPos(0, FLOOR, 0) }
    waitTicks(5)
}

internal fun ClientGameTestContext.place(game: TestSingleplayerContext, x: Int, z: Int, block: String) {
    game.server.runCommand("execute as @p at @s run setblock $x $FLOOR $z $block")
    waitTicks(3)
}

internal fun hitAt(x: Int, z: Int) = BlockPos(x, FLOOR, z).let { BlockHitResult(Vec3.atCenterOf(it), Direction.UP, it, false) }

internal fun rightClick(client: Minecraft, x: Int, z: Int) {
    client.gameMode!!.useItemOn(client.player!!, InteractionHand.MAIN_HAND, hitAt(x, z))
}

/** Klickt den Block wirklich an und wartet auf Ansicht und Inhalt. */
internal fun ClientGameTestContext.openAt(x: Int, z: Int) {
    onClient { rightClick(it, x, z) }
    waitFor { it.gui.screen() is AbstractContainerScreen<*> }
    waitTicks(3)
}

internal fun ClientGameTestContext.closeContainer() {
    onClient { it.gui.screen()!!.onClose() }
    waitFor { it.gui.screen() == null }
    waitTicks(2)
}
