package io.github.tinyoverflow.stashbook.core

import kotlin.math.roundToInt

/** Mittlere Helligkeit von 0 bis 255, nach Deckkraft gewichtet. Ohne sichtbare Pixel 0. */
fun averageLuminance(argb: IntArray): Double {
    val (red, green, blue) = average(argb)
    return 0.30 * red + 0.59 * green + 0.11 * blue
}

/** Mittlere Farbe, immer deckend. */
fun averageColor(argb: IntArray): Int {
    val (red, green, blue) = average(argb).map { it.roundToInt() }
    return (0xff shl 24) or (red shl 16) or (green shl 8) or blue
}

private fun average(argb: IntArray): List<Double> {
    var weight = 0L
    val sums = LongArray(3)
    for (pixel in argb) {
        val alpha = (pixel ushr 24).toLong()
        weight += alpha
        sums[0] += alpha * (pixel shr 16 and 0xff)
        sums[1] += alpha * (pixel shr 8 and 0xff)
        sums[2] += alpha * (pixel and 0xff)
    }
    return sums.map { if (weight == 0L) 0.0 else it.toDouble() / weight }
}
