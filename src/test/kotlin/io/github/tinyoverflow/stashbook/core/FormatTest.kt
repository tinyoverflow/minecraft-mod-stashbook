package io.github.tinyoverflow.stashbook.core

import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals

class FormatTest {
    private val berlin = ZoneId.of("Europe/Berlin")
    private val now = Instant.parse("2026-12-24T08:00:00Z")

    @Test fun `kleine Mengen bleiben genau`() = assertEquals("999", compactCount(999, Locale.GERMANY))
    @Test fun `ab tausend gekuerzt`() = assertEquals("1,5k", compactCount(1472, Locale.GERMANY))
    @Test fun `Dezimalzeichen folgt der Sprache`() = assertEquals("1.5k", compactCount(1472, Locale.US))
    @Test fun `grosse Mengen ohne Nachkommastelle`() = assertEquals("123k", compactCount(123_456, Locale.GERMANY))
    @Test fun `Rundung ergibt nie 1000k`() = assertEquals("1,0M", compactCount(999_950, Locale.GERMANY))
    @Test fun `volle Menge mit Tausendertrennung`() = assertEquals("1.472", groupedCount(1472, Locale.GERMANY))
    @Test fun `heute zaehlt nach Kalendertag`() = assertEquals(0, daysAgo(Instant.parse("2026-12-23T23:30:00Z"), now, berlin))
    @Test fun `kurz vor Mitternacht war gestern`() = assertEquals(1, daysAgo(Instant.parse("2026-12-23T22:30:00Z"), now, berlin))
    @Test fun `verstellte Uhr ergibt heute`() = assertEquals(0, daysAgo(Instant.parse("2026-12-30T00:00:00Z"), now, berlin))
}
