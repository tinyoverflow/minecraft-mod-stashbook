package io.github.tinyoverflow.stashbook.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue

class StockTest {
    private val overworld = WorldKey("mc.example", "minecraft:overworld", 1)
    private val nether = WorldKey("mc.example", "minecraft:the_nether", 1)
    private val end = WorldKey("mc.example", "minecraft:the_end", 1)
    private val foreign = WorldKey("other.example", "minecraft:overworld", 1)
    private val quartz = ItemKey("minecraft:quartz")
    private val stone = ItemKey("minecraft:stone")
    private val origin = BlockPoint(0, 64, 0)

    private var nextId = 0
    private fun container(world: WorldKey, x: Int, vararg stacks: Pair<ItemKey, Int>, kind: StorageKind = StorageKind.CHEST) =
        StoredContainer(
            id = "c${nextId++}", world = world,
            pos = if (kind == StorageKind.ENDER_CHEST) null else BlockPoint(x, 64, 0),
            kind = kind, name = null, size = 27,
            slots = stacks.mapIndexed { slot, (item, count) -> SlotEntry(slot, item, count) },
            lastSeen = Instant.EPOCH,
        )

    @Test fun `totals summiert und sortiert nach Menge dann id`() {
        val apple = ItemKey("minecraft:apple")
        val stock = listOf(
            container(overworld, 0, stone to 5, quartz to 64, quartz to 10),
            container(nether, 0, quartz to 1, apple to 5),
            container(foreign, 0, stone to 999),
        )
        assertEquals(listOf(ItemTotal(quartz, 75), ItemTotal(apple, 5), ItemTotal(stone, 5)), totals(stock, "mc.example"))
    }

    private val names = mapOf("minecraft:quartz" to "Netherquarz", "minecraft:nether_quartz_ore" to "Netherquarzerz", "minecraft:coat" to "Überzug")
    private val all = names.keys.map { ItemTotal(ItemKey(it), 1) }
    private fun search(query: String) = all.matching(query) { names.getValue(it.id) }.map { it.item.id }

    @Test fun `Suche ignoriert Grossschreibung`() = assertTrue("minecraft:quartz" in search("QUARZ"))
    @Test fun `Suche findet Teile der id`() = assertEquals(listOf("minecraft:nether_quartz_ore"), search("nether_quartz"))
    @Test fun `leere Suche liefert alles`() = assertEquals(all.map { it.item.id }, search("  "))
    @Test fun `Suche kennt Umlaute`() = assertEquals(listOf("minecraft:coat"), search("übe"))
    @Test fun `Suche ohne Treffer ist leer`() = assertEquals(emptyList(), search("xyz"))

    @Test fun `aktuelle Welt nach Entfernung dann ueberall dann andere Welten nach Menge`() {
        val stock = listOf(
            container(nether, 0, quartz to 64),
            container(overworld, 48, quartz to 1),
            container(end, 0, quartz to 500),
            container(overworld, 0, quartz to 7, kind = StorageKind.ENDER_CHEST),
            container(overworld, 12, quartz to 2),
            container(nether, 0, quartz to 384),
            container(overworld, 3, stone to 64),
        )
        val groups = locate(stock, quartz, overworld, origin)
        assertEquals(4, groups.size)
        assertEquals(listOf(12, 48), assertIs<HitGroup.Current>(groups[0]).hits.map { it.distance })
        assertEquals(listOf(7L), assertIs<HitGroup.Everywhere>(groups[1]).hits.map { it.count })
        assertEquals(end, assertIs<HitGroup.Other>(groups[2]).world)
        val last = assertIs<HitGroup.Other>(groups[3])
        assertEquals(nether, last.world)
        assertEquals(listOf(384L, 64L), last.hits.map { it.count })
    }

    @Test fun `anderer Seed ist eine andere Welt`() {
        val farm = overworld.copy(seedHash = 2)
        val groups = locate(listOf(container(overworld, 1, quartz to 1), container(farm, 1, quartz to 1)), quartz, overworld, origin)
        assertIs<HitGroup.Current>(groups[0])
        assertEquals(farm, assertIs<HitGroup.Other>(groups[1]).world)
    }

    @Test fun `keine leere Gruppe und nie ein anderer Server`() {
        val groups = locate(listOf(container(nether, 1, quartz to 1), container(foreign, 1, quartz to 1)), quartz, overworld, origin)
        assertEquals(nether, assertIs<HitGroup.Other>(groups.single()).world)
    }
}
