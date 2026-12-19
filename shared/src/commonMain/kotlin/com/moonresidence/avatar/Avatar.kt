package com.moonresidence.avatar

import com.moonresidence.engine.Mat4
import com.moonresidence.engine.Node
import com.moonresidence.engine.PI_F
import com.moonresidence.engine.Vec3
import com.moonresidence.engine.angleDelta
import com.moonresidence.engine.ease
import com.moonresidence.engine.lerp
import com.moonresidence.engine.mesh
import com.moonresidence.engine.rgb
import com.moonresidence.engine.rgba
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

object AvatarColors {
    val suit = rgb(0xF1F1F6)
    val suitShadow = rgb(0xD9DAE3)
    val accent = rgb(0xA98BF5) // lavender trim
    val skin = rgb(0xF6D2B6)
    val cheek = rgb(0xF2A9A0)
    val hair = rgb(0xF2CF72) // blonde
    val hairDark = rgb(0xDDB45A)
    val eye = rgb(0x2E3448)
    val boot = rgb(0x8C8F9C)
    val glove = rgb(0xE4E5EC)
}

/**
 * The resident: a girl with blonde hair in a ponytail, in a white suit with lavender trim.
 * Origin at her feet, facing +Z. About 1.6 m tall, with a slightly big head so she reads well on a phone.
 */
class Avatar {
    val node = Node(name = "avatar")

    private val hips = Node(name = "hips")
    private val torso = Node(name = "torso")
    private val head = Node(name = "head")
    private val legL = Node(name = "legL"); private val kneeL = Node(name = "kneeL")
    private val legR = Node(name = "legR"); private val kneeR = Node(name = "kneeR")
    private val armL = Node(name = "armL"); private val elbowL = Node(name = "elbowL")
    private val armR = Node(name = "armR"); private val elbowR = Node(name = "elbowR")
    private val helmet = Node(name = "helmet")
    private val backpack = Node(name = "backpack")
    private val keys = Node(name = "keys")

    var helmetOn: Boolean
        get() = helmet.visible && helmetDrop <= 0f
        set(v) {
            helmet.visible = v; backpack.visible = v; helmetDrop = 0f
            helmet.position = Vec3(0f, 0f, 0f)
        }

    var holdingKeys: Boolean
        get() = keys.visible
        set(v) { keys.visible = v }

    /** Heading in radians (0 = facing +Z). */
    var heading: Float
        get() = node.rotY
        set(v) { node.rotY = v }

    private var walkPhase = 0f
    private var walkAmount = 0f
    private var seated = false
    private var armsUp = 0f
    private var wantArmsUp = 0f
    private var helmetDrop = 0f
    private var time = 0f

    init {
        val c = AvatarColors
        node.add(hips)
        hips.position = Vec3(0f, 0.80f, 0f)
        hips.add(mesh { box(Vec3(0f, 0f, 0f), Vec3(0.32f, 0.18f, 0.21f), c.suit) })

        // Legs hang from the hips; knees bend.
        for ((leg, knee, side) in listOf(Triple(legL, kneeL, 1f), Triple(legR, kneeR, -1f))) {
            hips.add(leg)
            leg.position = Vec3(0.095f * side, -0.04f, 0f)
            leg.add(mesh { rod(Vec3.ZERO, Vec3(0f, -0.38f, 0f), 0.072f, 8, c.suit, 0.064f) })
            leg.add(knee)
            knee.position = Vec3(0f, -0.38f, 0f)
            knee.add(mesh {
                rod(Vec3.ZERO, Vec3(0f, -0.30f, 0f), 0.064f, 8, c.suit, 0.06f)
                box(Vec3(0f, -0.33f, 0.035f), Vec3(0.13f, 0.09f, 0.23f), c.boot)
                cylinder(Vec3(0f, -0.08f, 0f), 0.068f, 0.068f, 0.03f, 8, c.accent)
            })
        }

        // Torso with lavender belt and a small chest panel.
        hips.add(torso)
        torso.position = Vec3(0f, 0.06f, 0f)
        torso.add(mesh {
            transformed(Mat4.scale(1f, 1f, 0.72f)) {
                cylinder(Vec3(0f, 0f, 0f), 0.165f, 0.19f, 0.42f, 12, c.suit)
                cylinder(Vec3(0f, 0.0f, 0f), 0.172f, 0.174f, 0.06f, 12, c.accent, capTop = false, capBottom = false)
            }
            box(Vec3(0f, 0.25f, 0.13f), Vec3(0.14f, 0.09f, 0.04f), c.suitShadow)
            box(Vec3(-0.03f, 0.255f, 0.152f), Vec3(0.03f, 0.03f, 0.01f), rgb(0x6EC8F5))
            box(Vec3(0.035f, 0.255f, 0.152f), Vec3(0.03f, 0.03f, 0.01f), rgb(0xF59E8B))
            cylinder(Vec3(0f, 0.41f, 0f), 0.11f, 0.10f, 0.06f, 12, c.suitShadow) // neck ring
        })
        torso.add(backpack)
        backpack.add(mesh {
            box(Vec3(0f, 0.24f, -0.2f), Vec3(0.34f, 0.42f, 0.16f), c.suitShadow, topColor = c.suit)
            box(Vec3(0f, 0.36f, -0.285f), Vec3(0.2f, 0.06f, 0.02f), c.accent)
        })

        // Arms.
        for ((arm, elbow, side) in listOf(Triple(armL, elbowL, 1f), Triple(armR, elbowR, -1f))) {
            torso.add(arm)
            arm.position = Vec3(0.215f * side, 0.37f, 0f)
            arm.rotZ = 0.12f * side
            arm.add(mesh {
                sphere(Vec3.ZERO, 0.07f, 5, 8, c.suit)
                rod(Vec3.ZERO, Vec3(0f, -0.28f, 0f), 0.058f, 8, c.suit, 0.054f)
            })
            arm.add(elbow)
            elbow.position = Vec3(0f, -0.28f, 0f)
            elbow.add(mesh {
                rod(Vec3.ZERO, Vec3(0f, -0.25f, 0f), 0.054f, 8, c.suit, 0.05f)
                cylinder(Vec3(0f, -0.23f, 0f), 0.058f, 0.058f, 0.03f, 8, c.accent)
                sphere(Vec3(0f, -0.29f, 0.01f), 0.058f, 5, 8, c.glove)
            })
        }

        // Keys in the right hand (hidden until she picks them up).
        elbowR.add(keys)
        keys.position = Vec3(0f, -0.33f, 0.05f)
        keys.add(mesh {
            cylinder(Vec3(0f, 0f, 0f), 0.03f, 0.03f, 0.008f, 8, rgb(0xC9CCD6))
            box(Vec3(0f, -0.05f, 0f), Vec3(0.05f, 0.07f, 0.025f), rgb(0xFFC94D))
        })
        keys.visible = false

        // Head, face and hair.
        torso.add(head)
        head.position = Vec3(0f, 0.45f, 0f)
        head.add(mesh {
            rod(Vec3(0f, -0.03f, 0f), Vec3(0f, 0.06f, 0f), 0.05f, 8, c.skin)
            sphere(Vec3(0f, 0.17f, 0f), 0.165f, 8, 14, c.skin)
            // Eyes, cheeks, smile.
            for (s in listOf(-1f, 1f)) {
                sphere(Vec3(0.058f * s, 0.18f, 0.148f), 0.022f, 4, 8, c.eye)
                sphere(Vec3(0.066f * s, 0.188f, 0.165f), 0.007f, 3, 6, rgb(0xFFFFFF))
                sphere(Vec3(0.09f * s, 0.125f, 0.135f), 0.026f, 3, 8, c.cheek, scale = Vec3(1f, 0.6f, 0.4f))
            }
            box(Vec3(0f, 0.105f, 0.158f), Vec3(0.045f, 0.012f, 0.01f), rgb(0xC9636B))
            // Hair: top cap, back, side locks and bangs.
            sphere(Vec3(0f, 0.19f, -0.012f), 0.178f, 5, 14, c.hair, latFrom = 22f, latTo = 90f)
            transformed(Mat4.translation(0f, 0.17f, -0.01f) * Mat4.rotationX(-PI_F / 2f)) {
                sphere(Vec3.ZERO, 0.176f, 5, 14, c.hair, latFrom = 0f, latTo = 90f, scale = Vec3(1f, 1f, 1.15f))
            }
            for (s in listOf(-1f, 1f)) {
                rod(Vec3(0.145f * s, 0.24f, 0.03f), Vec3(0.155f * s, 0.06f, 0.0f), 0.045f, 6, c.hair, 0.03f)
                sphere(Vec3(0.07f * s, 0.30f, 0.12f), 0.06f, 4, 8, c.hair, scale = Vec3(1.3f, 0.55f, 0.7f))
            }
            sphere(Vec3(0f, 0.31f, 0.13f), 0.055f, 4, 8, c.hair, scale = Vec3(1.2f, 0.5f, 0.7f))
            // Ponytail with a lavender hair tie.
            sphere(Vec3(0f, 0.27f, -0.175f), 0.035f, 4, 8, c.accent)
            rod(Vec3(0f, 0.26f, -0.19f), Vec3(0f, 0.02f, -0.27f), 0.06f, 8, c.hairDark, 0.022f)
        })

        // Helmet: clear dome with a white rim. Hidden until she puts it on.
        head.add(helmet)
        helmet.add(mesh {
            sphere(Vec3(0f, 0.17f, 0.0f), 0.28f, 8, 16, rgba(0xCFEAFF, 0.26f), latFrom = -35f, latTo = 90f)
        })
        helmet.add(mesh {
            cylinder(Vec3(0f, -0.07f, 0f), 0.235f, 0.235f, 0.05f, 16, c.suit)
            sphere(Vec3(0.12f, 0.33f, 0.17f), 0.03f, 3, 6, rgba(0xFFFFFF, 0.55f))
        })
        helmet.visible = false
        backpack.visible = false
    }

    /** Animate walking at [speed] metres per second (0 = standing). */
    fun animate(dt: Float, speed: Float) {
        time += dt
        val k = ease(8f, dt)
        walkAmount = lerp(walkAmount, (speed / 1.4f).coerceIn(0f, 1f), k)
        walkPhase += dt * (2f + 6f * walkAmount)
        armsUp = lerp(armsUp, wantArmsUp, ease(6f, dt))

        if (seated) {
            legL.rotX = -1.45f; legR.rotX = -1.45f
            kneeL.rotX = 1.4f; kneeR.rotX = 1.4f
            armL.rotX = -1.0f; armR.rotX = -1.0f
            elbowL.rotX = -0.5f; elbowR.rotX = -0.5f
            hips.position = Vec3(0f, 0.80f, 0f)
            torso.rotX = -0.08f
            head.rotX = 0f
        } else {
            val s = sin(walkPhase)
            legL.rotX = s * 0.55f * walkAmount
            legR.rotX = -s * 0.55f * walkAmount
            kneeL.rotX = max(0f, -s) * 0.7f * walkAmount
            kneeR.rotX = max(0f, s) * 0.7f * walkAmount
            val swing = 0.45f * walkAmount
            armL.rotX = lerp(-s * swing, -2.7f, armsUp)
            armR.rotX = lerp(s * swing, -2.7f, armsUp)
            elbowL.rotX = lerp(-0.25f * walkAmount, -0.2f, armsUp)
            elbowR.rotX = lerp(-0.25f * walkAmount, -0.2f, armsUp)
            // Small bounce when walking, gentle breathing when idle.
            val bob = abs(sin(walkPhase)) * 0.035f * walkAmount + sin(time * 1.6f) * 0.004f
            hips.position = Vec3(0f, 0.80f + bob, 0f)
            torso.rotX = 0.05f * walkAmount
            head.rotX = 0f
        }

        if (helmetDrop > 0f) {
            helmetDrop = max(0f, helmetDrop - dt / HELMET_SECONDS)
            val t = helmetDrop
            helmet.position = Vec3(0f, 0.55f * t * t, 0f)
            if (helmetDrop == 0f) wantArmsUp = 0f
        }
    }

    /** Starts the "put the helmet on" move: arms go up and the helmet comes down over her head. */
    fun putOnHelmet() {
        helmet.visible = true
        backpack.visible = true
        helmetDrop = 1f
        helmet.position = Vec3(0f, 0.55f, 0f)
        wantArmsUp = 1f
    }

    val isPuttingOnHelmet get() = helmetDrop > 0f

    fun sit(value: Boolean) {
        seated = value
    }

    /**
     * Moves toward [target] on the floor (y ignored) at [speed]. Returns true once there.
     */
    fun walkToward(target: Vec3, speed: Float, dt: Float): Boolean {
        val p = node.position
        val dx = target.x - p.x
        val dz = target.z - p.z
        val dist = sqrt(dx * dx + dz * dz)
        if (dist < 0.05f) {
            animate(dt, 0f)
            return true
        }
        val want = atan2(dx, dz)
        heading += angleDelta(heading, want) * ease(10f, dt)
        val step = minOf(dist, speed * dt)
        node.position = Vec3(p.x + dx / dist * step, p.y, p.z + dz / dist * step)
        animate(dt, speed)
        return false
    }

    /** Turns to face a point without moving. */
    fun face(target: Vec3, dt: Float) {
        val p = node.position
        val want = atan2(target.x - p.x, target.z - p.z)
        heading += angleDelta(heading, want) * ease(8f, dt)
    }

    companion object {
        const val HELMET_SECONDS = 1.3f
    }
}
