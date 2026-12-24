package io.github.tinyoverflow.stashbook.client

import com.mojang.blaze3d.systems.RenderSystem
import net.minecraft.client.renderer.GameRenderer
import net.minecraft.client.renderer.SubmitNodeStorage
import net.minecraft.client.renderer.feature.FeatureRenderDispatcher
import net.minecraft.client.renderer.gizmos.DrawableGizmoPrimitives
import net.minecraft.gizmos.CuboidGizmo
import java.util.Optional
import java.util.OptionalDouble

/**
 * Zeichnet die Markierung durch Wände, wenn das Bild der Welt fertig ist. Die eingebaute Schicht
 * dafür (`setAlwaysOnTop`) reicht nicht: Iris behält dort die Tiefe der Welt, Wände verdecken sie.
 */
object MarkerOverlay {
    private val nodes = SubmitNodeStorage()

    @JvmStatic
    fun draw(renderer: GameRenderer) {
        if (!Settings.markThroughWalls) return
        val outlines = WorldProbe.current?.let(Marker::outlines).orEmpty()
        if (outlines.isEmpty()) return

        val camera = renderer.gameRenderState().levelRenderState.cameraRenderState
        val primitives = DrawableGizmoPrimitives()
        for ((box, style) in outlines) CuboidGizmo(box, style, false).emit(primitives, 1f)
        primitives.submit(nodes, camera, true)

        val view = RenderSystem.getModelViewStack()
        view.pushMatrix().mul(camera.viewRotationMatrix)
        try {
            val target = renderer.mainRenderTarget()
            renderer.featureRenderDispatcher().prepareFrame(nodes).use { frame ->
                // Leere Tiefe: nichts aus der Welt verdeckt den Umriss. Für die Hand leert Minecraft sie ohnehin gleich danach.
                RenderSystem.getDevice().createCommandEncoder().createRenderPass(
                    { "Stashbook marker" }, target.colorTextureView!!, Optional.empty(), target.depthTextureView, OptionalDouble.of(0.0),
                ).use { pass ->
                    RenderSystem.bindDefaultUniforms(pass)
                    FeatureRenderDispatcher.renderAllFeatures(pass, frame)
                }
            }
        } finally {
            view.popMatrix()
        }
    }
}
