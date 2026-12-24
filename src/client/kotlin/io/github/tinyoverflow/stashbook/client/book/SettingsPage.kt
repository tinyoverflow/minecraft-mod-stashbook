package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.stashbook.client.Settings
import io.github.tinyoverflow.stashbook.client.skin.Design
import io.github.tinyoverflow.stashbook.client.skin.Skins
import io.github.tinyoverflow.stashbook.core.wrapText

/** Einstellungen. Jede Änderung wird sofort gespeichert. */
class SettingsPage(private val labels: Labels) {
    fun draw(pen: Pen) {
        val colors = pen.skin.page
        pen.textCenter(labels.tr("stashbook.tab.settings"), 101, 13, colors.heading, colors.shadow)
        pen.line(40, 23, 122, colors.line)
        pen.text(labels.tr("stashbook.settings.design"), 16, 34, colors.muted, colors.shadow)
        for (design in Design.entries) {
            val area = area(design)
            val key = "stashbook.settings.design.${design.name.lowercase()}"
            if (design == Skins.design) pen.skin.selection(pen.g, area.x, area.y, area.w, area.h, onList = false)
            pen.text(labels.tr(key), area.x + 6, area.y + 4, colors.text, colors.shadow)
            pen.text(labels.tr("$key.hint"), area.x + 6, area.y + 14, colors.muted, colors.shadow)
        }
        if (Skins.design == Design.PACK && Skins.serverOverride) {
            paragraph(pen, "stashbook.settings.design.server_override", 16, 134, colors.heading)
        }
        val state = labels.tr(if (Settings.autoTrack) "options.on" else "options.off")
        pen.button(AUTO_BUTTON, labels.tr("stashbook.settings.auto", state))
        paragraph(pen, "stashbook.settings.auto.hint", 208, 55, colors.muted)
        paragraph(pen, "stashbook.settings.more", 208, 180, colors.muted)
    }

    private fun paragraph(pen: Pen, key: String, x: Int, y: Int, color: Int) =
        wrapText(labels.tr(key), 170, pen.measure, maxLines = 4).forEachIndexed { i, line ->
            pen.text(line, x, y + i * 10, color, pen.skin.page.shadow)
        }

    fun click(x: Double, y: Double): Boolean {
        if (AUTO_BUTTON.contains(x, y)) Settings.autoTrack = !Settings.autoTrack
        else Settings.design = Design.entries.firstOrNull { area(it).contains(x, y) } ?: return false
        Settings.save()
        return true
    }

    companion object {
        val AUTO_BUTTON = Area(206, 32, 176, 17)

        fun area(design: Design) = Area(14, 46 + design.ordinal * 28, 176, 26)
    }
}
