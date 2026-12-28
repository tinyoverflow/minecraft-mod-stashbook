package me.tinyoverflow.stashbook

import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext

/** Ein Lagerhaus auf der Lichtung, vorn offen. Hier spielt das Video. */
internal class Shed(private val context: ClientGameTestContext, private val game: TestSingleplayerContext, private val floor: Int) {
    /** Ein Behälter mit Inhalt. Vor [standX]/[standZ] steht der Spieler, um ihn zu öffnen. */
    class Store(val name: String, val x: Int, val y: Int, val z: Int, val standX: Double, val standZ: Double, vararg val items: Pair<String, Int>)

    private fun run(command: String) = game.server.runCommand(command)
    private fun set(x: Int, y: Int, z: Int, block: String) = run("setblock $x ${floor + y} $z minecraft:$block")
    private fun fill(x1: Int, y1: Int, z1: Int, x2: Int, y2: Int, z2: Int, block: String) =
        run("fill $x1 ${floor + y1} $z1 $x2 ${floor + y2} $z2 minecraft:$block")

    fun build() {
        fill(-8, 0, -14, 8, 9, -5, "air")
        fill(-6, -1, -12, 6, -1, -6, "spruce_planks")
        fill(-6, 0, -12, 6, 3, -12, "oak_planks")
        fill(-6, 0, -12, -6, 3, -6, "oak_planks")
        fill(6, 0, -12, 6, 3, -6, "oak_planks")
        for (x in listOf(-6, 6)) {
            for (z in listOf(-12, -6)) fill(x, 0, z, x, 3, z, "stripped_spruce_log")
            // Giebel
            for (step in 1..3) fill(x, 3 + step, -12 + step - 1, x, 3 + step, -6 - step + 1, "oak_planks")
            set(x, 7, -9, "oak_planks")
            set(x, 4, -9, "stripped_spruce_log")
        }
        for (z in listOf(-12, -9, -6)) fill(-5, 4, z, 5, 4, z, "stripped_spruce_log[axis=x]")
        for (step in 0..3) {
            fill(-7, 4 + step, -5 - step, 7, 4 + step, -5 - step, "dark_oak_stairs[facing=north]")
            fill(-7, 4 + step, -13 + step, 7, 4 + step, -13 + step, "dark_oak_stairs[facing=south]")
        }
        fill(-7, 8, -9, 7, 8, -9, "dark_oak_slab")
        fill(-1, -1, -5, 1, -1, 7, "dirt_path")
        for (x in listOf(-4, 0, 4)) set(x, 3, -9, "lantern[hanging=true]")
        for (x in listOf(-5, 5)) set(x, 0, -11, "bookshelf")
        for (x in listOf(-5, 5)) set(x, 1, -11, "lantern")
        set(5, 0, -7, "crafting_table")
        set(5, 1, -7, "potted_red_tulip")
        for (x in listOf(-6, 6)) set(x, 1, -5, "wall_torch[facing=south]")
        // Schmückt den Eingang
        set(-8, 0, -5, "hay_block[axis=x]")
        set(7, 0, -5, "barrel[facing=up]")
        for (x in listOf(-3, 3)) set(x, 0, -4, "lantern")
        for (store in STORES) place(store)
        context.waitTicks(20)
    }

    private fun place(store: Store) {
        val (x, y, z) = Triple(store.x, store.y, store.z)
        val name = "CustomName:\"${store.name}\""
        // Volle Stapel, der Rest zuletzt
        val stacks = store.items.flatMap { (item, count) -> List((count + 63) / 64) { item to minOf(64, count - it * 64) } }
        fun items(from: Int, to: Int) = stacks.withIndex().filter { it.index in from until to }
            .joinToString(",", "Items:[", "]") { (slot, stack) -> "{Slot:${slot - from}b,id:\"minecraft:${stack.first}\",count:${stack.second}}" }
        when {
            // In der Wand, mit einem Rahmen darüber: Davor finge er den Klick ab
            z == -12 -> {
                set(x, y, z, "barrel[facing=south]{$name,${items(0, 27)}}")
                run("summon item_frame $x ${floor + y + 1} ${z + 1} {Facing:3b,Item:{id:\"minecraft:${store.items[0].first}\"}}")
            }
            x == -5 -> {
                set(x, y, z, "chest[facing=east,type=left]{$name,${items(27, 54)}}")
                set(x, y, z + 1, "chest[facing=east,type=right]{$name,${items(0, 27)}}")
            }
            x == 5 -> set(x, y, z, "${if (y == 0) "barrel[facing=west]" else "light_blue_shulker_box[facing=up]"}{$name,${items(0, 27)}}")
            else -> {
                set(x, y, z, "chest[facing=south,type=right]{$name,${items(0, 27)}}")
                set(x + 1, y, z, "chest[facing=south,type=left]{$name,${items(27, 54)}}")
            }
        }
    }

    companion object {
        val QUARTZ = Store("Nether stuff", -5, 0, -9, -3.0, -8.0, "netherrack" to 700, "quartz" to 412, "glowstone_dust" to 90, "nether_wart" to 45, "blaze_rod" to 23)
        val STONE = Store("Stone", 0, 0, -11, .9, -8.6, "cobblestone" to 1500, "stone" to 640, "andesite" to 300, "diorite" to 210)
        val STORES = listOf(
            QUARTZ,
            STONE,
            Store("Wood", -3, 0, -11, -2.0, -8.6, "oak_log" to 720, "spruce_log" to 380, "oak_planks" to 256, "stick" to 96),
            Store("Building", 3, 0, -11, 3.8, -8.6, "bricks" to 448, "glass" to 300, "quartz_block" to 128, "white_concrete" to 256, "terracotta" to 190, "quartz" to 64),
            Store("Iron", -4, 2, -12, -3.5, -9.0, "iron_ingot" to 610, "raw_iron" to 120),
            Store("Redstone", -2, 2, -12, -1.5, -9.0, "redstone" to 840, "repeater" to 34, "piston" to 12),
            Store("Copper", 0, 2, -12, .5, -9.0, "copper_ingot" to 980, "raw_copper" to 230),
            Store("Gold", 2, 2, -12, 2.5, -9.0, "gold_ingot" to 270, "gold_nugget" to 77),
            Store("Food", 4, 2, -12, 3.8, -9.0, "bread" to 210, "carrot" to 144, "cooked_beef" to 64),
            Store("Nether trip", 5, 0, -9, 3.5, -8.5, "quartz" to 220, "obsidian" to 40, "magma_block" to 30),
            Store("Colors", 5, 1, -9, 3.5, -8.5, "blue_dye" to 64, "red_dye" to 58, "white_wool" to 120),
        )
        val IRON = STORES.first { it.name == "Iron" }
        val REDSTONE = STORES.first { it.name == "Redstone" }
    }
}
