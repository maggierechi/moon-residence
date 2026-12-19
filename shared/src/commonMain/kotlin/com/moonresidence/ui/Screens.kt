package com.moonresidence.ui

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.moonresidence.content.Exhibits
import com.moonresidence.engine.SceneView
import com.moonresidence.scenes.MoonGlobeScene
import com.moonresidence.scenes.PodScene
import com.moonresidence.scenes.SurfaceScene

@Composable
fun GlobeScreen(fastTriangles: Boolean, onScene: (Any) -> Unit, onArrived: () -> Unit) {
    val scene = remember { MoonGlobeScene(onArrived) }
    remember { onScene(scene) }
    Box(Modifier.fillMaxSize()) {
        SceneView(scene, Modifier.fillMaxSize(), fastTriangles)
        if (scene.diving) return@Box
        Column(
            Modifier.fillMaxWidth().safeDrawingPadding().padding(top = 36.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("MOON RESIDENCE", color = UiColors.text, fontSize = 30.sp, fontWeight = FontWeight.Light, letterSpacing = 6.sp)
            Text("Your home in the Sea of Tranquility", color = UiColors.textDim, fontSize = 15.sp, modifier = Modifier.padding(top = 6.dp))
        }
        Column(
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 40.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                "Spin the Moon with your finger.\nTap it to fly down to your pod.",
                color = UiColors.textDim, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 20.sp,
            )
            Spacer(Modifier.height(14.dp))
            PrimaryButton("Go home", { scene.startDive() })
        }
    }
}

@Composable
fun PodScreen(fastTriangles: Boolean, onScene: (Any) -> Unit, onExit: () -> Unit) {
    val scene = remember { PodScene(onExit) }
    remember { onScene(scene) }
    Box(Modifier.fillMaxSize()) {
        SceneView(scene, Modifier.fillMaxSize(), fastTriangles)
        HintCard(scene.hint, Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(16.dp))
        Row(
            Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(bottom = 28.dp, start = 16.dp, end = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            for (a in scene.actions) PrimaryButton(a.label, { scene.perform(a.id) })
        }
    }
}

@Composable
fun SurfaceScreen(
    fastTriangles: Boolean,
    onScene: (Any) -> Unit,
    startMode: SurfaceScene.Mode,
    onBackToOrbit: () -> Unit,
) {
    val scene = remember { SurfaceScene(startMode) }
    remember { onScene(scene) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    Box(
        Modifier
            .fillMaxSize()
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { e ->
                // Arrow keys / WASD, for trying it on a computer.
                val down = e.type == KeyEventType.KeyDown
                val v = if (down) 1f else 0f
                when (e.key) {
                    Key.DirectionUp, Key.W -> { scene.throttleInput = v; true }
                    Key.DirectionDown, Key.S -> { scene.throttleInput = -v; true }
                    Key.DirectionLeft, Key.A -> { scene.steerInput = -v; true }
                    Key.DirectionRight, Key.D -> { scene.steerInput = v; true }
                    else -> false
                }
            }
    ) {
        SceneView(scene, Modifier.fillMaxSize(), fastTriangles)
        when (scene.mode) {
            SurfaceScene.Mode.Driving -> DrivingHud(scene)
            SurfaceScene.Mode.Exploring -> MuseumHud(scene, onBackToOrbit)
        }
    }
}

@Composable
private fun DrivingHud(scene: SurfaceScene) {
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        GlassCard(Modifier.align(Alignment.TopCenter).padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                DirectionArrow(scene.bearing)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("Apollo 11 landing site", color = UiColors.text, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        if (scene.arrived) "You've arrived!" else "${scene.distanceLeft} m away · ${scene.speedKmh} km/h",
                        color = UiColors.textDim, fontSize = 13.sp,
                    )
                }
            }
        }
        if (scene.arrived) {
            Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 36.dp, start = 20.dp, end = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HintCard("This is Tranquility Base, where people first walked on the Moon. Park here and take a look around.")
                Spacer(Modifier.height(14.dp))
                PrimaryButton("Park and explore", { scene.parkAndExplore() })
            }
        } else {
            Joystick(
                onChange = { x, y -> scene.steerInput = x; scene.throttleInput = y },
                modifier = Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 36.dp),
            )
            Column(
                Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 48.dp),
                horizontalAlignment = Alignment.End,
            ) {
                Text("Push up to drive,\nleft and right to steer", color = UiColors.textDim, fontSize = 12.sp, textAlign = TextAlign.End)
                Spacer(Modifier.height(10.dp))
                SecondaryButton(
                    if (scene.autopilot) "Autopilot on" else "Autopilot",
                    { scene.autopilot = !scene.autopilot },
                    selected = scene.autopilot,
                )
            }
        }
    }
}

@Composable
private fun MuseumHud(scene: SurfaceScene, onBackToOrbit: () -> Unit) {
    Box(Modifier.fillMaxSize().safeDrawingPadding()) {
        Column(Modifier.align(Alignment.TopCenter).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            GlassCard {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("Tranquility Base", color = UiColors.text, fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
                    Text("Apollo 11 · 20 July 1969", color = UiColors.cyan, fontSize = 13.sp)
                    Text(
                        "Discovered ${scene.visited.size} of ${scene.exhibitCount}",
                        color = UiColors.textDim, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        val open = scene.openExhibit?.let { Exhibits.byId(it) }
        if (open != null) {
            InfoCard(
                open.title, open.subtitle, open.body,
                onClose = { scene.closeExhibit() },
                modifier = Modifier.align(Alignment.BottomCenter).padding(16.dp),
            )
        } else {
            Column(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 32.dp, start = 20.dp, end = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                HintCard(
                    if (scene.visited.size < scene.exhibitCount)
                        "Drag to walk the camera around. Tap the glowing dots to learn about each object."
                    else
                        "You've seen everything at Tranquility Base. Welcome to the Moon, resident!"
                )
                Spacer(Modifier.height(12.dp))
                SecondaryButton("Back to orbit", onBackToOrbit)
            }
        }
    }
}
