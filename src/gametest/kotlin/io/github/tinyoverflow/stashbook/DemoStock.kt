package io.github.tinyoverflow.stashbook

import io.github.tinyoverflow.stashbook.core.BlockPoint
import io.github.tinyoverflow.stashbook.core.ItemKey
import io.github.tinyoverflow.stashbook.core.KnownWorld
import io.github.tinyoverflow.stashbook.core.Place
import io.github.tinyoverflow.stashbook.core.SlotEntry
import io.github.tinyoverflow.stashbook.core.Stash
import io.github.tinyoverflow.stashbook.core.StashState
import io.github.tinyoverflow.stashbook.core.StorageKind
import io.github.tinyoverflow.stashbook.core.StoredContainer
import io.github.tinyoverflow.stashbook.core.WorldKey
import io.github.tinyoverflow.stashbook.core.cleanName
import java.time.Duration
import java.time.Instant

/** Beispielbestand aus den Mockups für Screenshots und Suchtests. */
object DemoStock {
    fun stash(world: WorldKey, player: BlockPoint, english: Boolean = false): Stash {
        val containers = containers(world, player, english)
        val worlds = containers.flatMap { it.places }.map { it.world }.distinct().map { KnownWorld(it, "demo") }
        return Stash(StashState(world.server, containers, worlds))
    }

    fun containers(world: WorldKey, player: BlockPoint, english: Boolean = false): List<StoredContainer> {
        val far = world.copy(dimension = if (world.dimension == NETHER) "minecraft:overworld" else NETHER)
        val now = Instant.now()
        val result = mutableListOf<StoredContainer>()

        fun add(name: String?, kind: StorageKind, size: Int, away: Int, days: Long, vararg stacks: Pair<String, Int>, place: WorldKey = world) {
            val pos = when {
                kind == StorageKind.ENDER_CHEST -> null
                place == world -> BlockPoint(player.x + away, player.y, player.z)
                else -> BlockPoint(-112 + away, 71, 88)
            }
            result += StoredContainer(
                id = "demo-${result.size}", server = place.server, group = "demo",
                places = listOfNotNull(pos?.let { Place(place, it) }), kind = kind, name = name?.let { if (english) english(it) else it }?.let(::cleanName), size = size,
                slots = split(*stacks).mapIndexed { slot, (item, count) -> SlotEntry(slot, item, count) },
                lastSeen = now.minus(Duration.ofDays(days)),
            )
        }

        add("Quarzlager", StorageKind.LARGE_CHEST, 54, 12, 0, "quartz" to 640, "quartz_block" to 192, "quartz_bricks" to 32,
            "chiseled_quartz_block" to 16, "redstone" to 64, "iron_ingot" to 23, "emerald" to 5)
        // Titel nur aus Bitmap-Zeichen: Das Buch zeigt den Blocknamen.
        add("\uE001", StorageKind.LARGE_CHEST, 54, 48, 1, "quartz" to 320, "quartz_block" to 448)
        add(null, StorageKind.BARREL, 27, 2014, 6, "quartz" to 64, "quartz_bricks" to 160)
        add("Außenposten", StorageKind.CHEST, 27, 0, 3, "quartz" to 384, "chiseled_quartz_block" to 80, place = far)
        add(null, StorageKind.SHULKER_BOX, 27, 14, 3, "quartz" to 64, "nether_quartz_ore" to 41, place = far)

        val copper = "waxed_weathered_cut_copper"
        add("Kupferlager Süd, Regal 3, Reihe 2, unten links", StorageKind.LARGE_CHEST, 54, 6, 0, copper to 1024, "copper_ingot" to 1856)
        add(null, StorageKind.LARGE_CHEST, 54, 9, 0, copper to 512, "waxed_oxidized_cut_copper_stairs" to 1120, "copper_block" to 960)
        add("NICHT ANFASSEN gehört zum Dachprojekt!!!", StorageKind.BARREL, 27, 31, 1, copper to 320, "exposed_cut_copper_slab" to 704)
        add("Baustelle", StorageKind.SHULKER_BOX, 27, 1204, 12, copper to 128, "raw_copper" to 512, "waxed_cut_copper_slab" to 448)
        add(null, StorageKind.ENDER_CHEST, 27, 0, 1, copper to 64, "copper_ore" to 96, "diamond" to 87)
        add("Kupferreste", StorageKind.CHEST, 27, 0, 3, copper to 256, place = far)
        add("Kupferbau", StorageKind.LARGE_CHEST, 54, 15, 2, "cut_copper" to 88, "chiseled_copper" to 80, "copper_grate" to 72,
            "copper_bulb" to 56, "copper_door" to 40, "copper_trapdoor" to 36, "exposed_copper" to 32, "weathered_copper" to 28,
            "oxidized_copper" to 24, "deepslate_copper_ore" to 20, "raw_copper_block" to 9, "waxed_copper_block" to 6)

        BULK.chunkedStacks(54).forEachIndexed { i, stacks ->
            add("Lager ${i + 1}", StorageKind.LARGE_CHEST, 54, 20 + i * 2, 0, *stacks.toTypedArray())
        }
        return result
    }

    private fun english(name: String) = when (name) {
        "Quarzlager" -> "Quartz storage"
        "Außenposten" -> "Outpost"
        "Kupferlager Süd, Regal 3, Reihe 2, unten links" -> "Copper south"
        "NICHT ANFASSEN gehört zum Dachprojekt!!!" -> "Do not touch!"
        "Baustelle" -> "Building site"
        "Kupferreste" -> "Copper scraps"
        "Kupferbau" -> "Copper blocks"
        else -> name.replace("Lager", "Storage")
    }

    private const val NETHER = "minecraft:the_nether"

    private val BULK = listOf(
        "cobblestone" to 9840, "deepslate" to 6100, "stone" to 4000, "iron_ingot" to 2877, "oak_log" to 2200, "redstone" to 1836,
        "coal" to 1700, "dirt" to 1300, "gold_ingot" to 962, "lapis_lazuli" to 871, "sand" to 576, "golden_carrot" to 512,
        "stone_bricks" to 448, "bricks" to 384, "spruce_planks" to 320, "white_wool" to 256, "emerald" to 209, "glass" to 128,
        "oak_planks" to 64, "barrel" to 12, "chest" to 8,
    )

    private fun split(vararg stacks: Pair<String, Int>): List<Pair<ItemKey, Int>> = stacks.flatMap { (id, total) ->
        val key = ItemKey("minecraft:$id")
        List(total / 64) { key to 64 } + listOfNotNull((key to total % 64).takeIf { total % 64 > 0 })
    }

    private fun List<Pair<String, Int>>.chunkedStacks(slots: Int): List<List<Pair<String, Int>>> =
        split(*toTypedArray()).map { (key, count) -> key.id.removePrefix("minecraft:") to count }.chunked(slots)
}
