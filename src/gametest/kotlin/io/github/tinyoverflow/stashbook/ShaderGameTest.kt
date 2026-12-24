package io.github.tinyoverflow.stashbook

import io.github.tinyoverflow.stashbook.client.ContainerWatch
import io.github.tinyoverflow.stashbook.client.Marker
import io.github.tinyoverflow.stashbook.client.Session
import io.github.tinyoverflow.stashbook.client.Settings
import io.github.tinyoverflow.stashbook.core.Hit
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.loader.api.FabricLoader
import java.nio.file.Path
import javax.imageio.ImageIO
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.io.path.extension
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.math.abs

/** Zählt Bildpunkte in der Farbe des Umrisses. Nach dem Shader gezeichnet ist sie unverfälscht. */
fun checkOutline(screenshot: Path, visible: Boolean) {
    val image = ImageIO.read(screenshot.toFile())
    val count = (0 until image.height).sumOf { y ->
        (0 until image.width).count { x ->
            val color = image.getRGB(x, y)
            abs((color shr 16 and 255) - 0xff) < 4 && abs((color shr 8 and 255) - 0xc8) < 4 && abs((color and 255) - 0x3d) < 4
        }
    }
    check(if (visible) count > 500 else count == 0) { "${screenshot.name}: $count Bildpunkte vom Umriss" }
}

/**
 * Markierung mit Iris und echten Shadern. Läuft nur, wenn Iris geladen ist und
 * STASHBOOK_TEST_SHADERS auf einen Ordner mit Shader-Zips zeigt.
 */
class ShaderGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        val folder = System.getenv("STASHBOOK_TEST_SHADERS") ?: return
        check(FabricLoader.getInstance().isModLoaded("iris")) { "Iris fehlt" }
        val packs = Shaders.install(Path.of(folder))

        context.worldBuilder().create().use { game ->
            context.platform(game)
            context.window(1680, 944, 4)
            context.place(game, 0, 4, "minecraft:chest[facing=north]")
            context.openAt(0, 4)
            context.onClient { ContainerWatch.toggle(checkNotNull(ContainerWatch.active)) }
            context.closeContainer()
            context.onClient {
                val chest = tracked.single()
                Marker.toggle(Session.stash!!, Hit(chest, 0, chest.places.first(), 0, false))
                it.player!!.yRot = 0f
                it.player!!.xRot = 25f
            }
            for (pack in packs) {
                val name = pack.name.substringBefore('_').lowercase()
                context.onClient { Shaders.use(pack.name) }
                context.waitTicks(20)
                context.takeScreenshot("shader-$name-open")
                game.server.runCommand("fill -1 $FLOOR 2 2 ${FLOOR + 1} 2 minecraft:stone")
                context.waitTicks(10)
                val wall = context.takeScreenshot("shader-$name-wall")
                context.onClient {
                    Settings.markThroughWalls = false
                    check(Shaders.active()) { "${pack.name} ist nicht aktiv" }
                }
                context.waitTicks(5)
                val off = context.takeScreenshot("shader-$name-wall-off")
                context.onClient { Settings.markThroughWalls = true }
                checkOutline(wall, visible = true)
                checkOutline(off, visible = false)
                game.server.runCommand("fill -1 $FLOOR 2 2 ${FLOOR + 1} 2 minecraft:air")
                context.waitTicks(5)
            }
            context.onClient { Shaders.use(null) }
        }
    }
}

/** Steuert Iris über Reflection, damit der Build ohne Iris auskommt. */
object Shaders {
    private val iris get() = Class.forName("net.irisshaders.iris.Iris")

    /** Kopiert die Zips samt Einstellungsdateien in den Spielordner. */
    fun install(folder: Path): List<Path> {
        val target = FabricLoader.getInstance().gameDir.resolve("shaderpacks").createDirectories()
        val files = folder.listDirectoryEntries().sorted()
        for (file in files) file.copyTo(target.resolve(file.name), overwrite = true)
        return files.filter { it.extension == "zip" }
    }

    fun active() = iris.getMethod("isPackInUseQuick").invoke(null) as Boolean

    fun use(name: String?) {
        val config = iris.getMethod("getIrisConfig").invoke(null)
        config.javaClass.getMethod("setShaderPackName", String::class.java).invoke(config, name)
        config.javaClass.getMethod("setShadersEnabled", Boolean::class.java).invoke(config, name != null)
        // Iris liest beim Neuladen die Datei.
        config.javaClass.getMethod("save").invoke(config)
        iris.getMethod("reload").invoke(null)
    }
}
