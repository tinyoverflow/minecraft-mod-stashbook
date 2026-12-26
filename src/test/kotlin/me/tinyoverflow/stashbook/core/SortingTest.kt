package me.tinyoverflow.stashbook.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs

class SortingTest {
    private val overworld = WorldKey("mc.example", "minecraft:overworld", 1)
    private val nether = WorldKey("mc.example", "minecraft:the_nether", 1)
    private val foreign = WorldKey("other.example", "minecraft:overworld", 1)
    private val stone = ItemKey("minecraft:stone")
    private val dirt = ItemKey("minecraft:dirt")
    private val box = ItemKey("minecraft:shulker_box")

    private fun container(
        id: String, world: WorldKey, x: Int, slots: List<SlotEntry>, size: Int = 27, kind: StorageKind = StorageKind.CHEST,
        places: List<Place> = listOf(Place(world, BlockPoint(x, 64, 0))),
    ) = StoredContainer(id, world.server, "g", places, kind, null, size, slots, Instant.EPOCH)

    private fun stacks(count: Int, item: ItemKey = stone, each: Int = 64) = List(count) { SlotEntry(it, item, each) }
    private fun target(vararg stock: StoredContainer, range: Int? = 64) =
        storageFor(stock.toList(), stone, 64, overworld, BlockPoint(0, 64, 0), range)

    private fun near(vararg stock: StoredContainer) = assertIs<SortTarget.Near>(target(*stock)).hit.container.id

    @Test fun `die naechste von mehreren gleich guten Kisten`() =
        assertEquals("b", near(container("a", overworld, 20, stacks(10)), container("b", overworld, 5, stacks(10))))

    @Test fun `eine Kiste mit wenigen Resten schlaegt das Lager nicht`() =
        assertEquals("lager", near(container("rest", overworld, 2, stacks(1, each = 3)), container("lager", overworld, 30, stacks(20))))

    @Test fun `ein Viertel der groessten Menge genuegt`() {
        val big = container("big", overworld, 30, stacks(20))
        assertEquals("small", near(big, container("small", overworld, 2, stacks(5))))
        assertEquals("big", near(big, container("small", overworld, 2, stacks(4))))
    }

    @Test fun `volle Kisten zaehlen nicht, auch nicht als groesste Menge`() =
        assertEquals("rest", near(container("voll", overworld, 2, stacks(27)), container("rest", overworld, 9, stacks(1, each = 3))))

    @Test fun `ein angefangener Stapel ist Platz`() =
        assertEquals("a", near(container("a", overworld, 2, stacks(26) + SlotEntry(26, stone, 63))))

    @Test fun `ein angefangener Stapel eines anderen Items ist kein Platz`() =
        assertEquals(SortTarget.Full, target(container("a", overworld, 2, stacks(26) + SlotEntry(26, dirt, 1))))

    @Test fun `die Reichweite gilt einschliesslich`() {
        assertIs<SortTarget.Near>(target(container("a", overworld, 64, stacks(1))))
        assertEquals(65, assertIs<SortTarget.Far>(target(container("a", overworld, 65, stacks(1)))).hit.distance)
        assertIs<SortTarget.Near>(target(container("a", overworld, 5000, stacks(1)), range = null))
    }

    @Test fun `ein grosses Lager ausser Reichweite verdraengt die Kiste vor Ort nicht`() =
        assertEquals("hier", near(container("weit", overworld, 900, stacks(20)), container("hier", overworld, 9, stacks(1, each = 1))))

    @Test fun `ist vor Ort alles voll, hilft die weiter entfernte`() =
        assertEquals("weit", assertIs<SortTarget.Far>(target(container("voll", overworld, 2, stacks(27)), container("weit", overworld, 90, stacks(1)))).hit.container.id)

    @Test fun `nur in einer anderen Welt`() {
        val away = container("n", nether, 0, stacks(1))
        assertEquals(nether, assertIs<SortTarget.Away>(target(away)).hit.place?.world)
        assertEquals(SortTarget.Full, target(away, container("voll", overworld, 2, stacks(27))))
        assertEquals(SortTarget.Full, target(container("n", nether, 0, stacks(27))))
    }

    @Test fun `Endertruhe ohne Ort in dieser Welt`() =
        assertEquals(null, assertIs<SortTarget.Away>(target(container("e", nether, 0, stacks(1), kind = StorageKind.ENDER_CHEST))).hit.place)

    @Test fun `verpackte Items machen keine Kiste zum Lager`() =
        assertEquals(SortTarget.None, target(container("a", overworld, 2, listOf(SlotEntry(0, box, 1, listOf(ItemCount(stone, 640)))))))

    @Test fun `verpackte Items zaehlen nicht zur Menge`() {
        val mixed = container("mixed", overworld, 2, listOf(SlotEntry(0, stone, 3), SlotEntry(1, box, 1, listOf(ItemCount(stone, 1000)))))
        assertEquals("lager", near(mixed, container("lager", overworld, 9, stacks(5))))
    }

    private fun many(vararg stock: StoredContainer) = storageFor(stock.toList(), stone, 64, overworld, BlockPoint(0, 64, 0), 64, all = true)

    @Test fun `alle Kisten nach Menge, ohne volle und ohne ferne`() {
        val found = assertIs<SortTarget.Many>(many(
            container("rest", overworld, 2, stacks(1, each = 16)), container("lager", overworld, 30, stacks(2)),
            container("voll", overworld, 3, stacks(27)), container("weit", overworld, 90, stacks(20)), container("nah", overworld, 5, stacks(2)),
        ))
        assertEquals(listOf("nah", "lager", "rest"), found.hits.map { it.container.id })
        assertEquals(listOf(1f, 1f, 0.125f), found.hits.map(found::share))
    }

    @Test fun `alle Kisten ohne Treffer in Reichweite nennt den Grund`() {
        assertIs<SortTarget.Far>(many(container("weit", overworld, 90, stacks(1))))
        assertEquals(SortTarget.Full, many(container("voll", overworld, 3, stacks(27))))
        assertEquals(SortTarget.None, many())
    }

    @Test fun `ein Rest zaehlt als Lager, wenn es sonst keines gibt`() {
        val rest = listOf(container("rest", overworld, 2, stacks(1, each = 3)))
        val player = BlockPoint(0, 64, 0)
        assertEquals("rest", (storageFor(rest, stone, 64, overworld, player, 64) as SortTarget.Near).hit.container.id)
        assertEquals(listOf("rest"), storagesFor(rest, mapOf(stone to 64), overworld, player, 64).getValue(stone).map { it.container.id })
    }

    @Test fun `Lager fuer mehrere Items zugleich, ohne Reste, volle und ferne Kisten`() {
        val found = storagesFor(
            listOf(
                container("stein", overworld, 5, stacks(10)), container("gemischt", overworld, 9, stacks(5) + SlotEntry(20, dirt, 3)),
                container("rest", overworld, 2, stacks(1, each = 3)), container("voll", overworld, 2, stacks(27)), container("weit", overworld, 90, stacks(9)),
                container("fremd", foreign, 1, stacks(9)), container("nether", nether, 1, stacks(9)),
                container("verpackt", overworld, 3, listOf(SlotEntry(0, box, 1, listOf(ItemCount(dirt, 640))))),
            ),
            mapOf(stone to 64, dirt to 64, box to 1, ItemKey("minecraft:apple") to 64), overworld, BlockPoint(0, 64, 0), 64,
        )
        assertEquals(
            mapOf(stone to listOf("stein", "gemischt"), dirt to listOf("gemischt"), box to listOf("verpackt")),
            found.mapValues { (_, hits) -> hits.map { it.container.id } },
        )
    }

    @Test fun `andere Server und fremde Items zaehlen nicht`() {
        assertEquals(SortTarget.None, target(container("f", foreign, 1, stacks(1)), container("d", overworld, 1, stacks(1, dirt))))
    }
}
