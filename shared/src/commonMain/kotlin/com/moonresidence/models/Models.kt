package com.moonresidence.models

import com.moonresidence.engine.Mat4
import com.moonresidence.engine.MeshBuilder
import com.moonresidence.engine.Node
import com.moonresidence.engine.Noise
import com.moonresidence.engine.PI_F
import com.moonresidence.engine.Vec3
import com.moonresidence.engine.mesh
import com.moonresidence.engine.mixColor
import com.moonresidence.engine.rgb
import com.moonresidence.engine.rgba
import com.moonresidence.engine.shade
import com.moonresidence.engine.smoothstep
import kotlin.math.cos
import kotlin.math.sin

object Palette {
    val regolith = rgb(0x9D998F)
    val regolithDark = rgb(0x7E7A72)
    val regolithLight = rgb(0xB9B5AA)
    val podWhite = rgb(0xECEBF2)
    val lavender = rgb(0xA98BF5)
    val teal = rgb(0x5CC8C0)
    val windowGlow = rgb(0x8FD8FF)
    val gold = rgb(0xD9A93E)
    val goldDark = rgb(0xB98A2A)
    val goldLight = rgb(0xEBC864)
    val silver = rgb(0xBFC3CC)
    val darkMetal = rgb(0x3B3D45)
}

/** The girl's rover: a small, friendly two-seater. Faces +Z; origin on the ground between the wheels. */
class Rover {
    val node = Node(name = "rover")

    /** Tilts with the terrain; everything except the root hangs off this. */
    val body = Node(name = "roverBody")
    private val wheels = ArrayList<Node>()
    private val steerNodes = ArrayList<Node>()

    /** Where the driver's feet-origin goes, in [body] space. */
    val driverSeat = Vec3(0.36f, 0.12f, -0.25f)

    init {
        node.add(body)
        body.add(mesh {
            // Chassis and deck.
            box(Vec3(0f, 0.55f, 0f), Vec3(1.25f, 0.12f, 2.3f), Palette.silver, topColor = rgb(0xD6D9E0))
            box(Vec3(0f, 0.47f, 0f), Vec3(0.5f, 0.1f, 2.0f), Palette.darkMetal)
            // Fenders.
            for (sx in listOf(-1f, 1f)) for (sz in listOf(-1f, 1f)) {
                box(Vec3(0.78f * sx, 0.86f, 0.82f * sz), Vec3(0.36f, 0.05f, 0.9f), Palette.lavender)
                box(Vec3(0.62f * sx, 0.72f, 0.82f * sz), Vec3(0.04f, 0.3f, 0.6f), Palette.silver)
            }
            // Seats.
            for (sx in listOf(-1f, 1f)) {
                box(Vec3(0.36f * sx, 0.68f, -0.2f), Vec3(0.48f, 0.12f, 0.5f), rgb(0x6C7FD8))
                box(Vec3(0.36f * sx, 0.98f, -0.47f), Vec3(0.48f, 0.55f, 0.08f), rgb(0x6C7FD8))
            }
            // Console with a glowing screen, and a joystick handle in the middle.
            box(Vec3(0f, 0.85f, 0.55f), Vec3(0.5f, 0.42f, 0.22f), Palette.darkMetal)
            box(Vec3(0f, 0.95f, 0.44f), Vec3(0.36f, 0.16f, 0.02f), rgb(0x2B2F3A))
            rod(Vec3(0f, 0.62f, 0.15f), Vec3(0f, 0.86f, 0.2f), 0.025f, 6, Palette.darkMetal)
            sphere(Vec3(0f, 0.88f, 0.2f), 0.04f, 3, 6, Palette.lavender)
            // Antenna mast with a dish.
            rod(Vec3(-0.45f, 0.6f, 0.95f), Vec3(-0.45f, 1.75f, 0.95f), 0.025f, 6, Palette.silver)
            transformed(Mat4.translation(-0.45f, 1.75f, 0.95f) * Mat4.rotationX(-0.9f)) {
                cylinder(Vec3(0f, 0f, 0f), 0.04f, 0.34f, 0.14f, 12, rgb(0xE6E7EE), capTop = true, capBottom = false, topColor = rgb(0xCDD0D9))
            }
            // Cargo box at the back.
            box(Vec3(0f, 0.75f, -0.92f), Vec3(1.0f, 0.3f, 0.38f), Palette.podWhite, topColor = Palette.lavender)
        })
        body.add(mesh(emissive = true) {
            box(Vec3(0f, 0.95f, 0.432f), Vec3(0.32f, 0.12f, 0.01f), rgb(0x7FE7FF))
            for (sx in listOf(-1f, 1f)) box(Vec3(0.4f * sx, 0.56f, 1.16f), Vec3(0.16f, 0.07f, 0.02f), rgb(0xFFF4C2))
        })
        // Wheels: steer nodes at the front, then the spinning wheel.
        for (sz in listOf(1f, -1f)) for (sx in listOf(-1f, 1f)) {
            val steer = Node(name = "steer")
            steer.position = Vec3(0.78f * sx, 0.38f, 0.82f * sz)
            body.add(steer)
            if (sz > 0) steerNodes.add(steer)
            val wheel = Node(wheelMesh, "wheel")
            steer.add(wheel)
            wheels.add(wheel)
        }
    }

    fun spinWheels(distance: Float) {
        for (w in wheels) w.rotX += distance / 0.38f
    }

    fun steer(angle: Float) {
        for (s in steerNodes) s.rotY = angle
    }

    companion object {
        private val wheelMesh = mesh {
            transformed(Mat4.rotationZ(PI_F / 2f) * Mat4.translation(0f, -0.12f, 0f)) {
                cylinder(Vec3.ZERO, 0.38f, 0.38f, 0.24f, 14, rgb(0x55565E), topColor = rgb(0x8A8C96), smooth = false)
                // Tread blocks.
                for (i in 0 until 14) {
                    val a = i * 2f * PI_F / 14
                    box(Vec3(sin(a) * 0.385f, 0.12f, cos(a) * 0.385f), Vec3(0.06f, 0.25f, 0.06f), rgb(0x3F4047))
                }
                cylinder(Vec3(0f, 0.24f, 0f), 0.12f, 0.1f, 0.03f, 8, Palette.lavender)
                cylinder(Vec3(0f, -0.03f, 0f), 0.1f, 0.12f, 0.03f, 8, Palette.lavender)
            }
        }
    }
}

/** Earth, as seen from the Moon: blue oceans, some land, swirls of cloud. */
fun earthNode(radius: Float): Node = Node(mesh {
    icosphere(
        Vec3.ZERO, radius, 3, rgb(0x2F6FD6),
        colorAt = { u ->
            val land = Noise.fbm(u.x * 2.2f + 5f, u.y * 2.2f, u.z * 2.2f)
            val cloud = Noise.fbm(u.x * 4f, u.y * 5f + 9f, u.z * 4f)
            var c = if (land > 0.56f) mixColor(rgb(0x5E9A4B), rgb(0xC8B27A), smoothstep((land - 0.56f) * 6f)) else rgb(0x2C64C9)
            if (kotlin.math.abs(u.y) > 0.82f) c = rgb(0xF4F7FF)
            if (cloud > 0.58f) c = mixColor(c, rgb(0xFFFFFF), smoothstep((cloud - 0.58f) * 8f))
            c
        },
    )
}, "earth")

/** A rock with an irregular, faceted shape. */
fun boulderNode(seed: Int, size: Float): Node {
    val base = mixColor(Palette.regolithDark, Palette.regolith, Noise.random(seed, 1))
    return Node(mesh {
        icosphere(
            Vec3(0f, size * 0.45f, 0f), size, 1, base, smooth = false,
            displace = { u -> 0.75f + 0.5f * Noise.value(u.x * 2.3f + seed, u.y * 2.3f, u.z * 2.3f) },
            colorAt = { u -> shade(base, 0.85f + 0.3f * Noise.value(u.x * 3f, u.y * 3f + seed, u.z * 3f)) },
        )
    }, "boulder")
}

/** The pod from outside: a white dome on a ring of legs, with a lavender band, windows and an airlock. */
fun podExteriorNode(): Node {
    val n = Node(name = "podExterior")
    n.add(mesh {
        cylinder(Vec3(0f, 0.25f, 0f), 4.2f, 4.2f, 2.3f, 28, Palette.podWhite, capTop = false, capBottom = false)
        cylinder(Vec3(0f, 1.5f, 0f), 4.22f, 4.22f, 0.22f, 28, Palette.lavender, capTop = false, capBottom = false)
        sphere(Vec3(0f, 2.55f, 0f), 4.2f, 6, 28, Palette.podWhite, latFrom = 0f, latTo = 90f, scale = Vec3(1f, 0.55f, 1f))
        cylinder(Vec3(0f, 0f, 0f), 4.4f, 4.25f, 0.25f, 28, rgb(0x8D9099), capBottom = false)
        // Airlock porch facing the rover (toward +X/+Z).
        transformed(Mat4.rotationY(PI_F / 4f)) {
            box(Vec3(0f, 1.2f, 4.35f), Vec3(1.6f, 2.2f, 0.7f), Palette.podWhite, topColor = Palette.lavender)
            box(Vec3(0f, 1.05f, 4.71f), Vec3(1.0f, 1.8f, 0.04f), rgb(0x9AA0AE))
            box(Vec3(0f, 0.12f, 4.9f), Vec3(1.6f, 0.24f, 1.0f), rgb(0x8D9099))
        }
        // Solar panels on posts.
        for (side in listOf(-1f, 1f)) {
            val px = 7.5f * side
            rod(Vec3(px, 0f, -2.5f), Vec3(px, 1.6f, -2.5f), 0.07f, 6, Palette.silver)
            transformed(Mat4.translation(px, 1.7f, -2.5f) * Mat4.rotationX(-0.6f)) {
                box(Vec3.ZERO, Vec3(2.6f, 0.06f, 1.5f), rgb(0x2B3F86), topColor = rgb(0x3550A8))
            }
        }
        // Mast with a dish on top of the dome.
        rod(Vec3(1.4f, 4.2f, -1.2f), Vec3(1.4f, 5.4f, -1.2f), 0.05f, 6, Palette.silver)
        transformed(Mat4.translation(1.4f, 5.4f, -1.2f) * Mat4.rotationX(-0.7f)) {
            cylinder(Vec3.ZERO, 0.05f, 0.5f, 0.2f, 12, rgb(0xE6E7EE), capBottom = false)
        }
    })
    n.add(podPortholes())
    return n
}

/** Round porthole lights are drawn as short cylinders; rotate them to face outward. */
private fun MeshBuilder.porthole(angle: Float, y: Float, radius: Float, color: Int) {
    transformed(Mat4.rotationY(angle) * Mat4.translation(0f, y, 4.21f) * Mat4.rotationX(PI_F / 2f)) {
        cylinder(Vec3.ZERO, radius, radius, 0.03f, 12, color, capBottom = false)
    }
}

fun podPortholes(): Node = Node(mesh(emissive = true) {
    for (i in 0 until 7) porthole(PI_F / 4f + 0.85f + i * 0.72f, 1.15f, 0.34f, Palette.windowGlow)
}, "portholes")

/**
 * Apollo 11's lunar module descent stage, as it stands at Tranquility Base:
 * the gold-foil base the ascent stage launched from. The ladder leg faces +Z.
 */
fun eagleDescentStage(): Node {
    val n = Node(name = "eagle")
    val foil = listOf(Palette.gold, Palette.goldDark, Palette.goldLight, rgb(0x2E2E33))
    n.add(mesh {
        // Octagonal body, foil panels in varied tones.
        val r = 2.05f
        val y0 = 0.95f; val y1 = 2.55f
        for (i in 0 until 8) {
            val a0 = (i + 0.5f) * 2f * PI_F / 8f
            val a1 = (i + 1.5f) * 2f * PI_F / 8f
            val p0 = Vec3(sin(a0) * r, 0f, cos(a0) * r)
            val p1 = Vec3(sin(a1) * r, 0f, cos(a1) * r)
            val out = (p0 + p1).normalized()
            val color = foil[(i * 3) % foil.size]
            quad(p0 + Vec3(0f, y0, 0f), p1 + Vec3(0f, y0, 0f), p1 + Vec3(0f, y1, 0f), p0 + Vec3(0f, y1, 0f), color, out)
            // Crinkled foil: a lighter band on each panel.
            quad(
                p0 * 1.002f + Vec3(0f, 1.55f, 0f), p1 * 1.002f + Vec3(0f, 1.55f, 0f),
                p1 * 1.002f + Vec3(0f, 1.85f, 0f), p0 * 1.002f + Vec3(0f, 1.85f, 0f),
                shade(color, 1.15f), out,
            )
            tri(Vec3(0f, y1, 0f), p0 + Vec3(0f, y1, 0f), p1 + Vec3(0f, y1, 0f), rgb(0x9A9BA3), Vec3.UP)
            tri(Vec3(0f, y0, 0f), p0 + Vec3(0f, y0, 0f), p1 + Vec3(0f, y0, 0f), rgb(0x55565C), -Vec3.UP)
        }
        // Descent engine bell underneath.
        cylinder(Vec3(0f, 0.45f, 0f), 0.75f, 0.3f, 0.5f, 12, rgb(0x6D6E75), capBottom = false)
        // Four legs; the one with the ladder faces +Z.
        for (i in 0 until 4) {
            val a = i * PI_F / 2f
            val d = Vec3(sin(a), 0f, cos(a))
            val pad = d * 4.1f + Vec3(0f, 0.1f, 0f)
            val side = Vec3(cos(a), 0f, -sin(a))
            rod(d * 1.95f + Vec3(0f, 2.2f, 0f), pad + Vec3(0f, 0.12f, 0f), 0.09f, 6, Palette.goldLight)
            rod(d * 1.9f + side * 0.9f + Vec3(0f, 1.0f, 0f), d * 3.0f + Vec3(0f, 1.0f, 0f), 0.05f, 6, Palette.silver)
            rod(d * 1.9f - side * 0.9f + Vec3(0f, 1.0f, 0f), d * 3.0f + Vec3(0f, 1.0f, 0f), 0.05f, 6, Palette.silver)
            cylinder(pad - Vec3(0f, 0.1f, 0f), 0.42f, 0.34f, 0.16f, 10, rgb(0xC9CCD4))
            // Contact probe pointing down from the pad (bent on landing).
            rod(pad, pad + d * 0.5f + Vec3(0f, -0.08f, 0f), 0.02f, 4, Palette.silver)
        }
        // Ladder on the +Z leg, down to the porch.
        for (sx in listOf(-0.28f, 0.28f)) rod(Vec3(sx, 0.9f, 3.3f), Vec3(sx, 2.5f, 2.15f), 0.03f, 4, Palette.goldLight)
        for (k in 0 until 8) {
            val t = k / 8f
            val y = 0.98f + 1.45f * t
            val z = 3.25f - 1.05f * t
            box(Vec3(0f, y, z), Vec3(0.56f, 0.025f, 0.05f), Palette.goldLight)
        }
        box(Vec3(0f, 2.58f, 2.05f), Vec3(1.1f, 0.06f, 0.8f), rgb(0x9A9BA3))
    })
    return n
}

/** The commemorative plaque on the ladder leg. */
fun plaqueNode(): Node = Node(mesh {
    transformed(Mat4.translation(0f, 1.45f, 3.06f) * Mat4.rotationX(-0.25f)) {
        box(Vec3.ZERO, Vec3(0.46f, 0.3f, 0.02f), rgb(0xE8EAF0))
        box(Vec3(0f, 0.07f, 0.012f), Vec3(0.34f, 0.025f, 0.005f), rgb(0x8A8E99))
        box(Vec3(0f, 0.0f, 0.012f), Vec3(0.38f, 0.018f, 0.005f), rgb(0x8A8E99))
        box(Vec3(0f, -0.06f, 0.012f), Vec3(0.3f, 0.018f, 0.005f), rgb(0x8A8E99))
    }
}, "plaque")

/** The US flag with its horizontal top rod, as it stood in 1969. */
fun flagNode(): Node {
    val n = Node(name = "flag")
    n.add(mesh {
        rod(Vec3(0f, 0f, 0f), Vec3(0f, 2.3f, 0f), 0.025f, 6, rgb(0xE2E4EA))
        rod(Vec3(0f, 2.25f, 0f), Vec3(1.0f, 2.25f, 0f), 0.015f, 4, rgb(0xE2E4EA))
    })
    n.add(mesh(cull = false) {
        val w = 0.95f; val h = 0.62f; val top = 2.24f
        val stripes = 7
        for (i in 0 until stripes) {
            val y1 = top - i * h / stripes
            val y0 = y1 - h / stripes
            val color = if (i % 2 == 0) rgb(0xC8323A) else rgb(0xF4F4F6)
            // A slight ripple so it doesn't look like cardboard.
            for (k in 0 until 4) {
                val x0 = 0.03f + w * k / 4f; val x1 = 0.03f + w * (k + 1) / 4f
                val z0 = sin(k * 1.3f) * 0.04f; val z1 = sin((k + 1) * 1.3f) * 0.04f
                quad(Vec3(x0, y0, z0), Vec3(x1, y0, z1), Vec3(x1, y1, z1), Vec3(x0, y1, z0), color)
            }
        }
        // Blue canton with a few stars.
        quad(Vec3(0.03f, top - 0.34f, 0.012f), Vec3(0.43f, top - 0.34f, 0.038f), Vec3(0.43f, top, 0.038f), Vec3(0.03f, top, 0.012f), rgb(0x27367A))
        for (r in 0 until 3) for (c in 0 until 4) {
            val x = 0.08f + c * 0.1f; val y = top - 0.06f - r * 0.1f
            val z = 0.02f + c * 0.005f
            quad(Vec3(x, y, z), Vec3(x + 0.03f, y, z), Vec3(x + 0.03f, y + 0.03f, z), Vec3(x, y + 0.03f, z), rgb(0xFFFFFF))
        }
    })
    return n
}

/** Laser Ranging Retroreflector: a tilted array of corner-cube prisms on a stand. */
fun retroreflectorNode(): Node = Node(mesh {
    rod(Vec3(-0.25f, 0f, -0.1f), Vec3(-0.25f, 0.35f, -0.1f), 0.03f, 4, Palette.silver)
    rod(Vec3(0.25f, 0f, -0.1f), Vec3(0.25f, 0.35f, -0.1f), 0.03f, 4, Palette.silver)
    rod(Vec3(0f, 0f, 0.2f), Vec3(0f, 0.22f, 0.1f), 0.03f, 4, Palette.silver)
    transformed(Mat4.translation(0f, 0.38f, 0f) * Mat4.rotationX(-0.6f)) {
        box(Vec3.ZERO, Vec3(0.62f, 0.05f, 0.62f), rgb(0xC8CCD5))
        for (i in 0 until 5) for (j in 0 until 5) {
            box(Vec3(-0.24f + i * 0.12f, 0.03f, -0.24f + j * 0.12f), Vec3(0.09f, 0.012f, 0.09f), rgb(0x30364A))
        }
    }
}, "retroreflector")

/** Passive Seismic Experiment Package: an instrument box with two solar panel wings. */
fun seismometerNode(): Node = Node(mesh {
    box(Vec3(0f, 0.3f, 0f), Vec3(0.5f, 0.5f, 0.5f), Palette.gold, topColor = Palette.silver)
    for (sx in listOf(-1f, 1f)) {
        box(Vec3(0.72f * sx, 0.5f, 0f), Vec3(0.9f, 0.03f, 0.6f), rgb(0x2B3F86), topColor = rgb(0x3A55B0))
        rod(Vec3(0.25f * sx, 0.5f, 0f), Vec3(0.3f * sx, 0.5f, 0f), 0.02f, 4, Palette.silver)
    }
    rod(Vec3(0.1f, 0.55f, 0.1f), Vec3(0.1f, 1.0f, 0.1f), 0.012f, 4, Palette.silver)
    cylinder(Vec3(0.1f, 1.0f, 0.1f), 0.03f, 0.08f, 0.05f, 8, rgb(0xE6E7EE))
}, "seismometer")

/** A bootprint pressed into the dust. */
fun footprintMesh() = mesh {
    transformed(Mat4.scale(0.13f, 1f, 0.3f)) {
        disc(Vec3(0f, 0.015f, 0f), 1f, 10, rgb(0x6F6B64))
    }
    for (k in 0 until 5) {
        box(Vec3(0f, 0.02f, -0.22f + k * 0.11f), Vec3(0.2f, 0.004f, 0.025f), rgb(0x5C5953))
    }
}

/** The small memorial packet: a disc of goodwill messages and a gold olive branch. */
fun memorialNode(): Node = Node(mesh {
    cylinder(Vec3(0f, 0.01f, 0f), 0.1f, 0.1f, 0.015f, 12, rgb(0xE9EAEE))
    box(Vec3(0.2f, 0.02f, 0.02f), Vec3(0.18f, 0.03f, 0.1f), rgb(0xD8D2C4))
    rod(Vec3(-0.25f, 0.02f, 0.05f), Vec3(-0.05f, 0.02f, 0.12f), 0.01f, 4, Palette.goldLight)
    for (k in 0 until 4) {
        val t = k / 4f
        sphere(Vec3(-0.22f + 0.17f * t, 0.025f, 0.06f + 0.06f * t + 0.02f), 0.018f, 2, 5, Palette.gold, scale = Vec3(1.6f, 0.5f, 0.8f))
    }
}, "memorial")

/** Museum sign on a post. */
fun signNode(): Node = Node(mesh {
    rod(Vec3(0f, 0f, 0f), Vec3(0f, 1.1f, 0f), 0.04f, 6, Palette.silver)
    box(Vec3(0f, 1.25f, 0.03f), Vec3(1.1f, 0.6f, 0.05f), Palette.podWhite)
    box(Vec3(0f, 1.42f, 0.06f), Vec3(0.9f, 0.08f, 0.01f), Palette.lavender)
    box(Vec3(0f, 1.25f, 0.06f), Vec3(0.8f, 0.04f, 0.01f), rgb(0x8A8E99))
    box(Vec3(0f, 1.15f, 0.06f), Vec3(0.7f, 0.04f, 0.01f), rgb(0x8A8E99))
}, "sign")
