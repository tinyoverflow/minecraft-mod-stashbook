package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.stashbook.client.ItemData
import me.tinyoverflow.stashbook.client.ItemGroups
import me.tinyoverflow.stashbook.client.ItemTraits
import me.tinyoverflow.stashbook.core.Hit
import me.tinyoverflow.stashbook.core.HitGroup
import me.tinyoverflow.stashbook.core.ItemKey
import me.tinyoverflow.stashbook.core.Label
import me.tinyoverflow.stashbook.core.SlotEntry
import me.tinyoverflow.stashbook.core.StackData
import me.tinyoverflow.stashbook.core.StorageKind
import me.tinyoverflow.stashbook.core.StoredContainer
import me.tinyoverflow.stashbook.core.WorldKey
import me.tinyoverflow.stashbook.core.cleanName
import me.tinyoverflow.stashbook.core.compactCount
import me.tinyoverflow.stashbook.core.daysAgo
import me.tinyoverflow.stashbook.core.groupedCount
import net.minecraft.client.Minecraft
import net.minecraft.client.gui.screens.Screen
import net.minecraft.client.resources.language.I18n
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.enchantment.Enchantment
import java.text.Collator
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Übersetzt Kerndaten in Texte und Symbole der Spielsprache. */
class Labels(private val client: Minecraft, stock: List<StoredContainer>, private val givenName: (WorldKey) -> String?) {
    private val locale: Locale = Locale.forLanguageTag(client.languageManager.selected.replace('_', '-'))
    private val zone: ZoneId = ZoneId.systemDefault()
    private val stacks = HashMap<ItemKey, ItemStack>()
    private val names = HashMap<ItemKey, String>()

    /** Zu jedem Item mit Merkmalen ein gespeichertes Beispiel, bei verpackten die Verpackung. */
    private val samples: Map<ItemKey, StackData> by lazy {
        val found = HashMap<ItemKey, StackData>()
        for (container in stock) for (entry in container.slots) {
            val data = entry.data ?: continue
            if (entry.item.variant.isNotEmpty()) found.putIfAbsent(entry.item, data)
            for (inner in entry.contents) if (inner.item.variant.isNotEmpty()) found.putIfAbsent(inner.item, data)
        }
        found
    }

    fun stack(item: ItemKey): ItemStack = stacks.getOrPut(item) {
        samples[item]?.let(::decode)?.let { find(it, item) } ?: plain(item)
    }

    /** Das Item genau so, wie es im Behälter lag. */
    fun stack(entry: SlotEntry): ItemStack = entry.data?.let(::decode) ?: plain(entry.item)

    private fun plain(item: ItemKey) = ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(item.id)))

    private fun decode(data: StackData): ItemStack? = client.level?.let { ItemData.decode(data, it.registryAccess()) }

    private fun find(stack: ItemStack, item: ItemKey): ItemStack? {
        if (ItemTraits.key(stack) == item) return stack
        return ItemTraits.packed(stack).firstNotNullOfOrNull { find(it.create(), item) }
    }

    /** Reihenfolge von Namen in der Spielsprache, „Öl“ steht damit bei O. */
    fun names(): Comparator<Any> = Collator.getInstance(locale)

    fun name(item: ItemKey): String = names.getOrPut(item) {
        val stack = stack(item)
        if (stack.isEmpty) item.id else name(stack, item)
    }

    private fun name(stack: ItemStack, item: ItemKey): String {
        val name = cleanName(stack.hoverName.string) ?: item.id
        val stored = stack.get(DataComponents.STORED_ENCHANTMENTS)?.entrySet().orEmpty()
        return if (stored.isEmpty()) name
        else name + ": " + stored.map { Enchantment.getFullname(it.key, it.intValue).string }.sorted().joinToString()
    }

    /** Tooltip wie im Inventar. Items von entfernten Mods zeigen nur ihre ID. */
    fun tooltip(stack: ItemStack, item: ItemKey): List<Component> =
        if (stack.isEmpty) listOf(Component.literal(item.id)) else Screen.getTooltipFromItem(client, stack)

    fun icon(kind: StorageKind): ItemStack = when (kind) {
        StorageKind.CHEST, StorageKind.LARGE_CHEST -> CHEST
        StorageKind.BARREL -> BARREL
        StorageKind.SHULKER_BOX -> SHULKER
        StorageKind.ENDER_CHEST -> ENDER
    }

    /** „Nur Weiße Wolle“ oder „Wolle“. */
    fun label(label: Label): String = when (label) {
        is Label.Single -> tr("stashbook.label.single", stack(label).let { if (it.isEmpty) label.item.id else name(it, label.item) })
        is Label.Group -> ItemGroups.name(label.id).string
    }

    fun icon(label: Label): ItemStack = when (label) {
        is Label.Single -> stack(label)
        is Label.Group -> ItemGroups.icon(label.id)
    }

    private fun stack(label: Label.Single): ItemStack = label.data?.let(::decode) ?: stack(label.item)

    fun kind(kind: StorageKind): String = tr(
        when (kind) {
            StorageKind.CHEST -> "container.chest"
            StorageKind.LARGE_CHEST -> "container.chestDouble"
            StorageKind.BARREL -> "container.barrel"
            StorageKind.SHULKER_BOX -> "container.shulkerBox"
            StorageKind.ENDER_CHEST -> "container.enderchest"
        },
    )

    fun name(container: StoredContainer): String = container.name ?: kind(container.kind)

    /** Name vom Spieler, sonst der Vorschlag. */
    fun world(world: WorldKey): String = givenName(world) ?: suggested(world)

    /** Serveradresse oder Name der Einzelspielerwelt. */
    fun server(server: String): String = when {
        server.startsWith("singleplayer:") || server.startsWith("lan:") -> server.substringAfter(':')
        server.startsWith("realm:") -> "Realm"
        else -> server
    }

    fun suggested(world: WorldKey): String = when (world.dimension) {
        "minecraft:overworld" -> tr("stashbook.world.overworld")
        "minecraft:the_nether" -> tr("stashbook.world.nether")
        "minecraft:the_end" -> tr("stashbook.world.end")
        else -> world.dimension.substringAfter(':').replace('_', ' ').replaceFirstChar { it.titlecase(locale) }
    }

    fun title(group: HitGroup): String = when (group) {
        is HitGroup.Current -> world(group.world)
        is HitGroup.Everywhere -> tr("stashbook.world.everywhere")
        is HitGroup.Other -> world(group.world)
    }

    /** Entfernung in der aktuellen Welt, sonst Koordinaten, bei Endertruhen nichts. */
    fun place(hit: Hit): String? {
        val distance = hit.distance ?: return coordinates(hit)
        return counted("stashbook.distance", distance.toLong())
    }

    fun coordinates(hit: Hit): String? = hit.place?.pos?.let { "${it.x}, ${it.y}, ${it.z}" }

    /** Name der Verpackung, wenn das Item nur in einer steckt. */
    fun packaging(hit: Hit, item: ItemKey): String? {
        if (!hit.packed) return null
        val entry = hit.container.slots.firstOrNull { it.packed(item) > 0 } ?: return null
        return name(entry.item)
    }

    fun seen(at: Instant): String = when (val days = daysAgo(at, Instant.now(), zone)) {
        0 -> tr("stashbook.seen.today")
        1 -> tr("stashbook.seen.yesterday")
        else -> tr("stashbook.seen.days", days)
    }

    fun seenExactly(at: Instant): String =
        tr("stashbook.seen.exact", seen(at), DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).withZone(zone).format(at))

    fun filled(container: StoredContainer): String = tr("stashbook.contents.filled", container.slots.size, container.size)

    /** Zeile eines Behälters mit Füllstand statt Menge. */
    fun fillTexts(hit: Hit) = RowTexts(
        count = "${hit.container.slots.size}/${hit.container.size}",
        details = listOfNotNull(place(hit), seen(hit.container.lastSeen)).joinToString(" · "),
        tooltip = listOf(filled(hit.container), seenExactly(hit.container.lastSeen)),
    )

    /** Steht auf einer Seite ohne Einträge. [nothingStored]: Es liegt nicht an der Suche, das ganze Buch ist leer. */
    fun emptyTitle(nothingStored: Boolean): String = tr(if (nothingStored) "stashbook.empty.title" else "stashbook.search.empty")
    fun emptyText(nothingStored: Boolean): String = if (nothingStored) tr("stashbook.empty.hint") else ""

    fun count(count: Long): String = groupedCount(count, locale)
    fun shortCount(count: Long): String = compactCount(count, locale)
    fun counted(key: String, count: Long): String = tr(if (count == 1L) "$key.one" else "$key.other", count(count))
    fun tr(key: String, vararg args: Any): String = I18n.get(key, *args)

    private companion object {
        val CHEST by lazy { ItemStack(Items.CHEST) }
        val BARREL by lazy { ItemStack(Items.BARREL) }
        val SHULKER by lazy { ItemStack(Items.SHULKER_BOX) }
        val ENDER by lazy { ItemStack(Items.ENDER_CHEST) }
    }
}
