package io.github.tinyoverflow.stashbook.client

import io.github.tinyoverflow.stashbook.core.ItemKey
import net.minecraft.client.Minecraft
import net.minecraft.core.HolderLookup
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.world.item.CreativeModeTab
import net.minecraft.world.item.CreativeModeTabs
import net.minecraft.world.item.Item

/** Ordnet Items den Gruppen des Kreativmenüs zu, auch denen anderer Mods. */
object ItemCategories {
    private var builtFor: HolderLookup.Provider? = null
    private var tabs: Map<Item, CreativeModeTab> = emptyMap()

    /** `null`, wenn das Item in keiner Gruppe steht. Steht es in mehreren, zählt die erste. */
    fun of(item: ItemKey): CreativeModeTab? {
        build()
        return tabs[BuiltInRegistries.ITEM.getValue(Identifier.parse(item.id))]
    }

    private fun build() {
        val client = Minecraft.getInstance()
        val player = client.player ?: return
        val connection = client.connection ?: return
        val registries = player.level().registryAccess()
        if (builtFor === registries) return
        val permitted = player.canUseGameMasterBlocks() && client.options.operatorItemsTab().get()
        if (CreativeModeTabs.tryRebuildTabContents(connection.enabledFeatures(), permitted, registries)) {
            // Das Kreativmenü füllt seine Suche nur, wenn es die Gruppen selbst aufbaut. Das ist ihm hier genommen.
            val items = CreativeModeTabs.searchTab().displayItems.toList()
            connection.searchTrees().updateCreativeTooltips(registries, items)
            connection.searchTrees().updateCreativeTags(items)
        }
        tabs = buildMap {
            for (tab in CreativeModeTabs.allTabs()) {
                if (tab.type == CreativeModeTab.Type.CATEGORY) tab.displayItems.forEach { putIfAbsent(it.item, tab) }
            }
        }
        builtFor = registries
    }
}
