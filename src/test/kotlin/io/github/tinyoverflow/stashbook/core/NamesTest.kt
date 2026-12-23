package io.github.tinyoverflow.stashbook.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NamesTest {
    @Test fun `behaelt normale Namen samt Umlauten`() = assertEquals("Große Truhe", cleanName("Große Truhe"))
    @Test fun `entfernt Private Use der BMP`() = assertEquals("Lager", cleanName("\uE001\uF8FFLager\uE123"))
    @Test fun `entfernt Private Use der Ebenen 15 und 16`() =
        assertEquals("Lager", cleanName(String(Character.toChars(0xF0001)) + "Lager" + String(Character.toChars(0x10FFFD))))
    @Test fun `behaelt andere Zeichen ausserhalb der BMP`() = assertEquals("Kiste 😀", cleanName("Kiste 😀"))
    @Test fun `nur Bitmaps und Leerzeichen ergibt null`() = assertNull(cleanName("\uE001 \uE002  "))
    @Test fun `entfernt Formatierungscodes und Steuerzeichen`() = assertEquals("Lager", cleanName("§a§lLa\u0007g\u200Ber"))
    @Test fun `fasst Leerraum zusammen`() = assertEquals("Lager Süd", cleanName("  Lager \uE001 Süd "))
}
