package me.tinyoverflow.stashbook.client

import me.tinyoverflow.stashbook.core.BlockPoint
import me.tinyoverflow.stashbook.core.ItemCount
import me.tinyoverflow.stashbook.core.ItemKey
import me.tinyoverflow.stashbook.core.KnownWorld
import me.tinyoverflow.stashbook.core.Label
import me.tinyoverflow.stashbook.core.Place
import me.tinyoverflow.stashbook.core.SlotEntry
import me.tinyoverflow.stashbook.core.StashState
import me.tinyoverflow.stashbook.core.StorageKind
import me.tinyoverflow.stashbook.core.StoredContainer
import me.tinyoverflow.stashbook.core.WorldKey
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.ListTag
import net.minecraft.nbt.StringTag
import java.time.Instant

/** Dateiformat. Orte verweisen über ihre Nummer auf die Weltenliste, damit sie klein bleiben. */
object StashNbt {
    const val SCHEMA = 1

    class NewerVersion(schema: Int) : Exception("Schema $schema ist neuer als $SCHEMA")

    fun write(state: StashState): CompoundTag {
        val groups = LinkedHashMap<WorldKey, String>()
        state.worlds.forEach { groups[it.key] = it.group }
        val names = state.worlds.associate { it.key to it.name }
        (state.containers.flatMap { it.places } + state.excluded).forEach { groups.putIfAbsent(it.world, "") }
        val index = groups.keys.withIndex().associate { (i, key) -> key to i }

        fun place(place: Place) = CompoundTag().apply {
            putInt("world", index.getValue(place.world))
            putInt("x", place.pos.x)
            putInt("y", place.pos.y)
            putInt("z", place.pos.z)
        }
        return CompoundTag().apply {
            putInt("schema", SCHEMA)
            putString("server", state.server)
            put("worlds", groups.entries.toTagList { (key, group) ->
                CompoundTag().apply {
                    putString("dimension", key.dimension)
                    putLong("seed", key.seedHash)
                    putString("group", group)
                    names[key]?.let { putString("name", it) }
                }
            })
            put("containers", state.containers.toTagList { container ->
                CompoundTag().apply {
                    putString("id", container.id)
                    putString("group", container.group)
                    putString("kind", container.kind.name)
                    container.name?.let { putString("name", it) }
                    putInt("size", container.size)
                    putLong("seen", container.lastSeen.toEpochMilli())
                    put("places", container.places.toTagList(::place))
                    put("slots", container.slots.toTagList(::slot))
                    if (container.labels.isNotEmpty()) put("labels", container.labels.toTagList(::label))
                }
            })
            put("excluded", state.excluded.toTagList(::place))
            put("excluded_ender", ListTag().apply { state.excludedEnder.forEach { add(StringTag.valueOf(it)) } })
        }
    }

    /** Wirft bei fehlenden Angaben. Der Aufrufer legt die Datei dann beiseite. */
    fun read(tag: CompoundTag): StashState {
        val schema = tag.getInt("schema").orElseThrow()
        if (schema > SCHEMA) throw NewerVersion(schema)
        val server = tag.getString("server").orElseThrow()
        val worlds = tag.tags("worlds").map {
            KnownWorld(
                key = WorldKey(server, it.getString("dimension").orElseThrow(), it.getLong("seed").orElseThrow()),
                group = it.getStringOr("group", ""),
                name = it.getString("name").orElse(null),
            )
        }

        fun place(tag: CompoundTag) = Place(
            worlds[tag.getInt("world").orElseThrow()].key,
            BlockPoint(tag.getInt("x").orElseThrow(), tag.getInt("y").orElseThrow(), tag.getInt("z").orElseThrow()),
        )
        return StashState(
            server = server,
            containers = tag.tags("containers").map {
                StoredContainer(
                    id = it.getString("id").orElseThrow(),
                    server = server,
                    group = it.getString("group").orElseThrow(),
                    places = it.tags("places").map(::place),
                    kind = StorageKind.valueOf(it.getString("kind").orElseThrow()),
                    name = it.getString("name").orElse(null),
                    size = it.getInt("size").orElseThrow(),
                    slots = it.tags("slots").map(::readSlot),
                    lastSeen = Instant.ofEpochMilli(it.getLong("seen").orElseThrow()),
                    labels = it.tags("labels").mapNotNull(::readLabel),
                )
            },
            worlds = worlds.filter { it.group.isNotEmpty() },
            excluded = tag.tags("excluded").map(::place).toSet(),
            excludedEnder = tag.strings("excluded_ender"),
        )
    }

    private fun CompoundTag.strings(key: String): Set<String> = getListOrEmpty(key).mapNotNull { it.asString().orElse(null) }.toSet()

    private fun label(label: Label) = CompoundTag().apply {
        when (label) {
            is Label.Single -> {
                putString("item", label.item.id)
                if (label.item.variant.isNotEmpty()) putString("variant", label.item.variant)
                (label.data as? StackTag)?.let { put("stack", it.tag) }
            }
            is Label.Group -> {
                putString("group", label.id)
                if (label.without.isNotEmpty()) put("without", ListTag().apply { label.without.forEach { add(StringTag.valueOf(it)) } })
            }
        }
    }

    private fun readLabel(tag: CompoundTag): Label? =
        tag.getString("group").map<Label> { Label.Group(it, tag.strings("without")) }.orElse(null) ?: if (tag.contains("item")) Label.Single(readItem(tag), tag.getCompound("stack").map(::StackTag).orElse(null)) else null

    private fun slot(entry: SlotEntry) = item(entry.item, entry.count).apply {
        putInt("slot", entry.slot)
        if (entry.contents.isNotEmpty()) put("contents", entry.contents.toTagList { item(it.item, it.count) })
        (entry.data as? StackTag)?.let { put("stack", it.tag) }
    }

    private fun readSlot(tag: CompoundTag) = SlotEntry(
        slot = tag.getInt("slot").orElseThrow(),
        item = readItem(tag),
        count = tag.getInt("count").orElseThrow(),
        contents = tag.tags("contents").map { ItemCount(readItem(it), it.getInt("count").orElseThrow()) },
        data = tag.getCompound("stack").map(::StackTag).orElse(null),
    )

    private fun item(key: ItemKey, count: Int) = CompoundTag().apply {
        putString("item", key.id)
        if (key.variant.isNotEmpty()) putString("variant", key.variant)
        putInt("count", count)
    }

    private fun readItem(tag: CompoundTag) = ItemKey(tag.getString("item").orElseThrow(), tag.getStringOr("variant", ""))

    private fun CompoundTag.tags(key: String): List<CompoundTag> = getListOrEmpty(key).compoundStream().toList()

    private fun <T> Iterable<T>.toTagList(write: (T) -> CompoundTag) = ListTag().also { list -> forEach { list.add(write(it)) } }
}
