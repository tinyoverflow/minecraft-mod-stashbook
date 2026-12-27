package me.tinyoverflow.stashbook.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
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
    private fun stored(kind: StorageKind, places: List<Place>, slots: List<SlotEntry>, server: String = "mc.example") = StoredContainer(
        id = "c${nextId++}", server = server, group = "g", places = places, kind = kind, name = null, size = 27,
        slots = slots, lastSeen = Instant.EPOCH,
    )

    private fun container(world: WorldKey, x: Int, vararg stacks: Pair<ItemKey, Int>) = stored(
        StorageKind.CHEST, listOf(at(world, x)), stacks.mapIndexed { slot, (item, count) -> SlotEntry(slot, item, count) }, world.server,
    )

    private fun ender(vararg places: Place, count: Int = 7) = stored(StorageKind.ENDER_CHEST, places.toList(), listOf(SlotEntry(0, quartz, count)))
    private fun at(world: WorldKey, x: Int) = Place(world, BlockPoint(x, 64, 0))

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
            ender(),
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

    @Test fun `Endertruhe steht einmal am naechsten Ort`() {
        val chest = ender(at(overworld, 40), at(overworld, 14), at(nether, 1), count = 87)
        val hit = assertIs<HitGroup.Current>(locate(listOf(chest), quartz, overworld, origin).single()).hits.single()
        assertEquals(14, hit.distance)
        assertEquals(at(overworld, 14), hit.place)
        assertEquals(listOf(ItemTotal(quartz, 87)), totals(listOf(chest), "mc.example"))
    }

    @Test fun `Endertruhe ohne Ort in dieser Welt steht unter Ueberall`() {
        val groups = locate(listOf(ender(at(nether, 3)), ender()), quartz, overworld, origin)
        val hits = assertIs<HitGroup.Everywhere>(groups.single()).hits
        assertEquals(listOf(null, null), hits.map { it.place })
        assertEquals(listOf(null, null), hits.map { it.distance })
    }

    private val shulker = ItemKey("minecraft:shulker_box")
    private val bundle = ItemKey("minecraft:bundle")
    private fun chest(vararg slots: SlotEntry) = stored(StorageKind.CHEST, listOf(at(overworld, 5)), slots.toList())

    @Test fun `verpackte Items zaehlen mit`() {
        val chest = chest(SlotEntry(0, shulker, 1, listOf(ItemCount(quartz, 27))))
        assertEquals(setOf(ItemTotal(quartz, 27), ItemTotal(shulker, 1)), totals(listOf(chest), "mc.example").toSet())
        val hit = locate(listOf(chest), quartz, overworld, origin).single().hits.single()
        assertEquals(27, hit.count)
        assertTrue(hit.packed)
        assertFalse(locate(listOf(chest), shulker, overworld, origin).single().hits.single().packed)
    }

    @Test fun `lose und verpackt zusammen gilt nicht als verpackt`() {
        val chest = chest(SlotEntry(0, shulker, 1, listOf(ItemCount(quartz, 27))), SlotEntry(1, quartz, 3))
        val hit = locate(listOf(chest), quartz, overworld, origin).single().hits.single()
        assertEquals(30, hit.count)
        assertFalse(hit.packed)
    }

    @Test fun `gestapelte Verpackungen zaehlen mehrfach`() =
        assertEquals(10, totals(listOf(chest(SlotEntry(0, bundle, 2, listOf(ItemCount(quartz, 5))))), "mc.example").first { it.item == quartz }.count)

    @Test fun `grosse Truhe zaehlt ab der naeheren Haelfte`() {
        val chest = stored(StorageKind.LARGE_CHEST, listOf(at(overworld, 13), at(overworld, 12)), listOf(SlotEntry(0, quartz, 1)))
        assertEquals(12, locate(listOf(chest), quartz, overworld, origin).single().hits.single().distance)
    }

    @Test fun `overview gruppiert alle Behaelter nach Welt`() {
        val far = container(overworld, 50, stone to 1)
        val near = container(overworld, 3)
        val old = container(nether, 0, stone to 1)
        val new = container(nether, 1, stone to 1).copy(lastSeen = Instant.ofEpochSecond(9))
        val lost = ender()
        val stock = listOf(far, near, old, new, container(end, 0), lost, container(foreign, 0))
        val groups = overview(stock, overworld, origin) { true }
        assertEquals(listOf(near, far), groups[0].hits.map { it.container })
        assertEquals(listOf(0L, 1L), groups[0].hits.map { it.count })
        assertIs<HitGroup.Everywhere>(groups[1])
        assertEquals(listOf(new, old), groups[2].hits.map { it.container })
        assertEquals(end, assertIs<HitGroup.Other>(groups[3]).world)
        assertEquals(4, groups.size)
        assertEquals(listOf(far), overview(stock, overworld, origin) { it == far }.single().hits.map { it.container })
    }

    @Test fun `groupedBy sortiert Gruppen nach Menge und laesst die Reihenfolge darin`() {
        val totals = listOf("a1" to 50L, "b1" to 40L, "b2" to 30L, "c1" to 5L, "a2" to 1L).map { (id, count) -> ItemTotal(ItemKey(id), count) }
        val groups = totals.groupedBy { it.id.first().takeIf { group -> group != 'c' } }
        assertEquals(listOf('b', 'a', null), groups.map { it.key })
        assertEquals(listOf(70L, 51L, 5L), groups.map { it.count })
        assertEquals(listOf("a1", "a2"), groups[1].items.map { it.item.id })
    }

    private fun errandFor(stock: List<StoredContainer>, vararg wanted: Pair<ItemKey, Long>) = errand(stock, wanted.associate { it.first.id to it.second }, overworld, origin)

    @Test fun `holt nur so viele Behaelter wie noetig und die naechsten zuerst`() {
        val stock = listOf(container(overworld, 30, quartz to 64), container(overworld, 20, quartz to 10), container(overworld, 10, quartz to 10))
        val errand = errandFor(stock, quartz to 15)
        assertEquals(listOf(10, 20), errand.hits.map { it.distance })
        assertEquals(emptyMap(), errand.missing)
    }

    @Test fun `ein ohnehin besuchter Behaelter geht vor`() {
        val stock = listOf(container(overworld, 30, stone to 1, quartz to 64), container(overworld, 10, quartz to 64))
        assertEquals(listOf(30), errandFor(stock, stone to 1, quartz to 5).hits.map { it.distance })
    }

    @Test fun `Bestand anderer Welten hilft beim Holen nicht`() {
        val errand = errandFor(listOf(container(nether, 1, quartz to 64), container(overworld, 1, quartz to 4)), quartz to 10, stone to 3)
        assertEquals(1, errand.hits.size)
        assertEquals(mapOf(quartz.id to 6L, stone.id to 3L), errand.missing)
    }

    @Test fun `zum Holen zaehlen alle Merkmale eines Items zusammen`() {
        val stock = listOf(container(overworld, 1, quartz.copy(variant = "a") to 2, quartz.copy(variant = "b") to 3))
        assertEquals(5, errandFor(stock, quartz to 5).hits.single().count)
    }
}
