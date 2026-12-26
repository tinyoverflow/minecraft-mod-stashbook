package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.stashbook.core.ItemTotal
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack

/** Ein Item mit seiner Gesamtmenge. */
open class StockItem(val total: ItemTotal, protected val labels: Labels) {
    val item: ItemStack get() = labels.stack(total.item)
    val name: String get() = labels.name(total.item)
    val count: String get() = labels.count(total.count)
    val shortCount: String get() = labels.shortCount(total.count)

    /** Die genaue Menge, solange sie unter ein Symbol passt. */
    val tileCount: String get() = count.takeIf { it.length <= 5 } ?: shortCount
    open val tooltip: List<Component> get() = tooltipOf(listOf(name, count))
}
