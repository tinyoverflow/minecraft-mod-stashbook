package io.github.tinyoverflow.stashbook.client

import com.mojang.blaze3d.platform.InputConstants
import com.mojang.brigadier.Command
import com.mojang.brigadier.arguments.StringArgumentType
import io.github.tinyoverflow.stashbook.client.book.BookScreen
import io.github.tinyoverflow.stashbook.client.skin.Skins
import io.github.tinyoverflow.stashbook.core.BlockPoint
import net.fabricmc.api.ClientModInitializer
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback
import net.fabricmc.fabric.api.client.command.v2.ClientCommands
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents
import net.fabricmc.fabric.api.resource.v1.ResourceLoader
import net.minecraft.client.KeyMapping
import net.minecraft.client.Minecraft
import net.minecraft.network.chat.Component
import net.minecraft.resources.Identifier
import net.minecraft.server.packs.PackType
import net.minecraft.server.packs.resources.ResourceManagerReloadListener
import org.slf4j.Logger
import org.slf4j.LoggerFactory

object StashbookClient : ClientModInitializer {
    const val MOD_ID = "stashbook"
    val LOGGER: Logger = LoggerFactory.getLogger("Stashbook")

    fun id(path: String): Identifier = Identifier.fromNamespaceAndPath(MOD_ID, path)

    /** Steht unter Optionen > Steuerung > Tastenbelegung und wird nur dort umgestellt. */
    lateinit var openKey: KeyMapping
        private set

    override fun onInitializeClient() {
        Settings.load()
        registerOpenKey()
        registerDiagnosis()
        ContainerWatch.register()
        PresenceCheck.register()
        ClientLifecycleEvents.CLIENT_STOPPING.register { Session.flush() }
        ResourceLoader.get(PackType.CLIENT_RESOURCES)
            .registerReloadListener(id("skins"), ResourceManagerReloadListener(Skins::reload))
        LOGGER.info("Stashbook geladen")
    }

    private fun registerOpenKey() {
        openKey = KeyMappingHelper.registerKeyMapping(
            KeyMapping("key.stashbook.open", InputConstants.KEY_B, KeyMapping.Category.INVENTORY),
        )
        ClientTickEvents.END_CLIENT_TICK.register { client ->
            var pressed = false
            while (openKey.consumeClick()) pressed = true
            if (pressed && client.gui.screen() == null) openBook(client)
        }
    }

    private fun openBook(client: Minecraft) {
        val player = client.player ?: return
        val world = WorldProbe.current ?: return
        val position = player.blockPosition().let { BlockPoint(it.x, it.y, it.z) }
        val stash = Session.stash ?: return
        val screen = BookScreen(stash.state.containers, world, position) { container ->
            stash.untrack(container.id)
            Session.changed(stash)
        }
        client.gui.setScreen(screen)
    }

    private fun registerDiagnosis() {
        ClientPlayConnectionEvents.DISCONNECT.register { _, _ ->
            WorldProbe.clear()
            Session.leave()
        }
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
            // Befehle ohne eigene Ausführung würde Fabric an den Server weiterreichen.
            val usage = Command<FabricClientCommandSource> { context ->
                context.source.sendError(Component.translatable("stashbook.diagnose.usage"))
                0
            }
            val world = ClientCommands.literal("world").executes(usage).then(note)
            dispatcher.register(ClientCommands.literal(MOD_ID).executes(usage).then(world))
        }
    }
}
