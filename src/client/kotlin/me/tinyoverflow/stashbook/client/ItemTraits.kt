package me.tinyoverflow.stashbook.client

import me.tinyoverflow.stashbook.core.ItemCount
import me.tinyoverflow.stashbook.core.ItemKey
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.ItemStackTemplate

/** Übersetzt Items in die Begriffe des Kerns. */
object ItemTraits {
    fun key(stack: ItemStack): ItemKey = ItemKey(BuiltInRegistries.ITEM.getKey(stack.item).toString(), variant(stack))

    /** Nur was Items wirklich verschieden macht. Name, Beschreibung und Haltbarkeit trennen nicht. */
    private fun variant(stack: ItemStack): String = buildList {
        stack.get(DataComponents.STORED_ENCHANTMENTS)?.takeUnless { it.isEmpty }?.let { stored ->
            addAll(stored.entrySet().map { "${it.key.registeredName}=${it.intValue}" }.sorted())
        }
        stack.get(DataComponents.POTION_CONTENTS)?.let { contents ->
            contents.potion().ifPresent { add("potion=${it.registeredName}") }
            addAll(contents.customEffects().map { "effect=${it.effect.registeredName}/${it.amplifier}/${it.duration}" }.sorted())
        }
        val model = stack.get(DataComponents.ITEM_MODEL)
        if (model != stack.item.components().get(DataComponents.ITEM_MODEL)) add("model=$model")
        stack.get(DataComponents.CUSTOM_MODEL_DATA)?.let { add("data=$it") }
    }.joinToString(";")

    /** Alles in Shulker-Kisten und Bündeln, auch ineinander verschachtelt, je Verpackung gezählt. */
    fun contents(stack: ItemStack): List<ItemCount> {
        val counts = LinkedHashMap<ItemKey, Int>()
        collect(stack, 1, counts)
        return counts.map { (item, count) -> ItemCount(item, count) }
    }

    /** Dieses Item und alles darin, mit der Größe seiner Stapel. */
    fun stackSizes(stack: ItemStack, sizes: MutableMap<ItemKey, Int>) {
        sizes[key(stack)] = stack.maxStackSize
        for (template in packed(stack)) stackSizes(template.create(), sizes)
    }

    fun packed(stack: ItemStack): List<ItemStackTemplate> =
        stack.get(DataComponents.CONTAINER)?.nonEmptyItems()?.toList().orEmpty() +
            stack.get(DataComponents.BUNDLE_CONTENTS)?.items().orEmpty()

    private fun collect(stack: ItemStack, times: Int, counts: MutableMap<ItemKey, Int>) {
        for (template in packed(stack)) {
            val inner = template.create()
            counts.merge(key(inner), inner.count * times, Int::plus)
            collect(inner, inner.count * times, counts)
        }
    }
}
