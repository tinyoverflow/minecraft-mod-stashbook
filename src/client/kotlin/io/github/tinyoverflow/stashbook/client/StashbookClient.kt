package io.github.tinyoverflow.stashbook.client

import net.fabricmc.api.ClientModInitializer
import net.minecraft.resources.Identifier
import org.slf4j.Logger
import org.slf4j.LoggerFactory

object StashbookClient : ClientModInitializer {
    const val MOD_ID = "stashbook"
    val LOGGER: Logger = LoggerFactory.getLogger("Stashbook")

    fun id(path: String): Identifier = Identifier.fromNamespaceAndPath(MOD_ID, path)

    override fun onInitializeClient() {
        LOGGER.info("Stashbook geladen")
    }
}
