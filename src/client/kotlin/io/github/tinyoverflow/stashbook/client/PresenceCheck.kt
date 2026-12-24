package io.github.tinyoverflow.stashbook.client

import io.github.tinyoverflow.stashbook.core.Absence
import io.github.tinyoverflow.stashbook.core.Place
import io.github.tinyoverflow.stashbook.core.StorageKind
import io.github.tinyoverflow.stashbook.mixin.BlockPredictionAccessor
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.minecraft.client.Minecraft
import net.minecraft.client.player.LocalPlayer
import net.minecraft.core.BlockPos
import net.minecraft.world.level.ClipContext
import net.minecraft.world.level.chunk.status.ChunkStatus
import net.minecraft.world.phys.HitResult
import net.minecraft.world.phys.Vec3

/** Vergisst abgebaute Behälter sofort und sieht einmal je Sekunde nach, ob die übrigen noch stehen. Sucht nie nach unbekannten. */
object PresenceCheck {
    private const val TICKS = 20

    // Manche Server verbergen Truhen vor X-Ray-Mods, bis der Spieler nah genug ist und sie sehen kann.
    private const val VISIBLE_BLOCKS = 8.0
    private const val BESIDE_BLOCKS = 3.0
    private const val VIEW_COSINE = 0.85

    private val absence = Absence()
    private var ticks = 0

    /** Vom Spieler abgebaute Orte mit der Nummer, unter der der Server den Abbau bestätigt. */
    private val broken = HashMap<Place, Int>()

    fun register() {
        ClientTickEvents.END_CLIENT_TICK.register { client -> if (++ticks % TICKS == 0) check(client) }
        ClientPlayerBlockBreakEvents.AFTER.register { level, _, pos, _ ->
            val world = WorldProbe.current ?: return@register
            val place = Place(world, pos.toPoint())
            if (Session.stash?.placesIn(world)?.containsKey(place) != true) return@register
            broken[place] = (level as BlockPredictionAccessor).blockStatePredictionHandler.currentSequence()
        }
    }

    fun reset() {
        absence.reset()
        broken.clear()
    }

    /** Lehnt der Server den Abbau ab, steht der Block jetzt schon wieder da. */
    @JvmStatic
    fun breakConfirmed(sequence: Int) {
        val confirmed = broken.filterValues { it <= sequence }.keys
        if (confirmed.isEmpty()) return
        broken -= confirmed
        val level = Minecraft.getInstance().level ?: return
        val stash = Session.stash ?: return
        val gone = confirmed.filter { storageKind(level.getBlockState(BlockPos(it.pos.x, it.pos.y, it.pos.z))) == null }
        if (gone.isEmpty()) return
        gone.forEach(stash::removePlace)
        Session.changed(stash)
    }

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
        val visible = present.keys.filterTo(HashSet()) { !present.getValue(it) && canSee(player, BlockPos(it.pos.x, it.pos.y, it.pos.z)) }
        val verdict = absence.check(present, System.currentTimeMillis(), visible, stash::countAt)
        if (verdict.wrongWorld) Session.hint("stashbook.wrong_world")
        if (verdict.remove.isEmpty()) return
        verdict.remove.forEach(stash::removePlace)
        Session.changed(stash)
    }

    /** Nah, ungefähr in Blickrichtung oder direkt daneben, und ohne Block dazwischen. */
    private fun canSee(player: LocalPlayer, pos: BlockPos): Boolean {
        val eye = player.eyePosition
        val target = Vec3.atCenterOf(pos)
        val distance = eye.distanceTo(target)
        if (distance > VISIBLE_BLOCKS) return false
        if (distance > BESIDE_BLOCKS && target.subtract(eye).normalize().dot(player.lookAngle) < VIEW_COSINE) return false
        val hit = player.level().clip(ClipContext(eye, target, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player))
        return hit.type == HitResult.Type.MISS || hit.blockPos == pos
    }
}
