package io.github.tinyoverflow.stashbook.client

import io.github.tinyoverflow.stashbook.core.Absence
import io.github.tinyoverflow.stashbook.core.StorageKind
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.core.BlockPos
import net.minecraft.world.level.chunk.status.ChunkStatus

/** Sieht einmal je Sekunde nach, ob bekannte Behälter noch stehen. Sucht nie nach unbekannten. */
object PresenceCheck {
    private const val TICKS = 20

    /** Manche Server verbergen ferne Truhen vor X-Ray-Mods. Aus der Nähe ist die Auskunft verlässlich. */
    private const val NEARBY_BLOCKS = 32.0

    private val absence = Absence()
    private var ticks = 0

    fun register() = ClientTickEvents.END_CLIENT_TICK.register { client -> if (++ticks % TICKS == 0) check(client) }

    fun reset() = absence.reset()

    private fun check(client: Minecraft) {
        val level = client.level ?: return
        val player = client.player ?: return
        val stash = Session.stash ?: return
        val world = WorldProbe.current?.takeIf { it.dimension == level.dimension().identifier().toString() } ?: return

        val present = buildMap {
            for ((place, enderExpected) in stash.placesIn(world)) {
                val pos = BlockPos(place.pos.x, place.pos.y, place.pos.z)
                // hasChunk() antwortet auf dem Client immer mit Ja.
                val chunk = level.chunkSource.getChunk(pos.x shr 4, pos.z shr 4, ChunkStatus.FULL, false) ?: continue
                val kind = storageKind(chunk.getBlockState(pos))
                put(place, kind != null && (kind == StorageKind.ENDER_CHEST) == enderExpected)
            }
        }
        val nearby = present.keys.filterTo(HashSet()) {
            player.blockPosition().closerThan(BlockPos(it.pos.x, it.pos.y, it.pos.z), NEARBY_BLOCKS)
        }
        val verdict = absence.check(present, System.currentTimeMillis(), nearby, stash::countAt)
        if (verdict.wrongWorld) Session.hint("stashbook.wrong_world")
        if (verdict.remove.isEmpty()) return
        verdict.remove.forEach(stash::removePlace)
        Session.changed(stash)
    }
}
