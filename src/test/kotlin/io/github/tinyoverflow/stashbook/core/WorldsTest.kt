package io.github.tinyoverflow.stashbook.core

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class WorldsTest {
    @Test fun `zufaellige Kennung wird ersetzt`() {
        val template = assertNotNull(worldTemplate("x:insel_3fa9c1d27b40"))
        assertEquals(template, worldTemplate("x:insel_77b0e4a91c55"))
        assertNotEquals(template, worldTemplate("x:garten_77b0e4a91c55"))
    }

    @Test fun `UUID ist eine Kennung`() = assertEquals(
        assertNotNull(worldTemplate("x:insel/0b7c2c1e-93f1-4c53-8f3e-1f1f0a2b3c4d")),
        worldTemplate("x:insel/9d1f7a52-0c1b-4e0e-a1c2-5b6c7d8e9f00"),
    )

    @Test fun `feste Namen haben keine Kennung`() {
        for (name in listOf("x:gebiet2", "minecraft:overworld", "x:facade_deadbeef", "x:welt_1234567", "x:insel3fa9c1d27b40")) {
            assertNull(worldTemplate(name), name)
        }
    }
}
