package me.tinyoverflow.stashbook

import me.tinyoverflow.stashbook.client.ItemData
import me.tinyoverflow.stashbook.client.StackTag
import me.tinyoverflow.stashbook.client.StashNbt
import me.tinyoverflow.stashbook.client.StashStore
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
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext
import net.minecraft.client.Minecraft
import net.minecraft.core.component.DataComponents
import net.minecraft.core.registries.Registries
import net.minecraft.nbt.CompoundTag
import net.minecraft.nbt.NbtAccounter
import net.minecraft.nbt.NbtIo
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items
import net.minecraft.world.item.component.ItemContainerContents
import net.minecraft.world.item.enchantment.Enchantments
import java.nio.file.Files
import java.nio.file.Path
import java.time.Instant
import kotlin.io.path.name
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes

/** Speichern und Laden mit echten Items. Braucht eine Welt, weil Verzauberungen vom Server kommen. */
class StoreGameTest : FabricClientGameTest {
    override fun runTest(context: ClientGameTestContext) {
        context.worldBuilder().create().use {
            context.onClient { client ->
                roundTrip(client)
                unknownItemSurvives(client)
                damagedFileUsesBackup()
                bothDamaged()
                newerSchema()
                similarNames()
                delete()
            }
        }
    }

    private val world = WorldKey("a:b", "minecraft:overworld", -5)

    private fun state(vararg data: CompoundTag, server: String = "a:b") = StashState(
        server = server,
        containers = listOf(
            StoredContainer(
                "id-1", server, "g1", listOf(Place(world.copy(server = server), BlockPoint(1, -2, 3))), StorageKind.CHEST, "Lager", 27,
                data.mapIndexed { i, tag -> SlotEntry(i, ItemKey("x:$i", "v"), i + 1, listOf(ItemCount(ItemKey("x:drin"), 3)), StackTag(tag)) },
                Instant.ofEpochMilli(1234567), listOf(Label.Single(ItemKey("x:0", "v")), Label.Single(ItemKey("x:1")), Label.Group("wool"), Label.Group("soil", setOf("minecraft:flint"))),
            ),
            StoredContainer("id-2", server, "g1", emptyList(), StorageKind.ENDER_CHEST, null, 27, emptyList(), Instant.ofEpochMilli(5)),
        ),
        worlds = listOf(KnownWorld(world.copy(server = server), "g1", "Zuhause")),
        excluded = setOf(Place(world.copy(server = server), BlockPoint(9, 9, 9))),
        excludedEnder = setOf("g2"),
    )

    private fun roundTrip(client: Minecraft) {
        val registries = client.connection!!.registryAccess()
        val sword = ItemStack(Items.DIAMOND_SWORD)
        sword.set(DataComponents.CUSTOM_NAME, Component.literal("Klinge"))
        sword.enchant(registries.lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SHARPNESS), 5)
        val box = ItemStack(Items.SHULKER_BOX)
        box.set(DataComponents.CONTAINER, ItemContainerContents.fromItems(listOf(ItemStack(Items.DIAMOND, 27), sword.copy())))

        val folder = temp()
        val saved = state(*listOf(sword, box).map { checkNotNull(ItemData.encode(it, registries)).tag }.toTypedArray())
        StashStore(folder).run { saveLater(saved); flush() }
        val loaded = StashStore(folder).load("a:b")
        check(loaded.problem == null && loaded.state == saved) { "Stand verändert: $loaded" }
        for ((entry, original) in loaded.state.containers.first().slots.zip(listOf(sword, box))) {
            val stack = checkNotNull(ItemData.decode(entry.data, registries))
            check(ItemStack.isSameItemSameComponents(stack, original)) { "Item verändert: $stack" }
        }
    }

    private fun unknownItemSurvives(client: Minecraft) {
        val tag = CompoundTag().apply { putString("id", "fremd:ding"); putInt("count", 4); putString("extra", "bleibt") }
        val folder = temp()
        repeat(2) {
            StashStore(folder).run { saveLater(if (it == 0) state(tag) else load("a:b").state); flush() }
        }
        val data = StashStore(folder).load("a:b").state.containers.first().slots.single().data
        check((data as StackTag).tag == tag) { "Rohdaten verändert: ${data.tag}" }
        check(ItemData.decode(data, client.connection!!.registryAccess()) == null) { "Unbekanntes Item wurde gelesen" }
    }

    private fun saveTwice(folder: Path): Path {
        val store = StashStore(folder)
        store.saveLater(state()); store.flush()
        store.saveLater(state().copy(excludedEnder = setOf("neu"))); store.flush()
        return files(folder).single { it.name.endsWith(".dat") }
    }

    private fun damagedFileUsesBackup() {
        val folder = temp()
        val file = saveTwice(folder)
        file.writeBytes(file.readBytes().copyOf(20))
        val result = StashStore(folder).load("a:b")
        check(result.problem == StashStore.Problem.BACKUP_USED && result.state == state()) { "Sicherung nicht genutzt: $result" }
        check(files(folder).any { ".broken-" in it.name && it.readBytes().size == 20 }) { "Beschädigte Datei fehlt: ${files(folder)}" }
    }

    private fun bothDamaged() {
        val folder = temp()
        saveTwice(folder)
        files(folder).forEach { it.writeBytes(byteArrayOf(1, 2, 3)) }
        val store = StashStore(folder)
        val result = store.load("a:b")
        check(result.problem == StashStore.Problem.UNREADABLE && result.state == StashState("a:b")) { "$result" }
        store.saveLater(state()); store.flush()
        check(files(folder).count { it.readBytes().size == 3 } == 2) { "Beschädigte Dateien fehlen: ${files(folder)}" }
        check(StashStore(folder).load("a:b").state == state()) { "Nach dem Schaden wird nicht mehr gespeichert" }
    }

    private fun newerSchema() {
        val folder = temp()
        val file = saveTwice(folder)
        NbtIo.writeCompressed(NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()).apply { putInt("schema", 99) }, file)
        val before = file.readBytes()
        val store = StashStore(folder)
        check(store.load("a:b").problem == StashStore.Problem.NEWER_VERSION) { "Neuere Fassung nicht erkannt" }
        store.saveLater(state()); store.flush()
        check(file.readBytes().contentEquals(before)) { "Neuere Fassung überschrieben" }
    }

    private fun similarNames() {
        val folder = temp()
        val store = StashStore(folder)
        for (server in listOf("a:b", "a_b")) { store.saveLater(state(server = server)); store.flush() }
        check(files(folder).size == 2) { "Dateien: ${files(folder)}" }
        check(store.load("a_b").state.server == "a_b") { "Falsche Datei" }
        check(StashNbt.SCHEMA == 1)
    }

    private fun delete() {
        val folder = temp()
        val file = saveTwice(folder)
        file.resolveSibling("${file.name}.broken-1").writeBytes(byteArrayOf(1))
        val store = StashStore(folder)
        store.saveLater(state(server = "a_b")); store.flush()
        store.saveLater(state())
        store.delete("a:b")
        store.flush()
        check(files(folder).size == 1) { "Übrig: ${files(folder)}" }
        check(store.load("a:b") == StashStore.LoadResult(StashState("a:b"), null)) { "Alter Stand ist zurück" }
        check(store.load("a_b").state.containers.isNotEmpty()) { "Falscher Server gelöscht" }
    }

    private fun temp(): Path = Files.createTempDirectory("stashbook")
    private fun files(folder: Path): List<Path> = Files.list(folder).use { it.toList() }
}
