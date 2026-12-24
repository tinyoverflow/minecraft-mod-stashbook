package io.github.tinyoverflow.stashbook.client

import io.github.tinyoverflow.stashbook.core.StashState
import net.minecraft.nbt.NbtAccounter
import net.minecraft.nbt.NbtIo
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Eine Datei je Server. Geschrieben wird im Hintergrund über eine temporäre Datei, die vorige Fassung bleibt als
 * Sicherung. Unlesbares wird umbenannt, nie überschrieben.
 */
class StashStore(private val folder: Path, private val onWriteError: () -> Unit = {}) {
    enum class Problem { BACKUP_USED, UNREADABLE, NEWER_VERSION }

    data class LoadResult(val state: StashState, val problem: Problem?)

    private val writer = Executors.newSingleThreadScheduledExecutor { Thread(it, "Stashbook-Speicher").apply { isDaemon = true } }
    private val lock = Any()
    private val pending = LinkedHashMap<String, StashState>()

    /** Server, deren Datei diese Fassung der Mod nicht anfassen darf. */
    private val readOnly = HashSet<String>()

    fun load(server: String): LoadResult {
        flush()
        val file = file(server)
        val backup = backup(file)
        if (!Files.exists(file) && !Files.exists(backup)) return LoadResult(StashState(server), null)
        try {
            if (Files.exists(file)) return LoadResult(read(file), null)
        } catch (e: StashNbt.NewerVersion) {
            return refuse(server, e)
        } catch (e: Exception) {
            StashbookClient.LOGGER.error("Bestand ist beschädigt: {}", file, e)
            if (!setAside(file)) synchronized(lock) { readOnly += server }
        }
        try {
            if (Files.exists(backup)) return LoadResult(read(backup), Problem.BACKUP_USED)
        } catch (e: StashNbt.NewerVersion) {
            return refuse(server, e)
        } catch (e: Exception) {
            StashbookClient.LOGGER.error("Sicherung ist beschädigt: {}", backup, e)
            setAside(backup)
        }
        return LoadResult(StashState(server), Problem.UNREADABLE)
    }

    private fun refuse(server: String, e: StashNbt.NewerVersion): LoadResult {
        StashbookClient.LOGGER.error("Bestand stammt aus einer neueren Fassung von Stashbook", e)
        synchronized(lock) { readOnly += server }
        return LoadResult(StashState(server), Problem.NEWER_VERSION)
    }

    fun saveLater(state: StashState) {
        synchronized(lock) {
            if (state.server in readOnly) return
            val waiting = pending.put(state.server, state) != null
            if (!waiting) writer.schedule(::writePending, DELAY_SECONDS, TimeUnit.SECONDS)
        }
    }

    /** Löscht Datei, Sicherung und beiseitegelegte Fassungen. Noch nicht Geschriebenes verfällt. */
    fun delete(server: String) {
        synchronized(lock) {
            if (server in readOnly) return
            pending -= server
        }
        writer.submit {
            try {
                val name = file(server).fileName.toString()
                if (Files.isDirectory(folder)) Files.list(folder).use { files ->
                    files.filter { it.fileName.toString().startsWith(name) }.forEach(Files::delete)
                }
            } catch (e: Exception) {
                StashbookClient.LOGGER.error("Bestand konnte nicht gelöscht werden: {}", file(server), e)
                onWriteError()
            }
        }.get()
    }

    /** Schreibt sofort alles Ausstehende und wartet darauf. */
    fun flush() {
        if (synchronized(lock) { pending.isEmpty() }) writer.submit {}.get() else writer.submit(::writePending).get()
    }

    private fun writePending() {
        val states = synchronized(lock) { pending.values.toList().also { pending.clear() } }
        for (state in states) {
            try {
                write(state)
            } catch (e: Exception) {
                StashbookClient.LOGGER.error("Bestand konnte nicht gespeichert werden: {}", file(state.server), e)
                onWriteError()
            }
        }
    }

    private fun write(state: StashState) {
        Files.createDirectories(folder)
        val file = file(state.server)
        val temporary = file.resolveSibling("${file.fileName}.tmp")
        NbtIo.writeCompressed(StashNbt.write(state), temporary)
        if (Files.exists(file)) Files.copy(file, backup(file), REPLACE_EXISTING)
        Files.move(temporary, file, ATOMIC_MOVE, REPLACE_EXISTING)
    }

    private fun read(file: Path): StashState = StashNbt.read(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()))

    private fun setAside(file: Path): Boolean = try {
        Files.move(file, file.resolveSibling("${file.fileName}.broken-${System.currentTimeMillis()}"))
        true
    } catch (e: IOException) {
        StashbookClient.LOGGER.error("Beschädigte Datei konnte nicht umbenannt werden: {}", file, e)
        false
    }

    private fun backup(file: Path): Path = file.resolveSibling("${file.fileName}.bak")

    private fun file(server: String): Path {
        val readable = server.lowercase().replace(Regex("[^a-z0-9.-]+"), "_").take(40)
        val hash = MessageDigest.getInstance("SHA-256").digest(server.toByteArray()).take(4).joinToString("") { "%02x".format(it) }
        return folder.resolve("$readable-$hash.dat")
    }

    private companion object {
        const val DELAY_SECONDS = 2L
    }
}
