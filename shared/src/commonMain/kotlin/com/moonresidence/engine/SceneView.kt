package com.moonresidence.engine

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.pointerInput

/**
 * Draws a [Scene3D] and runs its update loop every frame.
 * One-finger drag and pinch go to the scene (usually the camera); taps are
 * turned into the id of the tapped object.
 */
@Composable
fun SceneView(
    scene: Scene3D,
    modifier: Modifier = Modifier,
    fastTriangles: Boolean = true,
    onFrame: (Renderer) -> Unit = {},
) {
    val renderer = remember { Renderer() }
    var frameTime by remember { mutableLongStateOf(0L) }

    LaunchedEffect(scene) {
        var last = 0L
        while (true) {
            withFrameNanos { now ->
                val dt = if (last == 0L) 1f / 60f else ((now - last) / 1_000_000_000f).coerceIn(0f, 0.05f)
                last = now
                scene.update(dt)
                frameTime = now
            }
        }
    }

    Canvas(
        modifier
            .pointerInput(scene) {
                detectTapGestures { offset -> scene.onTap(renderer.pick(offset.x, offset.y)) }
            }
            .pointerInput(scene) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (pan.x != 0f || pan.y != 0f) scene.onDrag(pan.x, pan.y)
                    if (zoom != 1f) scene.onPinch(zoom)
                }
            }
            .pointerInput(scene) {
                // Mouse wheel zoom, for trying the app on a computer.
                awaitPointerEventScope {
                    while (true) {
                        val event = awaitPointerEvent()
                        if (event.type == PointerEventType.Scroll) {
                            val dy = event.changes.firstOrNull()?.scrollDelta?.y ?: 0f
                            if (dy != 0f) scene.onPinch(if (dy > 0) 0.9f else 1.1f)
                        }
                    }
                }
            }
    ) {
        @Suppress("UNUSED_EXPRESSION")
        frameTime // Redraw whenever a new frame has been simulated.
        renderer.render(this, scene, fastTriangles)
        onFrame(renderer)
    }
}
