package io.github.tinyoverflow.stashbook.core

import kotlin.test.Test
import kotlin.test.assertEquals

class LuminanceTest {
    private val white = 0xffffffff.toInt()
    private fun lum(vararg argb: Int) = averageLuminance(argb)

    @Test fun `Weiss ist ganz hell`() = assertEquals(255.0, lum(white), 0.01)
    @Test fun `Schwarz ist ganz dunkel`() = assertEquals(0.0, lum(0xff000000.toInt()), 0.01)
    @Test fun `Gruen wiegt am meisten`() = assertEquals(150.45, lum(0xff00ff00.toInt()), 0.01)
    @Test fun `durchsichtige Pixel zaehlen nicht`() = assertEquals(255.0, lum(white, 0x00000000), 0.01)
    @Test fun `nur durchsichtige Pixel ergeben null`() = assertEquals(0.0, lum(0x00ffffff, 0), 0.01)
    @Test fun `Durchschnittsfarbe ist deckend`() = assertEquals(0xff800080.toInt(), averageColor(intArrayOf(0xffff0000.toInt(), 0xff0000ff.toInt())))
}
