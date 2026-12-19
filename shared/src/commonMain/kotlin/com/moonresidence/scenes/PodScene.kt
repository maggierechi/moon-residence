package com.moonresidence.scenes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.moonresidence.avatar.Avatar
import com.moonresidence.avatar.AvatarColors
import com.moonresidence.engine.Camera
import com.moonresidence.engine.DEG
import com.moonresidence.engine.Mat4
import com.moonresidence.engine.MeshBuilder
import com.moonresidence.engine.Node
import com.moonresidence.engine.OrbitRig
import com.moonresidence.engine.PI_F
import com.moonresidence.engine.Scene3D
import com.moonresidence.engine.Sprite
import com.moonresidence.engine.Vec3
import com.moonresidence.engine.ease
import com.moonresidence.engine.lerp
import com.moonresidence.engine.mesh
import com.moonresidence.engine.mixColor
import com.moonresidence.engine.rgb
import com.moonresidence.engine.rgba
import com.moonresidence.models.Palette
import com.moonresidence.models.Rover
import com.moonresidence.models.boulderNode
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/** A button the screen should offer right now. */
data class SceneAction(val id: String, val label: String)

/**
 * Inside your pod: a small round home seen from above, dollhouse style (the walls
 * nearest the camera are hidden). Grab the keys, put on the helmet, head out of the airlock.
 */
class PodScene(private val onExit: () -> Unit) : Scene3D {
    override val root = Node(name = "pod")
    override val camera = Camera().apply { fovY = 50f * DEG; far = 200f }
    override val sunDirection = Vec3(0.35f, 1f, 0.5f).normalized()
    override val ambient = 0.52f
    override val diffuse = 0.58f

    private val rig = OrbitRig(
        target = Vec3(0.4f, 0.9f, 0.3f), yaw = 0.35f, pitch = 84f * DEG, distance = 42f,
        minPitch = 25f * DEG, maxPitch = 86f * DEG, minDistance = 5f, maxDistance = 17f,
    ).apply {
        wantedPitch = 52f * DEG
        wantedDistance = 9.5f
        smoothing = 1.8f
    }

    val avatar = Avatar()
    private val keysOnHook = Node(name = "keysOnHook")
    private val helmetOnStand = Node(name = "helmetOnStand")
    private val doorPanel = Node(name = "doorPanel")
    private val doorMarker = Sprite(Vec3.ZERO, 0.12f, rgba(0x7FE7FF, 0.9f))
    private val keysMarker = Sprite(Vec3.ZERO, 0.12f, rgba(0x7FE7FF, 0.9f))
    private val helmetMarker = Sprite(Vec3.ZERO, 0.12f, rgba(0x7FE7FF, 0.9f))
    private val markerList = ArrayList<Sprite>()
    override val sprites: List<Sprite> get() = markerList

    var hint by mutableStateOf("Welcome home! Your rover is parked outside.")
        private set
    var actions by mutableStateOf(listOf<SceneAction>())
        private set
    var hasKeys by mutableStateOf(false)
        private set
    var helmetOn by mutableStateOf(false)
        private set

    private var time = 0f
    private var walkTarget: Vec3? = null
    private var onReached: (() -> Unit)? = null
    private var waitFor: (() -> Boolean)? = null
    private var afterWait: (() -> Unit)? = null
    private var doorOpen = 0f
    private var doorOpening = false
    private var leaving = false
    private var exited = false

    init {
        root.add(groundAround()).depthBias = -6f
        root.add(floorNode()).depthBias = -2.5f
        root.add(Node(mesh {
            disc(Vec3(-1.9f, 0.012f, 0.9f), 1.35f, 24, rgb(0xF0B36A), rings = 3) { rad, _ ->
                if (rad < 0.5f) rgb(0xF7D08C) else if (rad < 0.95f) rgb(0xE59E57) else rgb(0xF0B36A)
            }
        }, "rug")).depthBias = -1.2f
        root.add(wallsNode())
        root.add(furniture())
        root.add(lights())

        // Keys hanging on a hook next to the door.
        keysOnHook.add(mesh {
            box(Vec3(0f, 0f, 0f), Vec3(0.3f, 0.2f, 0.04f), rgb(0xB0B4C0))
            rod(Vec3(0f, 0.04f, 0.02f), Vec3(0f, 0.04f, 0.1f), 0.012f, 4, rgb(0x7C808C))
            cylinder(Vec3(0f, -0.02f, 0.09f), 0.04f, 0.04f, 0.01f, 8, rgb(0xC9CCD6))
            box(Vec3(0f, -0.1f, 0.09f), Vec3(0.07f, 0.1f, 0.03f), rgb(0xFFC94D))
        })
        placeOnWall(keysOnHook, KEYS_ANGLE, 0.03f, 1.3f)
        keysOnHook.pickId = "keys"; keysOnHook.pickRadius = 0.45f
        root.add(keysOnHook)

        // Helmet waiting on its stand.
        val stand = Node(mesh {
            cylinder(Vec3.ZERO, 0.28f, 0.22f, 0.08f, 12, rgb(0x8D9099))
            rod(Vec3(0f, 0.08f, 0f), Vec3(0f, 1.05f, 0f), 0.05f, 8, rgb(0xB0B4C0))
            cylinder(Vec3(0f, 1.05f, 0f), 0.12f, 0.16f, 0.06f, 10, Palette.lavender)
        }, "helmetStand")
        placeOnWall(stand, HELMET_ANGLE, 0.6f, 0f)
        root.add(stand)
        helmetOnStand.add(mesh {
            sphere(Vec3(0f, 0.28f, 0f), 0.28f, 8, 16, rgba(0xCFEAFF, 0.35f), latFrom = -35f, latTo = 90f)
            cylinder(Vec3(0f, 0.04f, 0f), 0.235f, 0.235f, 0.05f, 16, AvatarColors.suit)
            box(Vec3(0f, 0.25f, -0.32f), Vec3(0.34f, 0.42f, 0.16f), AvatarColors.suitShadow, topColor = AvatarColors.suit)
        })
        helmetOnStand.position = Vec3(0f, 1.08f, 0f)
        helmetOnStand.pickId = "helmet"; helmetOnStand.pickRadius = 0.5f
        helmetOnStand.pickOffset = Vec3(0f, 0.25f, 0f)
        stand.add(helmetOnStand)

        // Airlock door that slides sideways.
        val door = Node(name = "door")
        placeOnWall(door, DOOR_ANGLE, 0.06f, 0f)
        door.add(mesh {
            // Frame.
            box(Vec3(-0.68f, 1.15f, 0f), Vec3(0.16f, 2.3f, 0.2f), rgb(0x8D9099))
            box(Vec3(0.68f, 1.15f, 0f), Vec3(0.16f, 2.3f, 0.2f), rgb(0x8D9099))
            box(Vec3(0f, 2.22f, 0f), Vec3(1.5f, 0.16f, 0.2f), rgb(0x8D9099))
            // Warning stripes on the sill.
            for (k in 0 until 6) {
                box(Vec3(-0.5f + k * 0.2f, 0.02f, 0.05f), Vec3(0.1f, 0.03f, 0.3f), if (k % 2 == 0) rgb(0xF2C14E) else rgb(0x3B3D45))
            }
        })
        door.add(doorPanel)
        doorPanel.add(mesh {
            box(Vec3(0f, 1.07f, 0f), Vec3(1.2f, 2.1f, 0.08f), rgb(0xC9CDD8))
            box(Vec3(0f, 1.6f, 0.05f), Vec3(0.5f, 0.5f, 0.02f), rgb(0x2B3F86))
            box(Vec3(0.42f, 1.05f, 0.06f), Vec3(0.08f, 0.3f, 0.04f), Palette.lavender)
        })
        doorPanel.pickId = "door"; doorPanel.pickRadius = 0.8f; doorPanel.pickOffset = Vec3(0f, 1.1f, 0f)
        root.add(door)

        // The rover, parked outside by the airlock.
        val rover = Rover()
        rover.node.position = wallPoint(DOOR_ANGLE + 0.55f, -2.6f)
        rover.node.rotY = DOOR_ANGLE + 0.55f + PI_F
        root.add(rover.node)

        root.add(avatar.node)
        avatar.node.position = Vec3(0.2f, 0f, 0.9f)
        avatar.heading = 0.4f

        keysMarker.position = keysOnHook.position + Vec3(0f, 0.45f, 0f)
        helmetMarker.position = wallPoint(HELMET_ANGLE, 0.6f) + Vec3(0f, 1.95f, 0f)
        doorMarker.position = wallPoint(DOOR_ANGLE, 0.3f) + Vec3(0f, 2.6f, 0f)
        refresh()
        rig.apply(camera)
    }

    override fun update(dt: Float) {
        time += dt
        if (time > 2.5f) rig.smoothing = 6f
        val a = avatar.node.position
        rig.wantedTarget = lerp(Vec3(0f, 0.9f, 0f), Vec3(a.x, 0.9f, a.z), 0.55f)
        rig.update(dt, camera)

        val target = walkTarget
        if (target != null) {
            if (avatar.walkToward(target, if (leaving) 1.2f else 1.6f, dt)) {
                walkTarget = null
                val then = onReached
                onReached = null
                then?.invoke()
            }
        } else {
            avatar.animate(dt, 0f)
        }

        val w = waitFor
        if (w != null && w()) {
            waitFor = null
            val then = afterWait
            afterWait = null
            then?.invoke()
        }

        if (doorOpening) doorOpen = lerp(doorOpen, 1f, ease(3f, dt))
        doorPanel.position = Vec3(-1.25f * doorOpen, 0f, 0f)

        // Pulse the markers over whatever still needs doing.
        val pulse = 0.09f + 0.04f * sin(time * 4f)
        markerList.clear()
        if (!busy) {
            if (!hasKeys) markerList.add(keysMarker.also { it.size = pulse })
            if (!helmetOn) markerList.add(helmetMarker.also { it.size = pulse })
            if (hasKeys && helmetOn && !leaving) markerList.add(doorMarker.also { it.size = pulse * 1.3f })
        }
        val glow = 1f + 0.35f * (0.5f + 0.5f * sin(time * 4f))
        keysOnHook.brightness = if (!hasKeys && !busy) glow else 1f
        helmetOnStand.brightness = if (!helmetOn && !busy) glow else 1f
    }

    private val busy get() = walkTarget != null || waitFor != null || leaving

    override fun onDrag(dx: Float, dy: Float) = rig.drag(dx, dy)
    override fun onPinch(zoom: Float) = rig.pinch(zoom)

    override fun onTap(pickId: String?) {
        when (pickId) {
            "keys" -> grabKeys()
            "helmet" -> putOnHelmet()
            "door" -> goOutside()
        }
    }

    fun perform(actionId: String) = onTap(actionId)

    fun grabKeys() {
        if (busy || hasKeys) return
        hint = "Getting the rover keys…"
        actions = emptyList()
        walkTo(wallPoint(KEYS_ANGLE, 0.75f)) {
            keysOnHook.visible = false
            avatar.holdingKeys = true
            hasKeys = true
            refresh()
        }
    }

    fun putOnHelmet() {
        if (busy || helmetOn) return
        hint = "Suiting up…"
        actions = emptyList()
        walkTo(wallPoint(HELMET_ANGLE, 1.3f)) {
            helmetOnStand.visible = false
            avatar.putOnHelmet()
            waitFor = { !avatar.isPuttingOnHelmet }
            afterWait = {
                helmetOn = true
                refresh()
            }
        }
    }

    fun goOutside() {
        if (busy) return
        if (!hasKeys || !helmetOn) {
            hint = when {
                !hasKeys && !helmetOn -> "Not so fast! You need the rover keys and your helmet."
                !hasKeys -> "The rover won't start without its keys!"
                else -> "Wait! There's no air outside. Put your helmet on first."
            }
            return
        }
        hint = "Opening the airlock…"
        actions = emptyList()
        walkTo(wallPoint(DOOR_ANGLE, 0.95f)) {
            doorOpening = true
            leaving = true
            waitFor = { doorOpen > 0.9f }
            afterWait = {
                walkTo(wallPoint(DOOR_ANGLE, -1.6f)) {
                    if (!exited) {
                        exited = true
                        onExit()
                    }
                }
            }
        }
    }

    private fun walkTo(target: Vec3, then: () -> Unit) {
        walkTarget = target
        onReached = then
    }

    private fun refresh() {
        hint = when {
            !hasKeys && !helmetOn -> "Your rover is parked outside. Tap the keys by the door to grab them."
            hasKeys && !helmetOn -> "Got the keys! Don't forget your helmet: tap it to put it on."
            !hasKeys && helmetOn -> "Helmet on and sealed. Now grab the rover keys."
            else -> "All set! Tap the airlock door to head out to your rover."
        }
        actions = buildList {
            if (!hasKeys) add(SceneAction("keys", "Grab keys"))
            if (!helmetOn) add(SceneAction("helmet", "Put on helmet"))
            if (hasKeys && helmetOn) add(SceneAction("door", "Go outside"))
        }
    }

    companion object {
        const val R = 4.2f
        const val WALL_H = 2.4f
        val DOOR_ANGLE = 45f * DEG
        val KEYS_ANGLE = 27f * DEG
        val HELMET_ANGLE = 66f * DEG

        /** A point [inset] metres in from the wall at [angle] (negative = outside). */
        fun wallPoint(angle: Float, inset: Float) = Vec3(sin(angle) * (R - inset), 0f, cos(angle) * (R - inset))

        /** Puts [node] against the wall at [angle], with its local +Z facing the room centre. */
        fun placeOnWall(node: Node, angle: Float, inset: Float, y: Float) {
            node.position = wallPoint(angle, inset) + Vec3(0f, y, 0f)
            node.rotY = angle + PI_F
        }
    }
}

private fun MeshBuilder.onWall(angle: Float, inset: Float, block: MeshBuilder.() -> Unit) {
    val p = PodScene.wallPoint(angle, inset)
    transformed(Mat4.translation(p) * Mat4.rotationY(angle + PI_F)) { block() }
}

/** Moon surface around the pod, plus a few rocks. */
private fun groundAround(): Node {
    val n = Node(mesh {
        val bands = listOf(PodScene.R, 6f, 9f, 13f, 18f, 26f, 40f)
        for (i in 0 until bands.size - 1) {
            val c = mixColor(Palette.regolith, Palette.regolithDark, i / 8f)
            ring(Vec3(0f, -0.02f, 0f), bands[i], bands[i + 1], 40, c)
        }
        // A skirt around the outside of the floor.
        cylinder(Vec3(0f, -0.02f, 0f), PodScene.R + 0.15f, PodScene.R + 0.15f, 0.2f, 40, rgb(0x8D9099), capTop = false, capBottom = false)
    }, "ground")
    val rocks = listOf(Vec3(-7f, 0f, 5f) to 0.6f, Vec3(-9f, 0f, -4f) to 1.0f, Vec3(6f, 0f, -8f) to 0.8f, Vec3(10f, 0f, 2f) to 0.5f, Vec3(-3f, 0f, -10f) to 0.7f)
    rocks.forEachIndexed { i, (p, s) -> n.add(boulderNode(i + 3, s).apply { position = p }) }
    return n
}

private fun floorNode() = Node(mesh {
    // Wooden floor in planks.
    disc(Vec3.ZERO, PodScene.R, 64, rgb(0xC59A6B), rings = 9) { rad, a ->
        val x = rad * sin(a)
        when (floor(x / 0.45f).toInt().mod(3)) {
            0 -> rgb(0xC59A6B); 1 -> rgb(0xBC9064); else -> rgb(0xCDA373)
        }
    }
}, "floor")

private fun wallsNode(): Node {
    val r = PodScene.R
    val h = PodScene.WALL_H
    val wall = rgb(0xEDECF3)
    val n = Node(name = "shell")
    n.add(mesh {
        // Walls face inward, so the ones nearest the camera disappear (dollhouse view).
        val segs = 48
        for (i in 0 until segs) {
            val a0 = i * 2f * PI_F / segs
            val a1 = (i + 1) * 2f * PI_F / segs
            val mid = (a0 + a1) / 2f
            val inward = Vec3(-sin(mid), 0f, -cos(mid))
            val p0 = Vec3(sin(a0) * r, 0f, cos(a0) * r)
            val p1 = Vec3(sin(a1) * r, 0f, cos(a1) * r)
            val isDoorway = kotlin.math.abs(mid - PodScene.DOOR_ANGLE) < 7.6f * DEG
            val y0 = if (isDoorway) 2.2f else 0f
            quad(p0 + Vec3(0f, y0, 0f), p1 + Vec3(0f, y0, 0f), p1 + Vec3(0f, h, 0f), p0 + Vec3(0f, h, 0f), wall, inward)
            if (!isDoorway) {
                quad(p0 * 0.995f, p1 * 0.995f, p1 * 0.995f + Vec3(0f, 0.14f, 0f), p0 * 0.995f + Vec3(0f, 0.14f, 0f), Palette.lavender, inward)
                quad(p0 * 0.995f + Vec3(0f, 1.95f, 0f), p1 * 0.995f + Vec3(0f, 1.95f, 0f), p1 * 0.995f + Vec3(0f, 2.05f, 0f), p0 * 0.995f + Vec3(0f, 2.05f, 0f), rgb(0xD5CCF5), inward)
            }
        }
        // Wall top rim, so the cut-away walls read as solid.
        ring(Vec3(0f, h, 0f), r - 0.02f, r + 0.18f, 48, rgb(0xD9D8E2))
    }, "walls")
    return n
}

private fun furniture(): Node = Node(mesh {
    val wood = rgb(0x9C6B45)
    val teal = Palette.teal
    // Living room: sofa, coffee table, floor lamp and a tall plant.
    at(-2.95f, 0f, 0.9f, rotY = PI_F / 2f) {
        box(Vec3(0f, 0.25f, 0f), Vec3(2.0f, 0.3f, 0.85f), teal)
        box(Vec3(0f, 0.65f, -0.34f), Vec3(2.0f, 0.55f, 0.2f), teal)
        for (sx in listOf(-0.92f, 0.92f)) box(Vec3(sx, 0.5f, 0f), Vec3(0.18f, 0.32f, 0.85f), rgb(0x4DB3AB))
        for (sx in listOf(-0.45f, 0.45f)) box(Vec3(sx, 0.45f, 0.05f), Vec3(0.85f, 0.12f, 0.65f), rgb(0x7AD6CF))
        box(Vec3(-0.6f, 0.62f, -0.12f), Vec3(0.35f, 0.32f, 0.12f), rgb(0xF7D08C)) // cushion
    }
    box(Vec3(-1.75f, 0.2f, 0.9f), Vec3(0.55f, 0.06f, 1.0f), wood)
    for (sx in listOf(-0.22f, 0.22f)) for (sz in listOf(-0.42f, 0.42f)) box(Vec3(-1.75f + sx, 0.09f, 0.9f + sz), Vec3(0.05f, 0.18f, 0.05f), wood)
    cylinder(Vec3(-1.8f, 0.23f, 1.15f), 0.06f, 0.05f, 0.1f, 8, rgb(0xFFFFFF)) // mug
    box(Vec3(-1.7f, 0.24f, 0.7f), Vec3(0.22f, 0.03f, 0.3f), rgb(0x6C7FD8)) // book
    // Tall plant in a pot.
    cylinder(Vec3(-2.75f, 0f, 2.55f), 0.24f, 0.3f, 0.45f, 10, rgb(0xC8734F))
    for (k in 0 until 7) {
        val a = k * 0.9f
        rod(Vec3(-2.75f, 0.4f, 2.55f), Vec3(-2.75f + sin(a) * 0.45f, 1.0f + (k % 3) * 0.25f, 2.55f + cos(a) * 0.45f), 0.05f, 4, if (k % 2 == 0) rgb(0x4FAF5B) else rgb(0x3E9150), 0.11f)
    }
    // Planter with herbs under a grow light, against the left wall.
    onWall(-100f * DEG, 0.45f) {
        box(Vec3(0f, 0.3f, 0f), Vec3(1.5f, 0.6f, 0.5f), rgb(0xE6E7EE))
        box(Vec3(0f, 0.61f, 0f), Vec3(1.4f, 0.03f, 0.42f), rgb(0x6B4A33))
        for (k in 0 until 5) {
            val x = -0.56f + k * 0.28f
            sphere(Vec3(x, 0.74f, 0f), 0.13f, 4, 8, if (k % 2 == 0) rgb(0x5DBB63) else rgb(0x8ACB5A), scale = Vec3(1f, 0.8f, 1f))
        }
        rod(Vec3(-0.7f, 0.6f, -0.2f), Vec3(-0.7f, 1.5f, -0.2f), 0.03f, 4, rgb(0xB0B4C0))
        rod(Vec3(0.7f, 0.6f, -0.2f), Vec3(0.7f, 1.5f, -0.2f), 0.03f, 4, rgb(0xB0B4C0))
        box(Vec3(0f, 1.5f, -0.12f), Vec3(1.5f, 0.06f, 0.2f), rgb(0xB0B4C0))
    }
    // Bedroom corner: bed with blanket and pillow, nightstand.
    at(-1.1f, 0f, -2.8f) {
        box(Vec3(0f, 0.18f, 0f), Vec3(1.9f, 0.36f, 1.15f), rgb(0xB0B4C0))
        box(Vec3(0f, 0.43f, 0f), Vec3(1.84f, 0.16f, 1.08f), rgb(0xFAFAFC))
        box(Vec3(0.25f, 0.52f, 0f), Vec3(1.3f, 0.06f, 1.12f), Palette.lavender)
        box(Vec3(0.55f, 0.555f, 0f), Vec3(0.2f, 0.02f, 1.12f), rgb(0xD5CCF5))
        box(Vec3(-0.68f, 0.58f, 0f), Vec3(0.38f, 0.14f, 0.75f), rgb(0xFFFFFF))
        box(Vec3(-1.02f, 0.5f, 0f), Vec3(0.12f, 1.0f, 1.15f), rgb(0x9CA0AC))
    }
    box(Vec3(-2.45f, 0.25f, -1.85f), Vec3(0.45f, 0.5f, 0.45f), wood)
    // Kitchen: counter with stove and sink, fridge, a small round table with two stools.
    onWall(157f * DEG, 0.42f) {
        box(Vec3(0f, 0.43f, 0f), Vec3(2.1f, 0.86f, 0.62f), rgb(0xD8DBE4))
        box(Vec3(0f, 0.89f, 0.02f), Vec3(2.16f, 0.06f, 0.68f), rgb(0xB88A5E))
        for (k in 0 until 3) box(Vec3(-0.68f + k * 0.68f, 0.45f, 0.315f), Vec3(0.6f, 0.7f, 0.02f), rgb(0xC5C9D4))
        for (k in 0 until 3) box(Vec3(-0.68f + k * 0.68f, 0.72f, 0.33f), Vec3(0.18f, 0.03f, 0.03f), rgb(0x8D9099))
        for (sx in listOf(-0.75f, -0.4f)) cylinder(Vec3(sx, 0.92f, 0.02f), 0.13f, 0.13f, 0.01f, 10, rgb(0x2B2D33))
        box(Vec3(0.45f, 0.915f, 0.02f), Vec3(0.5f, 0.02f, 0.38f), rgb(0x9CA6B4))
        rod(Vec3(0.45f, 0.92f, -0.2f), Vec3(0.45f, 1.2f, -0.1f), 0.02f, 4, rgb(0xB0B4C0))
        cylinder(Vec3(-0.4f, 0.93f, 0.02f), 0.09f, 0.07f, 0.17f, 8, rgb(0xE0605A)) // kettle
        box(Vec3(0f, 1.6f, -0.12f), Vec3(2.0f, 0.5f, 0.32f), rgb(0xE6E7EE)) // cupboards
    }
    onWall(128f * DEG, 0.42f) {
        box(Vec3(0f, 0.92f, 0f), Vec3(0.75f, 1.84f, 0.62f), rgb(0xF3F3F6))
        box(Vec3(0f, 1.2f, 0.315f), Vec3(0.73f, 0.02f, 0.02f), rgb(0xC5C9D4))
        rod(Vec3(0.28f, 1.35f, 0.34f), Vec3(0.28f, 1.7f, 0.34f), 0.02f, 4, rgb(0x8D9099))
        rod(Vec3(0.28f, 0.6f, 0.34f), Vec3(0.28f, 1.05f, 0.34f), 0.02f, 4, rgb(0x8D9099))
        box(Vec3(-0.1f, 1.5f, 0.32f), Vec3(0.12f, 0.12f, 0.01f), rgb(0xF2C14E)) // a magnet
    }
    cylinder(Vec3(1.35f, 0.72f, -1.05f), 0.55f, 0.55f, 0.05f, 16, rgb(0xFAFAFC))
    rod(Vec3(1.35f, 0f, -1.05f), Vec3(1.35f, 0.72f, -1.05f), 0.05f, 6, rgb(0xB0B4C0))
    cylinder(Vec3(1.35f, 0f, -1.05f), 0.28f, 0.25f, 0.03f, 12, rgb(0xB0B4C0))
    for ((sx, sz) in listOf(0.75f to -0.55f, 1.95f to -1.5f)) {
        cylinder(Vec3(1.35f + sx - 1.35f, 0.42f, sz), 0.2f, 0.2f, 0.06f, 10, Palette.lavender)
        rod(Vec3(sx, 0f, sz), Vec3(sx, 0.42f, sz), 0.03f, 4, rgb(0xB0B4C0))
    }
    sphere(Vec3(1.45f, 0.8f, -1.0f), 0.09f, 4, 8, rgb(0xF59E8B)) // a fruit bowl, sort of
    sphere(Vec3(1.3f, 0.8f, -1.1f), 0.08f, 4, 8, rgb(0xF2C14E))
}, "furniture")

/** Lamps and window lights (unaffected by lighting). */
private fun lights(): Node = Node(mesh(emissive = true) {
    // Floor lamp by the sofa.
    rod(Vec3(-2.9f, 0f, -0.45f), Vec3(-2.9f, 1.5f, -0.45f), 0.025f, 4, rgb(0x6D6F78))
    cylinder(Vec3(-2.9f, 1.45f, -0.45f), 0.25f, 0.15f, 0.25f, 10, rgb(0xFFE9B0))
    // Grow light glow above the herbs.
    onWall(-100f * DEG, 0.45f) {
        box(Vec3(0f, 1.46f, -0.12f), Vec3(1.3f, 0.02f, 0.14f), rgb(0xE0A8FF))
    }
    // Round windows showing the night sky.
    for (deg in listOf(-150f, -60f, 200f, 95f)) {
        onWall(deg * DEG, 0.03f) {
            transformed(Mat4.translation(0f, 1.25f, 0f) * Mat4.rotationX(PI_F / 2f)) {
                cylinder(Vec3.ZERO, 0.42f, 0.42f, 0.02f, 14, rgb(0xB8BCC8), capBottom = false)
                cylinder(Vec3(0f, 0.02f, 0f), 0.34f, 0.34f, 0.01f, 14, rgb(0x101A3D), capBottom = false)
                for (k in 0 until 5) {
                    val a = k * 1.7f + deg
                    box(Vec3(sin(a) * 0.2f, 0.035f, cos(a) * 0.18f), Vec3(0.03f, 0.005f, 0.03f), rgb(0xFFFFFF))
                }
            }
        }
    }
}, "lights")
