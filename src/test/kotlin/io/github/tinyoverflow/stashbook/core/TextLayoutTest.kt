package io.github.tinyoverflow.stashbook.core

import kotlin.test.Test
import kotlin.test.assertEquals

class TextLayoutTest {
    private val w: (String) -> Int = { it.length }
    @Test fun `kurzer Text bleibt`() = assertEquals("Fass", fitText("Fass", 10, w))
    @Test fun `langer Text endet mit Auslassung`() = assertEquals("Kupferlag…", fitText("Kupferlager Süd", 10, w))
    @Test fun `kein Leerzeichen vor der Auslassung`() = assertEquals("Lager…", fitText("Lager Süden", 7, w))
    @Test fun `halbiert keine Surrogatpaare`() = assertEquals("ab…", fitText("ab😀cd", 4, w))
    @Test fun `bricht an Wortgrenzen um`() = assertEquals(listOf("Gewachster", "Kupferblock"), wrapText("Gewachster Kupferblock", 12, w))
    @Test fun `kuerzt die letzte Zeile`() = assertEquals(listOf("Gewachster", "geschnitte…"), wrapText("Gewachster geschnittener Kupferblock", 11, w))
    @Test fun `ein zu langes Wort wird gekuerzt`() = assertEquals(listOf("Donaudamp…"), wrapText("Donaudampfschiff", 10, w))
    @Test fun `Breite null endet`() = assertEquals("", fitText("abc", 0, w))
    @Test fun `Buch bleibt bei genug Platz unveraendert`() = assertEquals(1f, bookScale(480, 270, 413, 220))
    @Test fun `Buch schrumpft auf kleine Fenster`() = assertEquals(304f / 413f, bookScale(320, 240, 413, 220), 0.001f)
}
