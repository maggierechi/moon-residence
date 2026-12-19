package com.moonresidence

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import com.moonresidence.scenes.SurfaceScene
import com.moonresidence.ui.GlobeScreen
import com.moonresidence.ui.PodScreen
import com.moonresidence.ui.SurfaceScreen
import com.moonresidence.ui.UiColors

/** The steps of the first playable flow. */
enum class Stage { Globe, Pod, Drive, Museum }

/**
 * Moon Residence.
 *
 * @param fastTriangles draw with one batched call per frame (needs Android 10+ on Android).
 * @param startStage where to begin; the real app starts at the globe.
 * @param onScene receives each scene as it is created (used by tests and tools).
 */
@Composable
fun App(
    fastTriangles: Boolean = true,
    startStage: Stage = Stage.Globe,
    onScene: (Any) -> Unit = {},
) {
    MaterialTheme(colorScheme = darkColorScheme(primary = UiColors.lavender)) {
        var stage by remember { mutableStateOf(startStage) }
        var visit by remember { mutableIntStateOf(0) }
        var next by remember { mutableStateOf<Stage?>(null) }
        val fade = remember { Animatable(1f) }

        // Fade to black, switch scene, fade back in.
        LaunchedEffect(next) {
            val target = next ?: return@LaunchedEffect
            fade.animateTo(1f, tween(550))
            if (target == stage) visit++ else stage = target
            next = null
        }
        LaunchedEffect(stage, visit) {
            fade.snapTo(1f)
            fade.animateTo(0f, tween(900))
        }

        Box(Modifier.fillMaxSize().background(Color.Black)) {
            key(stage, visit) {
                when (stage) {
                    Stage.Globe -> GlobeScreen(fastTriangles, onScene) { next = Stage.Pod }
                    Stage.Pod -> PodScreen(fastTriangles, onScene) { next = Stage.Drive }
                    Stage.Drive -> SurfaceScreen(fastTriangles, onScene, SurfaceScene.Mode.Driving) { next = Stage.Globe }
                    Stage.Museum -> SurfaceScreen(fastTriangles, onScene, SurfaceScene.Mode.Exploring) { next = Stage.Globe }
                }
            }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = fade.value }.background(Color.Black))
        }
    }
}
