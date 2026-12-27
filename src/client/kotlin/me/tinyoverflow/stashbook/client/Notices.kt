package me.tinyoverflow.stashbook.client

import me.tinyoverflow.bookbinder.api.BookToast
import me.tinyoverflow.bookbinder.api.Toasts
import me.tinyoverflow.stashbook.client.book.Labels
import me.tinyoverflow.stashbook.core.StoredContainer
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.world.item.ItemStack
import net.minecraft.world.item.Items

/** Die Toasts von Stashbook. Je Anlass gibt es nur einen, der sich aktualisiert. */
object Notices {
    const val SORTING = "sorting"

    /** Aufnehmen und Entfernen teilen sich einen Toast, es gilt das Letzte. */
    const val CONTAINERS = "containers"

    private const val MAX_NAMES = 3

    fun added(container: StoredContainer) = containers("stashbook.toast.added", listOf(container))

    fun removed(containers: List<StoredContainer>) = containers("stashbook.toast.removed", containers)

    private fun containers(title: String, containers: List<StoredContainer>) {
        if (containers.isEmpty() || !Settings.toastContainers) return
        val labels = Labels(Minecraft.getInstance(), emptyList()) { null }
        val names = containers.map(labels::name).distinct()
        val text = names.take(MAX_NAMES).joinToString(", ") + if (names.size > MAX_NAMES) " …" else ""
        show(CONTAINERS, Component.translatable(title), Component.literal(text), labels.icon(containers.last().kind))
    }

    /** [pointed] ist das Item, auf das der Spieler im Inventar gezeigt hat. `false`, wenn er diesen Toast nicht will. */
    fun sortingOn(pointed: ItemStack? = null): Boolean = sorting(
        "stashbook.toast.sorting.on",
        pointed?.hoverName ?: Component.translatable("stashbook.toast.sorting.${Settings.sortView.name.lowercase()}"),
    )

    fun sortingOff(): Boolean = sorting("stashbook.sort.off", Component.empty())

    private fun sorting(title: String, text: Component): Boolean {
        if (Settings.toastSorting) show(SORTING, Component.translatable(title), text, ItemStack(Items.HOPPER))
        return Settings.toastSorting
    }

    private fun show(id: String, title: Component, text: Component, icon: ItemStack) =
        Toasts.show(BookToast.of(StashbookClient.MOD_ID, title).text(text).icon(icon).id(id))
}
