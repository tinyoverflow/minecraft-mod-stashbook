package io.github.tinyoverflow.stashbook.client.book

import kotlin.math.roundToInt

data class Area(val x: Int, val y: Int, val w: Int, val h: Int) {
    val centerX get() = x + w / 2.0
    val centerY get() = y + h / 2.0
    fun contains(px: Double, py: Double) = px >= x && px < x + w && py >= y && py < y + h
}

/** Scrollstand eines sichtbaren Ausschnitts [view] mit Leiste an [barX]. */
class ScrollArea(val view: Area, private val barX: Int) {
    var content = 0
        set(value) {
            field = value
            offset = offset
        }
    var offset = 0
        set(value) {
            field = value.coerceIn(0, max)
        }
    val max get() = (content - view.h).coerceAtLeast(0)
    val scrolls get() = max > 0
    private val bar = Area(barX, view.y, BAR_WIDTH, view.h)
    private val thumbHeight get() = (view.h * view.h / content.coerceAtLeast(1)).coerceIn(MIN_THUMB, view.h)
    private val thumbTop get() = view.y + if (scrolls) (view.h - thumbHeight) * offset / max else 0
    private var grabbedAt: Double? = null

    fun reset() {
        offset = 0
    }

    fun grab(x: Double, y: Double): Boolean {
        if (!scrolls || !bar.contains(x, y)) return false
        val onThumb = y >= thumbTop && y < thumbTop + thumbHeight
        grabbedAt = if (onThumb) y - thumbTop else thumbHeight / 2.0
        drag(y)
        return true
    }

    fun drag(y: Double): Boolean {
        val grabbed = grabbedAt ?: return false
        offset = ((y - grabbed - view.y) * max / (view.h - thumbHeight).coerceAtLeast(1)).roundToInt()
        return true
    }

    fun release() {
        grabbedAt = null
    }

    fun draw(pen: Pen) {
        if (scrolls) pen.skin.scrollbar(pen.g, barX, view.y, view.h, thumbTop, thumbHeight)
    }

    private companion object {
        const val BAR_WIDTH = 5
        const val MIN_THUMB = 12
    }
}
