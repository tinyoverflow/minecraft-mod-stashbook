package io.github.tinyoverflow.stashbook.client

import io.github.tinyoverflow.stashbook.core.StackData
import net.minecraft.core.HolderLookup
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtOps
import net.minecraft.world.item.ItemStack

/** Vollständiges Item als Rohdaten. So bleiben auch Items erhalten, die gerade niemand lesen kann. */
data class StackTag(val tag: CompoundTag) : StackData

object ItemData {
    fun encode(stack: ItemStack, registries: HolderLookup.Provider): StackTag? =
        ItemStack.CODEC.encodeStart(registries.createSerializationContext(NbtOps.INSTANCE), stack)
            .result().map { (it as? CompoundTag)?.let(::StackTag) }.orElse(null)

    /** `null`, wenn das Item nicht mehr lesbar ist, etwa weil seine Mod fehlt. */
    fun decode(data: StackData?, registries: HolderLookup.Provider): ItemStack? {
        val tag = (data as? StackTag)?.tag ?: return null
        return ItemStack.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), tag).result().orElse(null)
    }
}
