package me.tinyoverflow.stashbook.client

import me.tinyoverflow.stashbook.core.Arrival
import me.tinyoverflow.stashbook.core.Stash
import me.tinyoverflow.stashbook.core.WorldKey
import net.fabricmc.loader.api.FabricLoader
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.components.toasts.SystemToast
import net.minecraft.network.chat.Component

/** Empfängt Änderungen, die der Spieler im Buch vornimmt. */
interface BookHost {
    fun changed(stash: Stash)

    /** Der Bestand wurde geleert, auf der Festplatte soll nichts davon bleiben. */
    fun wiped(stash: Stash)
}

/** Für ein Buch, das nichts speichert. */
object NoHost : BookHost {
    override fun changed(stash: Stash) = Unit
    override fun wiped(stash: Stash) = Unit
}

/** Der Bestand des Servers, auf dem der Spieler gerade ist. Nur auf dem Render-Thread benutzen. */
object Session : BookHost {
    private val store = StashStore(FabricLoader.getInstance().gameDir.resolve("stashbook").resolve("servers")) {
        Minecraft.getInstance().execute { hint("stashbook.store.failed") }
    }
    private var server: String? = null

    var stash: Stash? = null
        private set

    /** Zählt jede Änderung am Bestand. */
    var changes = 0
        private set

    fun arrive(world: WorldKey, arrival: Arrival, levels: List<String>) {
        val current = stash?.takeIf { server == world.server } ?: load(world.server)
        PresenceCheck.reset()
        ContainerWatch.forgetClick()
        val expired = current.arrive(world, arrival, levels)
        if (expired.isNotEmpty()) StashbookClient.LOGGER.info("Abgelaufene Welten gelöscht: {}", expired.map { it.dimension })
        changed(current)
    }

    private fun load(server: String): Stash {
        val (state, problem) = store.load(server)
        when (problem) {
            StashStore.Problem.BACKUP_USED -> hint("stashbook.store.backup")
            StashStore.Problem.UNREADABLE -> hint("stashbook.store.unreadable")
            StashStore.Problem.NEWER_VERSION -> hint("stashbook.store.newer")
            null -> Unit
        }
        this.server = server
        return Stash(state).also { stash = it }
    }

    /** Nach jeder Änderung aufrufen. [stash] kann auch ein gerade verlassener Bestand sein, dann eilt es. */
    override fun changed(stash: Stash) {
        changes++
        store.saveLater(stash.state)
        Sorting.stockChanged()
        if (stash !== this.stash) store.flush()
    }

    override fun wiped(stash: Stash) {
        store.delete(stash.state.server)
        changed(stash)
    }

    fun leave() {
        Marker.clear()
        Sorting.stop()
        stash = null
        server = null
        changes++
        store.flush()
    }

    fun flush() = store.flush()

    fun hint(key: String) = SystemToast.add(
        Minecraft.getInstance().gui.toastManager(), SystemToast.SystemToastId.PERIODIC_NOTIFICATION,
        Component.translatable("stashbook.title"), Component.translatable(key),
    )
}
