package me.tinyoverflow.stashbook

import me.tinyoverflow.bookbinder.internal.ToastOverlay
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext

/** Titel und Text des sichtbaren Toasts mit dieser Kennung. */
fun toast(id: String): String? = ToastOverlay.get().visible().map { it.content().toast() }.singleOrNull { it.id == id }
    ?.let { "${it.title.string}: ${it.text.string}" }

fun ClientGameTestContext.expectToast(id: String, expected: String) {
    // Neue Toasts warten kurz aufeinander.
    waitTicks(10)
    onClient { check(toast(id) == expected) { "Toast $id: ${toast(id)} statt $expected" } }
}
