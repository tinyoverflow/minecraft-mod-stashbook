package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.stashbook.client.Marker
import me.tinyoverflow.stashbook.client.Session
import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.core.HitGroup
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack

/** Was in der Zeile eines Behälters außer dem Namen steht. [tooltip] folgt auf Name und Ort. */
class RowTexts(val count: String, val details: String, val tooltip: List<String>)

/** Ein Behälter für [ContainerTile] und `container_list.xml`. Die Texte entstehen erst, wenn die Zeile zu sehen ist. */
class ContainerRow(val hit: Hit, val group: HitGroup?, private val labels: Labels, texts: (Hit) -> RowTexts) {
    private val texts by lazy { texts(hit) }
    val icon: ItemStack get() = labels.icon(hit.container.kind)
    val name: String get() = labels.name(hit.container)
    val count: String get() = texts.count
    val details: String get() = texts.details
    val world: String by lazy { group?.let(labels::title).orEmpty() }

    /** In dieser Welt ist der Spieler. */
    val here: Boolean get() = group is HitGroup.Current
    val tooltip: List<Component> by lazy {
        val where = listOfNotNull(labels.kind(hit.container.kind), labels.coordinates(hit)).joinToString(" · ")
        tooltipOf(listOf(name, where) + this.texts.tooltip)
    }

    val marked: Boolean get() = Marker.isMarked(hit.container.id)

    /** Endertruhen ohne Ort in dieser Welt lassen sich nicht zeigen. */
    val canMark: Boolean get() = hit.place != null

    /** Markiert den Behälter oder hebt es auf. Das Buch bleibt offen. */
    fun toggleMark() {
        Session.stash?.let { Marker.toggle(it, hit) }
    }

    companion object {
        fun of(groups: List<HitGroup>, labels: Labels, texts: (Hit) -> RowTexts): List<ContainerRow> =
            groups.flatMap { group -> group.hits.map { ContainerRow(it, group, labels, texts) } }
    }
}

/** Erste Zeile hell, die anderen grau. Leere fallen weg. */
internal fun tooltipOf(lines: List<String>): List<Component> = lines.filter { it.isNotEmpty() }
    .mapIndexed { i, line -> Component.literal(line).withColor(if (i == 0) 0xffffff else 0xaaaaaa) }
