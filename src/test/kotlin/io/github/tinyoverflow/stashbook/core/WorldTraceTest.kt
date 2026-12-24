package io.github.tinyoverflow.stashbook.core

import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals

class WorldTraceTest {
    private val trace = WorldTrace(
        time = Instant.parse("2026-12-24T10:15:30Z"),
        arrival = Arrival.RESPAWN,
        key = WorldKey("mc.example", "minecraft:the_nether", -2),
        dimensionType = "minecraft:the_nether",
        levels = listOf("minecraft:overworld", "minecraft:the_nether"),
        brand = "Paper",
        note = "Farmwelt",
    )

    @Test fun `Zeile enthaelt alle Felder in fester Reihenfolge`() = assertEquals(
        "2026-12-24T10:15:30Z\tRESPAWN\tmc.example\tminecraft:the_nether\tfffffffffffffffe\t" +
            "minecraft:the_nether\tminecraft:overworld,minecraft:the_nether\tPaper\tFarmwelt",
        trace.toLine(),
    )

    @Test fun `Seed Hash ist immer 16 Stellen lang`() =
        assertEquals("000000000000002a", trace.copy(key = trace.key.copy(seedHash = 42)).toLine().split("\t")[4])

    @Test fun `Tabs und Umbrueche zerstoeren die Zeile nicht`() =
        assertEquals(listOf("a b", "c  d"), trace.copy(brand = "a\tb", note = "c\r\nd").toLine().split("\t").takeLast(2))

    @Test fun `fehlende Angaben sind ein Strich`() =
        assertEquals(listOf("-", "-"), trace.copy(brand = null, note = null).toLine().split("\t").takeLast(2))
}
