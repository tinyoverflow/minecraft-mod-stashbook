package me.tinyoverflow.stashbook.client.book

import me.tinyoverflow.bookbinder.api.xml.XmlPage
import net.minecraft.resources.Identifier
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/** Findet Tippfehler in den XML-Dateien, ohne das Spiel zu starten. */
class PagesTest {
    private val pages = mapOf(
        "search" to SearchPage::class,
        "places" to PlacesPage::class,
        "contents" to ContentsPage::class,
        "containers" to ContainersPage::class,
        "categories" to CategoriesPage::class,
        "category" to CategoriesPage::class,
        "statistics" to StatisticsPage::class,
        "stock" to StatisticsPage::class,
        "settings" to SettingsPage::class,
        "settings_capture" to SettingsPage::class,
        "settings_look" to SettingsPage::class,
        "settings_marking" to SettingsPage::class,
        "settings_worlds" to WorldsPage::class,
        "settings_data" to DataPage::class,
    )

    @Test fun `every page fits its model`() {
        PlayerFigure.register()
        for ((name, model) in pages) XmlPage.check(Identifier.fromNamespaceAndPath("stashbook", name), model.java)
    }

    @Test fun `no page is missing here`() {
        val folder = File("src/client/resources/assets/stashbook/bookbinder")
        val found = checkNotNull(folder.listFiles()).filter { "<Page" in it.readText() }.map { it.nameWithoutExtension }
        assertEquals(found.toSet(), pages.keys)
    }
}
