package io.github.tinyoverflow.stashbook.client

import com.mojang.brigadier.arguments.StringArgumentType
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import org.slf4j.Logger
import org.slf4j.LoggerFactory

object StashbookClient : ClientModInitializer {
    const val MOD_ID = "stashbook"
    val LOGGER: Logger = LoggerFactory.getLogger("Stashbook")

    fun id(path: String): Identifier = Identifier.fromNamespaceAndPath(MOD_ID, path)

    override fun onInitializeClient() {
        registerDiagnosis()
        LOGGER.info("Stashbook geladen")
    }

    private fun registerDiagnosis() {
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ -> WorldProbe.clear() }
        ClientCommandRegistrationCallback.EVENT.register { dispatcher, _ ->
            val note = ClientCommands.argument("note", StringArgumentType.greedyString()).executes { context ->
                val text = StringArgumentType.getString(context, "note")
                if (WorldProbe.annotate(text)) {
                    context.source.sendFeedback(Component.translatable("stashbook.diagnose.saved", text))
                    1
                } else {
                    context.source.sendError(Component.translatable("stashbook.diagnose.failed"))
                    0
                }
            }
            dispatcher.register(ClientCommands.literal(MOD_ID).then(ClientCommands.literal("world").then(note)))
        }
    }
}
