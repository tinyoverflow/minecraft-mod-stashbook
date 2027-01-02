package me.tinyoverflow.stashbook.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StashTest {
    private fun world(name: String, seed: Long = 1) = WorldKey("mc.example", name, seed)
    private val a = world("x:a")
    private val b = world("x:b")
    private val c = world("x:c")
    private val stash = Stash(StashState("mc.example")).apply { arrive(a, Arrival.LOGIN, listOf("x:a", "x:b")) }
    private var clock = 0L

    private fun at(x: Int, world: WorldKey = a) = Place(world, BlockPoint(x, 64, 0))
    private fun capture(place: Place, count: Int, kind: StorageKind = StorageKind.CHEST, half: Int? = null, name: String? = null) = Capture(
        place, half?.let { BlockPoint(it, 64, 0) }, kind, name, if (half == null) 27 else 54,
        listOf(SlotEntry(0, ItemKey("x:stein"), count)), Instant.ofEpochSecond(++clock),
    )
    private fun ender(place: Place, count: Int) = capture(place, count, StorageKind.ENDER_CHEST)
    private val all get() = stash.state.containers
    private val counts get() = all.map { it.slots.single().count }

    @Test fun `erneutes Erfassen ersetzt den Inhalt`() {
        stash.track(capture(at(0), 1))
        val id = all.single().id
        stash.track(capture(at(0), 2, name = "Lager"))
        assertEquals(id, all.single().id)
        assertEquals(2, counts.single())
        assertEquals("Lager", all.single().name)
    }

    @Test fun `einfache Truhe waechst und schrumpft unter gleicher id`() {
        stash.track(capture(at(0), 1))
        val id = all.single().id
        assertTrue(stash.update(capture(at(1), 2, StorageKind.LARGE_CHEST, half = 0)))
        assertEquals(id, all.single().id)
        assertEquals(setOf(at(0), at(1)), all.single().places.toSet())
        assertTrue(stash.update(capture(at(1), 3)))
        assertEquals(id, all.single().id)
        assertEquals(listOf(at(1)), all.single().places)
        assertNull(stash.find(at(0), StorageKind.CHEST))
    }

    @Test fun `zwei Truhen werden zu einer grossen`() {
        stash.track(capture(at(0), 1))
        stash.track(capture(at(1), 2))
        stash.update(capture(at(0), 3, StorageKind.LARGE_CHEST, half = 1))
        assertEquals(listOf(3), counts)
    }

    @Test fun `unbekannte Behaelter werden nicht aktualisiert`() {
        assertFalse(stash.update(capture(at(0), 1)))
        assertFalse(stash.update(ender(at(1), 1)))
        assertTrue(all.isEmpty())
    }

    @Test fun `Endertruhe hat einen Eintrag je Unterserver`() {
        stash.track(ender(at(0), 1))
        assertTrue(stash.update(ender(at(9), 2)))
        assertEquals(listOf(at(0), at(9)), all.single().places)
        assertEquals(listOf(2), counts)
        stash.arrive(c, Arrival.LOGIN, listOf("x:c"))
        assertFalse(stash.update(ender(at(0, c), 5)))
        stash.track(ender(at(0, c), 5))
        assertEquals(listOf(2, 5), counts)
    }

    @Test fun `fehlende Orte entfernen Behaelter aber nie Endertruhen`() {
        stash.track(capture(at(0), 1, StorageKind.LARGE_CHEST, half = 1))
        stash.track(ender(at(5), 2))
        assertTrue(stash.removePlace(at(0)).isEmpty())
        val left = all.first()
        assertEquals(listOf(at(1)), left.places)
        assertEquals(listOf(left), stash.removePlace(at(1)))
        assertTrue(stash.removePlace(at(5)).isEmpty())
        assertEquals(StorageKind.ENDER_CHEST, all.single().kind)
        assertTrue(all.single().places.isEmpty())
    }

    @Test fun `von Hand entfernte Behaelter bleiben ausgenommen`() {
        stash.track(capture(at(0), 1))
        stash.untrack(all.single().id)
        assertTrue(all.isEmpty())
        assertTrue(stash.isExcluded(at(0), StorageKind.CHEST))
        assertFalse(stash.isExcluded(at(0), StorageKind.ENDER_CHEST))
        stash.track(capture(at(0), 1))
        assertFalse(stash.isExcluded(at(0), StorageKind.CHEST))
    }

    @Test fun `entfernte Endertruhe ist an jedem Ort ausgenommen`() {
        stash.track(ender(at(0), 1))
        stash.untrack(all.single().id)
        assertTrue(stash.isExcluded(at(77), StorageKind.ENDER_CHEST))
        stash.track(ender(at(77), 1))
        assertFalse(stash.isExcluded(at(0), StorageKind.ENDER_CHEST))
    }

    @Test fun `abgebauter Behaelter hebt die Ausnahme auf`() {
        stash.track(capture(at(0), 1))
        stash.untrack(all.single().id)
        assertEquals(setOf(at(0)), stash.placesIn(a).keys)
        stash.removePlace(at(0))
        assertFalse(stash.isExcluded(at(0), StorageKind.CHEST))
    }

    @Test fun `Stand uebersteht einen Neustart`() {
        stash.track(capture(at(0), 1))
        stash.track(ender(at(3), 2))
        val again = Stash(stash.state)
        assertEquals(stash.state, again.state)
        assertTrue(again.update(capture(at(0), 4)))
        assertNotNull(again.find(at(99), StorageKind.ENDER_CHEST))
    }

    @Test fun `Behaelter an Orten zaehlen einmal`() {
        stash.track(capture(at(0), 1, StorageKind.LARGE_CHEST, half = 1))
        stash.track(capture(at(5), 1))
        assertEquals(2, stash.countAt(setOf(at(0), at(1), at(5), at(9))))
    }

    // Unterserver

    @Test fun `RESPAWN bleibt in der Gruppe LOGIN beginnt eine neue`() {
        stash.arrive(b, Arrival.RESPAWN, emptyList())
        stash.arrive(c, Arrival.LOGIN, emptyList())
        val groups = stash.state.worlds.associate { it.key to it.group }
        assertEquals(groups[a], groups[b])
        assertFalse(groups[c] == groups[a])
        stash.arrive(b, Arrival.LOGIN, emptyList())
        assertEquals(groups, stash.state.worlds.associate { it.key to it.group })
    }

    @Test fun `verbundene Gruppen teilen sich eine Endertruhe`() {
        stash.track(ender(at(0), 1))
        stash.arrive(b, Arrival.LOGIN, emptyList())
        stash.track(ender(at(5, b), 2))
        assertEquals(2, all.size)
        stash.arrive(a, Arrival.RESPAWN, emptyList())
        assertEquals(listOf(2), counts)
        assertEquals(setOf(at(0), at(5, b)), all.single().places.toSet())
        assertEquals(1, stash.state.worlds.map { it.group }.distinct().size)
    }

    // Abgelaufene Welten

    private val oldIsle = world("x:insel_3fa9c1d27b40", 7)
    private val newIsle = world("x:insel_77b0e4a91c55", 8)

    private fun visitOldIsle(levels: List<String> = listOf(oldIsle.dimension)) {
        stash.arrive(oldIsle, Arrival.LOGIN, levels)
        stash.track(capture(at(0, oldIsle), 1))
        stash.track(ender(at(1, oldIsle), 2))
        stash.arrive(a, Arrival.LOGIN, listOf("x:a"))
        assertEquals(2, all.size)
    }

    @Test fun `abgelaufene Welt verschwindet samt Behaeltern`() {
        visitOldIsle()
        assertEquals(listOf(oldIsle), stash.arrive(newIsle, Arrival.LOGIN, listOf(newIsle.dimension)))
        assertEquals(StorageKind.ENDER_CHEST, all.single().kind)
        assertTrue(all.single().places.isEmpty())
        assertFalse(stash.state.worlds.any { it.key == oldIsle })
        // Die neue Welt tritt an die Stelle der alten, ihre Endertruhe ist dieselbe.
        assertTrue(stash.update(ender(at(4, newIsle), 3)))
        assertEquals(listOf(3), counts)
    }

    @Test fun `Welt bleibt solange der Server sie nennt`() {
        visitOldIsle()
        assertTrue(stash.arrive(newIsle, Arrival.LOGIN, listOf(oldIsle.dimension, newIsle.dimension)).isEmpty())
        assertEquals(2, all.size)
    }

    @Test fun `ohne Weltenliste wird nichts geloescht`() {
        visitOldIsle()
        assertTrue(stash.arrive(newIsle, Arrival.LOGIN, emptyList()).isEmpty())
    }

    @Test fun `Weltenliste ohne die betretene Welt beweist nichts`() {
        visitOldIsle()
        assertTrue(stash.arrive(newIsle, Arrival.LOGIN, listOf("x:a")).isEmpty())
        assertEquals(2, all.size)
    }

    @Test fun `seit dem LOGIN besuchte Welt laeuft nicht ab`() {
        val levels = listOf("x:a", newIsle.dimension)
        stash.arrive(a, Arrival.LOGIN, levels)
        stash.arrive(oldIsle, Arrival.RESPAWN, levels)
        stash.track(capture(at(0, oldIsle), 1))
        assertTrue(stash.arrive(newIsle, Arrival.RESPAWN, levels).isEmpty())
        assertEquals(1, all.size)
        // Nach dem nächsten LOGIN ist die Liste neuer als der Besuch.
        stash.arrive(a, Arrival.LOGIN, levels)
        val next = world("x:insel_0c4d8e2f6a19", 9)
        assertEquals(listOf(oldIsle), stash.arrive(next, Arrival.RESPAWN, levels + next.dimension))
    }

    @Test fun `bekannte Nachbarinsel loescht nichts`() {
        stash.arrive(newIsle, Arrival.LOGIN, listOf(oldIsle.dimension, newIsle.dimension))
        visitOldIsle(listOf(oldIsle.dimension, newIsle.dimension))
        assertTrue(stash.arrive(newIsle, Arrival.LOGIN, listOf(newIsle.dimension)).isEmpty())
        assertEquals(2, all.size)
    }

    @Test fun `neue Welt erbt den Namen der abgelaufenen`() {
        visitOldIsle()
        stash.rename(oldIsle, "Insel")
        stash.arrive(newIsle, Arrival.LOGIN, listOf(newIsle.dimension))
        assertEquals("Insel", stash.worldName(newIsle))
    }

    // Welten benennen und löschen

    @Test fun `Weltname wird bereinigt und leer zurueckgesetzt`() {
        assertNull(stash.worldName(a))
        stash.rename(a, "  Mein \uE001 Lager ")
        assertEquals("Mein Lager", stash.worldName(a))
        assertEquals("Mein Lager", Stash(stash.state).worldName(a))
        stash.arrive(b, Arrival.RESPAWN, emptyList())
        assertEquals("Mein Lager", stash.worldName(a), "Name nach Weltwechsel")
        stash.rename(a, " \uE001 ")
        assertNull(stash.worldName(a))
        stash.rename(a, "x".repeat(50))
        assertEquals(32, stash.worldName(a)!!.length)
    }

    @Test fun `Welt loeschen laesst andere Welten und Endertruhen stehen`() {
        stash.track(capture(at(0), 1))
        stash.track(capture(at(1), 2, StorageKind.LARGE_CHEST, half = 2))
        stash.track(ender(at(5), 3))
        stash.arrive(b, Arrival.RESPAWN, emptyList())
        stash.track(capture(at(0, b), 4))
        stash.rename(a, "Alt")
        assertEquals(2, stash.countIn(a))
        stash.deleteWorld(a)
        assertEquals(0, stash.countIn(a))
        assertEquals(setOf(3, 4), counts.toSet())
        assertTrue(all.first { it.kind == StorageKind.ENDER_CHEST }.places.isEmpty())
        assertNull(stash.worldName(a))
    }

    @Test fun `Rueckkehr in eine geloeschte Welt loescht keine Nachbarwelt`() {
        val first = world("x:insel_${"a".repeat(8)}-1111-4111-8111-111111111111")
        val second = world("x:insel_${"b".repeat(8)}-2222-4222-8222-222222222222")
        assertNotNull(worldTemplate(first.dimension))
        assertEquals(worldTemplate(first.dimension), worldTemplate(second.dimension))
        val both = listOf(first.dimension, second.dimension)
        stash.arrive(first, Arrival.LOGIN, both)
        stash.arrive(second, Arrival.LOGIN, both)
        stash.track(capture(at(0, second), 7))
        stash.arrive(a, Arrival.LOGIN, listOf("x:a"))
        stash.deleteWorld(first)
        assertEquals(emptyList(), stash.arrive(first, Arrival.LOGIN, listOf(first.dimension)))
        assertEquals(1, stash.countIn(second))
    }

    @Test fun `Endertruhe wird nach dem Loeschen ihrer Welt wiedererkannt`() {
        stash.track(ender(at(5), 3))
        stash.arrive(b, Arrival.LOGIN, listOf("x:a", "x:b"))
        stash.deleteWorld(a)
        val again = Stash(stash.state)
        again.arrive(a, Arrival.LOGIN, listOf("x:a", "x:b"))
        assertTrue(again.update(ender(at(5), 4)))
        assertEquals(1, again.state.containers.size)
    }

    @Test fun `aktuelle Welt bleibt beim Loeschen in ihrer Gruppe`() {
        stash.track(ender(at(5), 3))
        stash.track(capture(at(0), 1))
        stash.track(capture(at(1), 1))
        stash.untrack(all.last().id)
        stash.rename(a, "Hier")
        val group = stash.state.worlds.single().group
        stash.deleteWorld(a)
        assertEquals(KnownWorld(a, group), stash.state.worlds.single())
        assertTrue(stash.state.excluded.isEmpty())
        assertTrue(stash.update(ender(at(9), 4)), "Endertruhe gehört nicht mehr dazu")
    }

    @Test fun `alles loeschen behaelt nur die aktuelle Welt`() {
        stash.track(capture(at(0), 1))
        stash.track(ender(at(5), 3))
        stash.untrack(all.last().id)
        stash.rename(a, "Hier")
        stash.arrive(b, Arrival.RESPAWN, emptyList())
        stash.clear()
        val state = stash.state
        assertEquals(StashState("mc.example", worlds = listOf(KnownWorld(b, state.worlds.single().group))), state)
        assertFalse(stash.update(capture(at(0), 1)))
    }

    @Test fun `Endertruhe und Truhe verdraengen sich am selben Ort`() {
        stash.track(capture(at(0), 1))
        val id = all.single().id
        assertEquals(id, stash.get(id)?.id)
        stash.track(ender(at(0), 2))
        assertEquals(StorageKind.ENDER_CHEST, all.single().kind)
        assertNull(stash.get(id))
        stash.track(capture(at(0), 3))
        assertTrue(all.first { it.kind == StorageKind.ENDER_CHEST }.places.isEmpty())
        assertEquals(2, all.size)
    }

    private val wool = Label.Group("x:wolle")
    private val brick = Label.Single(ItemKey("x:ziegel"))

    @Test fun `Etiketten ueberstehen das erneute Erfassen`() {
        stash.track(capture(at(0), 1))
        stash.label(all.single().id, listOf(wool, wool))
        stash.update(capture(at(0), 2))
        assertEquals(listOf<Label>(wool), all.single().labels)
        assertEquals(2, counts.single())
    }

    @Test fun `aus zwei Truhen wird eine mit beiden Etiketten`() {
        stash.track(capture(at(0), 1))
        stash.track(capture(at(1), 1))
        stash.label(all[0].id, listOf(wool))
        stash.label(all[1].id, listOf(wool, brick))
        stash.update(capture(at(0), 2, StorageKind.LARGE_CHEST, half = 1))
        assertEquals(setOf(wool, brick), all.single().labels.toSet())
    }
}
