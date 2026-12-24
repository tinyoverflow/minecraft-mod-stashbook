package io.github.tinyoverflow.stashbook.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class AbsenceTest {
    private val absence = Absence()
    private val places = List(4) { Place(WorldKey("s", "x:a", 1), BlockPoint(it, 64, 0)) }
    private fun missing(vararg index: Int) = index.associate { places[it] to false }
    private fun there(vararg index: Int) = index.associate { places[it] to true }

    @Test fun `fehlt erst nach fuenf Sekunden`() {
        assertEquals(emptyList(), absence.check(missing(0) + there(1), 0).remove)
        assertEquals(emptyList(), absence.check(missing(0) + there(1), 4900).remove)
        assertEquals(listOf(places[0]), absence.check(missing(0) + there(1), 5000).remove)
    }

    @Test fun `zwischendurch vorhanden beginnt von vorn`() {
        absence.check(missing(0) + there(1), 0)
        absence.check(there(0, 1), 3000)
        absence.check(missing(0) + there(1), 4000)
        assertEquals(emptyList(), absence.check(missing(0) + there(1), 8900).remove)
        assertEquals(listOf(places[0]), absence.check(missing(0) + there(1), 9000).remove)
    }

    @Test fun `entladener Chunk beginnt von vorn`() {
        absence.check(missing(0) + there(1), 0)
        absence.check(there(1), 3000)
        assertEquals(emptyList(), absence.check(missing(0) + there(1), 6000).remove)
    }

    @Test fun `die Frist laeuft nur solange der Ort zu sehen ist`() {
        val unseen = setOf(places[1])
        absence.check(missing(0) + there(1), 0, unseen)
        assertEquals(emptyList(), absence.check(missing(0) + there(1), 9000, unseen).remove)
        assertEquals(emptyList(), absence.check(missing(0) + there(1), 9100).remove)
        assertEquals(emptyList(), absence.check(missing(0) + there(1), 12100).remove)
        // Wegsehen hält die Frist an, ohne sie zurückzusetzen.
        assertEquals(emptyList(), absence.check(missing(0) + there(1), 30000, unseen).remove)
        assertEquals(emptyList(), absence.check(missing(0) + there(1), 30100).remove)
        assertEquals(emptyList(), absence.check(missing(0) + there(1), 32000).remove)
        assertEquals(listOf(places[0]), absence.check(missing(0) + there(1), 32100).remove)
    }

    @Test fun `ungesehene fehlende Orte loesen keinen Hinweis aus`() {
        absence.check(missing(0, 1, 2), 0, emptySet())
        assertFalse(absence.check(missing(0, 1, 2), 60000, emptySet()).wrongWorld)
    }

    @Test fun `alle drei fehlen heisst falsche Welt bis zum Weltwechsel`() {
        absence.check(missing(0, 1, 2), 0)
        val verdict = absence.check(missing(0, 1, 2), 5000)
        assertTrue(verdict.wrongWorld)
        assertEquals(emptyList(), verdict.remove)
        val later = absence.check(missing(0, 1, 2) + there(3), 20000)
        assertEquals(emptyList(), later.remove)
        assertFalse(later.wrongWorld, "Hinweis nur einmal")
        absence.reset()
        absence.check(missing(0) + there(1), 30000)
        assertEquals(listOf(places[0]), absence.check(missing(0) + there(1), 35000).remove)
    }

    @Test fun `zwei von zwei und drei von vier werden entfernt`() {
        absence.check(missing(0, 1), 0)
        assertEquals(2, absence.check(missing(0, 1), 5000).remove.size)
        absence.reset()
        absence.check(missing(0, 1, 2) + there(3), 0)
        assertEquals(3, absence.check(missing(0, 1, 2) + there(3), 5000).remove.size)
    }

    @Test fun `gezaehlt werden Behaelter nicht Haelften`() {
        val halves: (Set<Place>) -> Int = { it.size / 2 }
        absence.check(missing(0, 1, 2, 3), 0, containers = halves)
        assertEquals(4, absence.check(missing(0, 1, 2, 3), 5000, containers = halves).remove.size)
    }
}
