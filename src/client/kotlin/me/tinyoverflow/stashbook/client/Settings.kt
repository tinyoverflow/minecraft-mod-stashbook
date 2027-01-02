package me.tinyoverflow.stashbook.client

import com.google.gson.GsonBuilder
import com.google.gson.JsonObject
import com.google.gson.JsonParser
import me.tinyoverflow.bookbinder.api.Design
import me.tinyoverflow.bookbinder.api.Skins
import net.fabricmc.loader.api.FabricLoader
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption.REPLACE_EXISTING

/** Was der Einsortier-Modus zeigt. */
enum class SortView {
    /** Den besten Behälter für das Item in der Hand. */
    BEST,

    /** Alle, die das Item in der Hand enthalten. */
    ALL,

    /** Alle Lager für irgendetwas aus dem Inventar. */
    INVENTORY,
}

/** Wonach die Suche sortiert, in der Reihenfolge des Auswahlzettels. */
enum class SearchField(val descendingFirst: Boolean) { AMOUNT(true), NAME(false), DISTANCE(false) }

/** Einstellungen aus `config/stashbook.json`. */
object Settings {
    val file: Path = FabricLoader.getInstance().configDir.resolve("stashbook.json")

    var autoTrack = false
    var showBookmark = true
    var showLabels = true
    var markThroughWalls = true

    /** Toasts, wenn das Einsortieren an- oder ausgeht und wenn Behälter dazukommen oder verschwinden. */
    var toastSorting = true
    var toastContainers = true

    /** Reichweite des Einsortier-Modus in Blöcken, `null` ist unbegrenzt. */
    var sortRange: Int? = Sorting.DEFAULT_RANGE

    var sortView = SortView.BEST

    /** Reihenfolge der Suche. */
    var searchField = SearchField.AMOUNT
    var searchDescending = true

    /** Bis 0.3.0 stand hier auch das Design. Es geht an [adoptDesign], damit die Wahl des Spielers erhalten bleibt. */
    fun load(adoptDesign: (Design) -> Unit = Skins::adoptDesign) {
        reset()
        if (!Files.exists(file)) return
        try {
            val json = JsonParser.parseString(Files.readString(file)).asJsonObject
            json.get("autoTrack")?.let { autoTrack = it.asBoolean }
            json.get("showBookmark")?.let { showBookmark = it.asBoolean }
            json.get("showLabels")?.let { showLabels = it.asBoolean }
            json.get("markThroughWalls")?.let { markThroughWalls = it.asBoolean }
            json.get("toastSorting")?.let { toastSorting = it.asBoolean }
            json.get("toastContainers")?.let { toastContainers = it.asBoolean }
            // Bis 0.3.0 gab es nur zwei Ansichten.
            json.get("sortAll")?.let { sortView = if (it.asBoolean) SortView.ALL else SortView.BEST }
            json.get("sortView")?.asString?.let { name -> sortView = SortView.entries.firstOrNull { it.name == name } ?: SortView.BEST }
            json.get("searchField")?.asString?.let { name -> SearchField.entries.firstOrNull { it.name == name } }?.let {
                searchField = it
                searchDescending = json.get("searchDescending")?.asBoolean ?: it.descendingFirst
            }
            // 0 steht für unbegrenzt.
            json.get("sortRange")?.asInt?.let { range -> sortRange = if (range == 0) null else range.takeIf { it in Sorting.RANGES } ?: Sorting.DEFAULT_RANGE }
            json.get("design")?.asString?.let { name -> Design.entries.firstOrNull { it.name == name } }?.let(adoptDesign)
        } catch (e: Exception) {
            StashbookClient.LOGGER.error("Einstellungen sind nicht lesbar, es gelten die Standardwerte: {}", file, e)
            reset()
            keepBroken()
        }
    }

    private fun reset() {
        autoTrack = false
        showLabels = true
        showBookmark = true
        markThroughWalls = true
        toastSorting = true
        toastContainers = true
        sortRange = Sorting.DEFAULT_RANGE
        sortView = SortView.BEST
        searchField = SearchField.AMOUNT
        searchDescending = true
    }

    private fun keepBroken() = try {
        Files.move(file, file.resolveSibling("${file.fileName}.broken"), REPLACE_EXISTING)
    } catch (e: IOException) {
        StashbookClient.LOGGER.error("Einstellungsdatei konnte nicht umbenannt werden: {}", file, e)
    }

    fun save() {
        val json = JsonObject()
        json.addProperty("autoTrack", autoTrack)
        json.addProperty("showBookmark", showBookmark)
        json.addProperty("showLabels", showLabels)
        json.addProperty("markThroughWalls", markThroughWalls)
        json.addProperty("toastSorting", toastSorting)
        json.addProperty("toastContainers", toastContainers)
        json.addProperty("sortView", sortView.name)
        json.addProperty("searchField", searchField.name)
        json.addProperty("searchDescending", searchDescending)
        json.addProperty("sortRange", sortRange ?: 0)
        try {
            Files.createDirectories(file.parent)
            Files.writeString(file, GsonBuilder().setPrettyPrinting().create().toJson(json))
        } catch (e: IOException) {
            StashbookClient.LOGGER.error("Einstellungen konnten nicht gespeichert werden: {}", file, e)
        }
    }
}
