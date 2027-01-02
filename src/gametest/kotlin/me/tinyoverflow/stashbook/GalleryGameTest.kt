package me.tinyoverflow.stashbook

import com.mojang.blaze3d.platform.InputConstants
import me.tinyoverflow.bookbinder.api.Area
import me.tinyoverflow.bookbinder.api.Design
import me.tinyoverflow.bookbinder.internal.Config
import me.tinyoverflow.stashbook.client.ContainerWatch
import me.tinyoverflow.stashbook.client.LabelNote
import me.tinyoverflow.stashbook.client.Marker
import me.tinyoverflow.stashbook.client.Session
import me.tinyoverflow.stashbook.client.Settings
import me.tinyoverflow.stashbook.client.SortView
import me.tinyoverflow.stashbook.client.Sorting
import me.tinyoverflow.stashbook.client.WorldProbe
import me.tinyoverflow.stashbook.client.book.BookScreen
import me.tinyoverflow.stashbook.client.book.BookScreen.Tab
import me.tinyoverflow.stashbook.core.BlockPoint
import me.tinyoverflow.stashbook.core.Capture
import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.core.ItemKey
import me.tinyoverflow.stashbook.core.Label
import me.tinyoverflow.stashbook.core.Place
import me.tinyoverflow.stashbook.core.SlotEntry
import me.tinyoverflow.stashbook.core.StorageKind
import me.tinyoverflow.stashbook.mixin.ContainerFrameAccessor
import kotlin.io.path.copyTo
import kotlin.io.path.createDirectories
import kotlin.io.path.deleteIfExists
import kotlin.io.path.name
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext
import net.minecraft.world.item.Items
import java.awt.image.BufferedImage
import java.nio.file.Path
import java.time.Instant
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam

/**
 * Englische Bilder für die Projektseite. Läuft nur, wenn STASHBOOK_GALLERY auf den Zielordner zeigt,
 * mit Shadern, wenn STASHBOOK_TEST_SHADERS gesetzt und Iris geladen ist.
 * Nicht vom 24. bis 26. Dezember aufnehmen: Dann zeichnet Minecraft alle Truhen als Geschenke.
 */
class GalleryGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        val target = Path.of(System.getenv("STASHBOOK_GALLERY") ?: return).createDirectories()
        val shaders = System.getenv("STASHBOOK_TEST_SHADERS")
        fun shot(name: String) = context.takeScreenshot("gallery-$name").copyTo(target.resolve("$name.png"), overwrite = true)

        context.worldBuilder().create().use { game ->
            context.platform(game)
            context.window(2560, 1440, 5)
            // Beim Einrichten entstehen Toasts, die auf den Bildern nichts erklären.
            context.onClient { Settings.toastSorting = false; Settings.toastContainers = false }
            room(context, game)
            context.onClient { it.gui.hud.toggle() }
            if (shaders != null) {
                val pack = Shaders.install(Path.of(shaders)).first { it.name.startsWith("Complementary") }
                context.onClient { Shaders.use(pack.name) }
                context.waitTicks(100)
                context.onClient { check(Shaders.active()) { "Shader ist nicht aktiv" } }
            }

            open(context, Tab.SEARCH)
            context.input.typeChars("quartz")
            context.waitTick()
            shot("search")
            open(context, Tab.CATEGORIES)
            shot("categories")
            open(context, Tab.CONTAINERS)
            shot("containers")
            open(context, Tab.STATISTICS)
            shot("statistics")
            context.openSettings(Category.MARKING)
            shot("settings")
            Config.get().setDesign(Design.DARK)
            open(context, Tab.SEARCH)
            shot("dark")
            Config.get().setDesign(Design.LIGHT)
            context.closeScreen()

            context.openAt(0, 4)
            context.onClient { ContainerWatch.toggle(checkNotNull(ContainerWatch.active)) }
            context.waitTicks(3)
            context.closeContainer()

            // Hintergrund für das Titelbild, siehe tools/page in Bookbinder
            game.server.runCommand("tp @a 0.5 $FLOOR -3.5 0 -2")
            context.waitTicks(60)
            context.takeScreenshot("title-background")

            sorting(context, game, target)
            wholeInventory(context, game, target)
            labels(context, game, target)

            partition(game)
            game.server.runCommand("tp @a 0.5 $FLOOR -2.5 -4 5")
            context.onClient {
                val chest = tracked.single()
                Marker.toggle(Session.stash!!, Hit(chest, 0, chest.places.first(), 0, false))
            }
            context.waitTicks(60)
            jpeg(context.takeScreenshot("gallery-highlight"), target.resolve("highlight.jpg"))
            if (shaders != null) context.onClient { Shaders.use(null) }
            context.onClient { it.gui.hud.toggle() }
        }
    }

    /** Beide Ansichten beim Einsortieren, mit Hotbar und Hinweistext. Ein Block ist in der Hand besser zu erkennen als ein flaches Item. */
    private fun sorting(context: ClientGameTestContext, game: TestSingleplayerContext, target: Path) {
        val before = tracked.map { it.id }.toSet()
        context.onClient {
            stored(3, 0, 4, 1700, large = true)
            stored(-4, 0, 4, 400, large = true)
            stored(5, 1, 5, 1000)
            stored(1, 1, 5, 240)
            stored(-1, 1, 5, 350)
            stored(-5, 1, 5, 850)
            it.gui.hud.toggle()
        }
        game.server.runCommand("item replace entity @p hotbar.0 with minecraft:quartz_block 64")
        game.server.runCommand("item replace entity @p hotbar.1 with minecraft:redstone 32")
        game.server.runCommand("tp @a 0.5 $FLOOR -2.5 0 8")
        context.onClient { it.player!!.inventory.selectedSlot = 1 }
        context.waitTicks(140)
        context.input.pressKey(Sorting.key)
        for (all in listOf(false, true)) {
            context.onClient { Settings.sortView = if (all) SortView.ALL else SortView.BEST; it.player!!.inventory.selectedSlot = 1 }
            context.waitTicks(5)
            context.onClient { it.player!!.inventory.selectedSlot = 0 }
            context.waitTicks(15)
            val name = if (all) "sorting-all" else "sorting-best"
            jpeg(context.takeScreenshot("gallery-$name"), target.resolve("$name.jpg"))
        }
        context.input.pressKey(Sorting.key)
        context.waitTicks(3)
        context.onClient {
            Settings.sortView = SortView.BEST
            for (container in tracked.filter { it.id !in before }) Session.stash!!.untrack(container.id)
            it.gui.hud.toggle()
        }
    }

    /** Von einer Reise zurück: Die beschrifteten Fässer leuchten, zu denen etwas aus dem Inventar gehört, und in der offenen Kiste die passenden Plätze. */
    private fun wholeInventory(context: ClientGameTestContext, game: TestSingleplayerContext, target: Path) {
        fun give(slot: String, item: String) = game.server.runCommand("item replace entity @p $slot with minecraft:$item")
        val before = tracked.map { it.id }.toSet()
        context.onClient {
            mapOf(-6 to "quartz", -5 to "redstone", -4 to "copper_ingot", -3 to "iron_ingot", -1 to "coal", 1 to "emerald", 3 to "lapis_lazuli", 4 to "oak_log", 5 to "bread", 6 to "gold_ingot")
                .forEach { (x, item) -> stored(x, 2, 5, 900, item = item) }
            it.gui.hud.toggle()
        }
        listOf("diamond_pickaxe", "torch 41", "redstone 37", "iron_ingot 18", "coal 52", "oak_log 23", "cooked_beef 12", "cobblestone 64")
            .forEachIndexed { slot, item -> give("hotbar.$slot", item) }
        give("hotbar.8", "air")
        game.server.runCommand("tp @a 0.5 $FLOOR -2.5 0 2")
        context.onClient { Settings.sortView = SortView.INVENTORY; it.player!!.inventory.selectedSlot = 0 }
        context.waitTicks(140)
        context.input.pressKey(Sorting.key)
        context.waitTicks(60)
        jpeg(context.takeScreenshot("gallery-sorting-inventory"), target.resolve("sorting-inventory.jpg"))

        context.onClient {
            for (container in tracked.filter { it.id !in before }) Session.stash!!.untrack(container.id)
            it.gui.hud.toggle()
        }
        listOf("cobblestone 64", "quartz 29", "arrow 34", "oak_sapling 6", "emerald 3", "string 11", "bundle[bundle_contents=[{id:\"minecraft:redstone\",count:12}]]", "leather 7", "quartz_block 16")
            .forEachIndexed { slot, item -> give("inventory.$slot", item) }
        give("inventory.12", "shulker_box[container=[{slot:0,item:{id:\"minecraft:iron_ingot\",count:40}}]]")
        give("inventory.15", "shulker_box[container=[{slot:0,item:{id:\"minecraft:apple\",count:5}}]]")
        game.server.runCommand("tp @a 0.5 $FLOOR 1.5 0 12")
        context.waitTicks(20)
        context.openAt(0, 4)
        context.input.setCursorPos(1.0, 1.0)
        context.waitTicks(10)
        jpeg(context.takeScreenshot("gallery-sorting-slots"), target.resolve("sorting-slots.jpg"))
        context.closeContainer()
        context.input.pressKey(Sorting.key)
        context.onClient { Settings.sortView = SortView.BEST }
        game.server.runCommand("clear @a")
        context.waitTicks(3)
    }

    /** Eine Kiste bekommt Etiketten: das Menü neben einem Item und der Zettel mit allem, was in die Kiste gehört. */
    private fun labels(context: ClientGameTestContext, game: TestSingleplayerContext, target: Path) {
        listOf("diamond_pickaxe", "torch 41", "oak_stairs 38", "chest 12", "redstone 37", "hopper 5", "cooked_beef 12", "oak_log 23")
            .forEachIndexed { slot, item -> game.server.runCommand("item replace entity @p hotbar.$slot with minecraft:$item") }
        listOf("quartz 29", "spruce_stairs 16", "arrow 34", "iron_ingot 18", "string 11", "piston 7")
            .forEachIndexed { slot, item -> game.server.runCommand("item replace entity @p inventory.${slot * 2} with minecraft:$item") }
        context.waitTicks(20)
        context.openAt(0, 4)
        fun put(vararg labels: Label) = context.onClient {
            Session.stash!!.label(ContainerWatch.active!!.entry!!.id, labels.toList())
            Session.changed(Session.stash!!)
        }
        fun point(find: (LabelNote) -> Area) {
            val (x, y) = context.computeOnClient<Pair<Double, Double>, RuntimeException> {
                val area = find(ContainerWatch.active!!.labelNote)
                area.centerX * it.window.guiScale to area.centerY * it.window.guiScale
            }
            context.input.setCursorPos(x, y)
            context.waitTicks(10)
        }
        val quartz = Label.Single(ItemKey("minecraft:quartz"))
        put(quartz, Label.Group("wooden_stairs"))
        context.onClient { ContainerWatch.active!!.labelNote.toggle() }
        // Die Truhe in der Hotbar
        point {
            val frame = ContainerWatch.active!!.screen as ContainerFrameAccessor
            val slot = ContainerWatch.active!!.screen.menu.slots.last { slot -> slot.item.item === Items.CHEST }
            Area(frame.leftPos + slot.x, frame.topPos + slot.y, 16, 16)
        }
        context.input.pressMouse(InputConstants.MOUSE_BUTTON_LEFT)
        context.waitTicks(3)
        point { it.menu!!.spots[1] }
        jpeg(context.takeScreenshot("gallery-labels-menu"), target.resolve("labels-menu.jpg"))

        context.onClient { ContainerWatch.active!!.labelNote.toggle() }
        put(quartz, Label.Group("wooden_stairs"), Label.Group("soil", setOf("minecraft:flint", "minecraft:clay_ball")), Label.Group("chests"))
        context.waitTicks(3)
        // Beim ersten Mal wandert das Lesezeichen unter der Maus weg, auf dem Zettel verdeckte ein Tooltip die Items.
        repeat(2) { point { it.tabs[2] } }
        jpeg(context.takeScreenshot("gallery-labels-note"), target.resolve("labels-note.jpg"))
        put()
        context.input.setCursorPos(1.0, 1.0)
        context.closeContainer()
        game.server.runCommand("clear @a")
        context.waitTicks(3)
    }

    private fun stored(x: Int, y: Int, z: Int, count: Int, large: Boolean = false, item: String = "quartz_block") {
        val world = WorldProbe.current!!
        val slots = (0 until (count + 63) / 64).map { SlotEntry(it, ItemKey("minecraft:$item"), minOf(64, count - it * 64)) }
        Session.stash!!.track(Capture(
            Place(world, BlockPoint(x, FLOOR + y, z)), if (large) BlockPoint(x + 1, FLOOR + y, z) else null,
            if (large) StorageKind.LARGE_CHEST else StorageKind.BARREL, "Quartz", if (large) 54 else 27, slots, Instant.now(),
        ))
    }

    /** Mit Shadern überschreitet ein PNG der Welt die 5 MiB, die Modrinth erlaubt. */
    private fun jpeg(source: Path, target: Path) {
        val image = ImageIO.read(source.toFile())
        val opaque = BufferedImage(image.width, image.height, BufferedImage.TYPE_INT_RGB)
        opaque.createGraphics().apply { drawImage(image, 0, 0, null) }.dispose()
        val writer = ImageIO.getImageWritersByFormatName("jpg").next()
        val quality = writer.defaultWriteParam.apply {
            compressionMode = ImageWriteParam.MODE_EXPLICIT
            compressionQuality = 0.94f
        }
        target.deleteIfExists()
        ImageIO.createImageOutputStream(target.toFile()).use {
            writer.output = it
            writer.write(null, IIOImage(opaque, null, null), quality)
        }
        writer.dispose()
    }

    /** Lagerraum: Fachwerk, Holzbalken, beschriftete Fässer im Regal, Truhen davor, Werkecke. */
    private fun room(context: ClientGameTestContext, game: TestSingleplayerContext) {
        fun run(command: String) = game.server.runCommand(command)
        fun fill(x1: Int, y1: Int, z1: Int, x2: Int, y2: Int, z2: Int, block: String) =
            run("fill $x1 ${FLOOR + y1} $z1 $x2 ${FLOOR + y2} $z2 minecraft:$block")
        fun set(x: Int, y: Int, z: Int, block: String) = run("setblock $x ${FLOOR + y} $z minecraft:$block")

        run("gamerule send_command_feedback false")
        run("time set 2500")
        // Hülle: Steinsockel, helle Wände, Balken
        fill(-8, -1, -7, 8, 5, 6, "mushroom_stem hollow")
        fill(-7, 0, -6, 7, 4, 5, "air")
        fill(-8, -1, -7, 8, -1, 6, "spruce_planks")
        fill(-8, 5, -7, 8, 5, 6, "spruce_planks")
        for (x in listOf(-8, 8)) {
            fill(x, 0, -7, x, 0, 6, "stone_bricks")
            for (z in listOf(-5, -1, 3)) {
                fill(x, 1, z, x, 2, z + 1, "glass")
                fill(x, 0, z - 2, x, 4, z - 2, "stripped_spruce_log")
            }
        }
        for (z in listOf(-4, 0, 4)) fill(-7, 4, z, 7, 4, z, "stripped_spruce_log[axis=x]")
        // Regal an der Rückwand
        for (x in -7..7) for (y in 0..3) when {
            x in listOf(-7, -2, 2, 7) -> set(x, y, 5, "stripped_spruce_log")
            y == 3 && x % 2 == 0 -> set(x, y, 5, "bookshelf")
            else -> set(x, y, 5, "barrel[facing=north]")
        }
        val labels = listOf("quartz", "redstone", "copper_ingot", "iron_ingot", "coal", "emerald", "lapis_lazuli", "oak_log", "bread", "gold_ingot")
        listOf(-6, -5, -4, -3, -1, 1, 3, 4, 5, 6).forEachIndexed { index, x ->
            run("summon minecraft:item_frame $x ${FLOOR + 2} 4 {block_pos:[I;$x,${FLOOR + 2},4],Facing:2b,Fixed:1b,Item:{id:\"minecraft:${labels[index]}\",count:1}}")
        }
        // Truhen davor, die mittlere wird im Buch vermerkt
        val items = listOf("quartz" to 64, "quartz_block" to 48, "iron_ingot" to 23, "redstone" to 64, "emerald" to 5)
            .withIndex().joinToString(",") { (slot, item) -> "{Slot:${slot}b,id:\"minecraft:${item.first}\",count:${item.second}}" }
        set(0, 0, 4, "chest[facing=north]{Items:[$items]}")
        for (x in listOf(-6, -4, 3, 5)) {
            set(x, 0, 4, "chest[facing=north,type=left]")
            set(x + 1, 0, 4, "chest[facing=north,type=right]")
        }
        // Teppich, Pflanzen, Licht
        fill(-2, 0, -4, 2, 0, 0, "brown_carpet")
        fill(-1, 0, -3, 1, 0, -1, "red_carpet")
        for (x in listOf(-5, 0, 5)) for (z in listOf(-4, 4)) set(x, 3, z, "lantern[hanging=true]")
        for (x in listOf(-5, 0, 5)) for (z in listOf(-3, 1)) set(x, 3, z, "light[level=15]")
        run("gamemode creative @a")
        run("tp @a 0.5 $FLOOR -0.5 0 12")
        context.waitTicks(60)
    }

    /** Trennwand mit Durchgang links und Werkecke rechts, damit die Truhe verdeckt ist. */
    private fun partition(game: TestSingleplayerContext) {
        fun fill(x1: Int, y1: Int, x2: Int, y2: Int, block: String) =
            game.server.runCommand("fill $x1 ${FLOOR + y1} 2 $x2 ${FLOOR + y2} 2 minecraft:$block")
        fun set(x: Int, y: Int, z: Int, block: String) = game.server.runCommand("setblock $x ${FLOOR + y} $z minecraft:$block")
        fill(-7, 0, 7, 4, "mushroom_stem")
        fill(-7, 0, 7, 0, "stone_bricks")
        fill(-7, 4, 7, 4, "stripped_spruce_log[axis=x]")
        for (x in listOf(-7, -2, 2, 6)) fill(x, 0, x, 4, "stripped_spruce_log")
        fill(3, 0, 5, 3, "air")
        set(3, 3, 2, "spruce_stairs[facing=west,half=top]")
        set(5, 3, 2, "spruce_stairs[facing=east,half=top]")
        set(-3, 0, 1, "crafting_table")
        set(-4, 0, 1, "barrel[facing=up]")
        set(-4, 1, 1, "potted_fern")
        set(-5, 0, 1, "bookshelf")
        set(-5, 1, 1, "bookshelf")
        set(-6, 0, 1, "bookshelf")
        set(-6, 1, 1, "bookshelf")
        set(-6, 2, 1, "potted_azalea_bush")
        set(-5, 2, 1, "lantern")
        set(2, 2, 1, "wall_torch[facing=north]")
        set(-2, 2, 1, "wall_torch[facing=north]")
        set(6, 0, 1, "composter")
        game.server.runCommand("summon minecraft:painting 0 ${FLOOR + 2} 1 {block_pos:[I;0,${FLOOR + 2},1],facing:2b,variant:\"minecraft:wanderer\"}")
    }

    private fun open(context: ClientGameTestContext, tab: Tab) {
        context.setScreen {
            val world = WorldProbe.current!!
            val player = BlockPoint(0, FLOOR, 0)
            BookScreen(DemoStock.stash(world, player, english = true), world, player)
        }
        context.waitTick()
        context.openTab(tab)
        context.input.setCursorPos(1.0, 1.0)
        context.waitTicks(3)
    }
}
