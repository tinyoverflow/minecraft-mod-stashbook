package io.github.tinyoverflow.stashbook.client.book

import io.github.tinyoverflow.stashbook.core.Hit
import io.github.tinyoverflow.stashbook.core.HitGroup
import io.github.tinyoverflow.stashbook.core.ItemKey
import io.github.tinyoverflow.stashbook.core.StorageKind
import io.github.tinyoverflow.stashbook.core.StoredContainer
import io.github.tinyoverflow.stashbook.core.WorldKey
import io.github.tinyoverflow.stashbook.core.cleanName
import io.github.tinyoverflow.stashbook.core.compactCount
import io.github.tinyoverflow.stashbook.core.daysAgo
import io.github.tinyoverflow.stashbook.core.groupedCount
import net.minecraft.client.Minecraft
import net.minecraft.client.resources.language.I18n
import net.minecraft.core.registries.BuiltInRegistries
import net.minecraft.resources.Identifier
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.util.Locale

/** Übersetzt Kerndaten in Texte und Symbole der Spielsprache. */
class Labels(client: Minecraft) {
    private val locale: Locale = Locale.forLanguageTag(client.languageManager.selected.replace('_', '-'))
    private val zone: ZoneId = ZoneId.systemDefault()
    private val stacks = HashMap<ItemKey, ItemStack>()
    private val names = HashMap<ItemKey, String>()

    fun stack(item: ItemKey): ItemStack = stacks.getOrPut(item) {
        ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.parse(item.id)))
    }

    fun name(item: ItemKey): String = names.getOrPut(item) { cleanName(stack(item).hoverName.string) ?: item.id }

    fun icon(kind: StorageKind): ItemStack = when (kind) {
        StorageKind.CHEST, StorageKind.LARGE_CHEST -> CHEST
        StorageKind.BARREL -> BARREL
        StorageKind.SHULKER_BOX -> SHULKER
        StorageKind.ENDER_CHEST -> ENDER
    }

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

    fun world(world: WorldKey): String = when (world.dimension) {
        "minecraft:overworld" -> tr("stashbook.world.overworld")
        "minecraft:the_nether" -> tr("stashbook.world.nether")
        "minecraft:the_end" -> tr("stashbook.world.end")
        else -> world.dimension.substringAfter(':').replace('_', ' ').replaceFirstChar { it.titlecase(locale) }
    }

    fun title(group: HitGroup): String = when (group) {
        is HitGroup.Current -> tr("stashbook.world.here", world(group.world))
        is HitGroup.Everywhere -> tr("stashbook.world.everywhere")
        is HitGroup.Other -> world(group.world)
    }

    /** Entfernung in der aktuellen Welt, sonst Koordinaten, bei Endertruhen nichts. */
    fun place(hit: Hit): String? {
        val distance = hit.distance ?: return coordinates(hit)
        return counted("stashbook.distance", distance.toLong())
    }

    fun coordinates(hit: Hit): String? = hit.place?.pos?.let { "${it.x}, ${it.y}, ${it.z}" }

    /** Nennt die Verpackung, wenn das Item nur in einer steckt: „in Shulker-Kiste“. */
    fun packaging(hit: Hit, item: ItemKey): String? {
        if (!hit.packed) return null
        val entry = hit.container.slots.firstOrNull { it.packed(item) > 0 } ?: return null
        return tr("stashbook.packed", name(entry.item))
    }

    fun seen(at: Instant): String = when (val days = daysAgo(at, Instant.now(), zone)) {
        0 -> tr("stashbook.seen.today")
        1 -> tr("stashbook.seen.yesterday")
        else -> tr("stashbook.seen.days", days)
    }

    fun seenExactly(at: Instant): String =
        tr("stashbook.seen.exact", seen(at), DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).withZone(zone).format(at))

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
