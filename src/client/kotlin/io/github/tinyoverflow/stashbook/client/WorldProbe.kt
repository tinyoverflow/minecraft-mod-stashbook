package io.github.tinyoverflow.stashbook.client

import io.github.tinyoverflow.stashbook.core.Arrival
import io.github.tinyoverflow.stashbook.core.WorldKey
import io.github.tinyoverflow.stashbook.core.WorldTrace
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.network.protocol.game.CommonPlayerSpawnInfo
import net.minecraft.resources.ResourceKey
import net.minecraft.world.level.Level
import net.minecraft.world.level.storage.LevelResource
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.time.Instant

/** Merkt sich die aktuelle Welt und schreibt jede Ankunft lokal in `stashbook/worlds.tsv`. Sendet nichts. */
object WorldProbe {
    private var last: WorldTrace? = null

    /** ID des zuletzt angewählten Realms. Gilt nur, solange die Verbindung wirklich ein Realm ist. */
    @JvmStatic
    var realm: Long = 0

    val current: WorldKey? get() = last?.key
    val file: Path get() = FabricLoader.getInstance().gameDir.resolve("stashbook").resolve("worlds.tsv")

    @JvmStatic
    fun record(arrival: Arrival, spawn: CommonPlayerSpawnInfo, levels: Set<ResourceKey<Level>>?) {
        val client = Minecraft.getInstance()
        val trace = WorldTrace(
            time = Instant.now(),
            arrival = arrival,
            key = WorldKey(serverId(client), spawn.dimension().identifier().toString(), spawn.seed()),
            dimensionType = spawn.dimensionType().unwrapKey().map { it.identifier().toString() }.orElse("?"),
            // Nur das Login-Paket nennt die Weltenliste, danach gilt sie weiter.
            levels = levels?.map { it.identifier().toString() }?.sorted() ?: last?.levels.orEmpty(),
            brand = client.connection?.serverBrand(),
            note = null,
        )
        last = trace
        append(trace)
        Session.arrive(trace.key, arrival, trace.levels)
    }

    /** Schreibt die aktuelle Welt noch einmal mit [note]. `false`, wenn das nicht möglich war. */
    fun annotate(note: String): Boolean {
        val trace = last ?: return false
        return append(trace.copy(time = Instant.now(), note = note))
    }

    fun clear() {
        last = null
    }

    private fun serverId(client: Minecraft): String {
        val local = client.singleplayerServer
        if (local != null) return "singleplayer:" + local.getWorldPath(LevelResource.ROOT).normalize().fileName
        val server = client.currentServer ?: return "unknown"
        return when {
            server.isRealm -> "realm:$realm"
            // Im LAN wechselt der Port bei jedem Öffnen der Welt.
            server.isLan -> "lan:${server.name}"
            else -> server.ip.trim().lowercase()
        }
    }

    private fun append(trace: WorldTrace): Boolean = try {
        Files.createDirectories(file.parent)
        Files.writeString(file, trace.toLine() + "\n", StandardOpenOption.CREATE, StandardOpenOption.APPEND)
        true
    } catch (e: IOException) {
        StashbookClient.LOGGER.error("Weltdiagnose konnte nicht geschrieben werden: {}", file, e)
        false
    }
}
