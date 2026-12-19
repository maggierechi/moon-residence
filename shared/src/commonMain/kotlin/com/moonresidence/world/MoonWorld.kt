package com.moonresidence.world

import com.moonresidence.engine.MeshBuilder
import com.moonresidence.engine.Node
import com.moonresidence.engine.Noise
import com.moonresidence.engine.Vec3
import com.moonresidence.engine.mixColor
import com.moonresidence.engine.mesh
import com.moonresidence.engine.shade
import com.moonresidence.engine.smoothstep
import com.moonresidence.models.Palette
import com.moonresidence.models.boulderNode
import com.moonresidence.models.eagleDescentStage
import com.moonresidence.models.flagNode
import com.moonresidence.models.footprintMesh
import com.moonresidence.models.memorialNode
import com.moonresidence.models.plaqueNode
import com.moonresidence.models.podExteriorNode
import com.moonresidence.models.retroreflectorNode
import com.moonresidence.models.seismometerNode
import com.moonresidence.models.signNode
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The patch of the Sea of Tranquility between your pod (at the origin) and the
 * Apollo 11 landing site. Distances are squeezed so the drive takes under half a minute.
 */
object MoonWorld {
    val POD = Vec3(0f, 0f, 0f)
    val SITE = Vec3(-52f, 0f, -150f)

    /** The site is turned so the lander's ladder faces the way visitors arrive from. */
    val SITE_ROTATION = atan2(POD.x - SITE.x, POD.z - SITE.z)

    const val MIN_X = -100f
    const val MAX_X = 60f
    const val MIN_Z = -210f
    const val MAX_Z = 50f
    const val BARRIER_RADIUS = 12.5f

    class Crater(val x: Float, val z: Float, val r: Float) {
        val depth = r * 0.22f
    }

    class Rock(val x: Float, val z: Float, val size: Float, val seed: Int)

    val craters: List<Crater> = buildList {
        var i = 0
        while (size < 26 && i < 500) {
            val x = MIN_X + Noise.random(21, i) * (MAX_X - MIN_X)
            val z = MIN_Z + Noise.random(23, i) * (MAX_Z - MIN_Z)
            val r = 3.5f + 10f * Noise.random(25, i) * Noise.random(27, i)
            i++
            if (dist(x, z, POD) < 18f + r * 1.6f) continue
            if (dist(x, z, SITE) < 26f + r * 1.6f) continue
            add(Crater(x, z, r))
        }
        // Little West crater, a short walk east of the landing site.
        add(Crater(SITE.x + 38f, SITE.z + 8f, 9f))
    }

    val rocks: List<Rock> = buildList {
        var i = 0
        while (size < 55 && i < 800) {
            val x = MIN_X + Noise.random(31, i) * (MAX_X - MIN_X)
            val z = MIN_Z + Noise.random(33, i) * (MAX_Z - MIN_Z)
            val s = 0.35f + 1.2f * Noise.random(35, i) * Noise.random(37, i)
            i++
            if (dist(x, z, POD) < 11f) continue
            if (dist(x, z, SITE) < 20f) continue
            add(Rock(x, z, s, i))
        }
    }

    private fun dist(x: Float, z: Float, p: Vec3): Float {
        val dx = x - p.x; val dz = z - p.z
        return sqrt(dx * dx + dz * dz)
    }

    /** Ground height at a point, in metres. */
    fun height(x: Float, z: Float): Float {
        var h = (Noise.fbm(x * 0.012f, 0.5f, z * 0.012f, 3) - 0.5f) * 7f +
            (Noise.fbm(x * 0.07f, 3.1f, z * 0.07f, 2) - 0.5f) * 0.9f
        for (c in craters) {
            val dx = x - c.x; val dz = z - c.z
            val d2 = dx * dx + dz * dz
            if (d2 > c.r * c.r * 3.2f) continue
            val q = sqrt(d2) / c.r
            if (q < 1f) h += c.depth * (q * q - 1f)
            val rim = (q - 1f) / 0.28f
            h += c.depth * 0.35f * exp(-rim * rim)
        }
        // Level ground around the pod and the landing site.
        val flatPod = smoothstep((dist(x, z, POD) - 9f) / 12f)
        val flatSite = smoothstep((dist(x, z, SITE) - 16f) / 14f)
        return h * flatPod * flatSite
    }

    fun groundColor(x: Float, y: Float, z: Float): Int {
        val n = Noise.fbm(x * 0.15f, 7f, z * 0.15f, 2)
        var c = mixColor(Palette.regolithDark, Palette.regolithLight, 0.25f + 0.6f * n)
        c = shade(c, 0.92f + y * 0.03f)
        return c
    }

    /**
     * Terrain split into square chunks, so the renderer can skip the ones out of view.
     * [cell] is the grid spacing in metres.
     */
    fun terrain(center: Vec3, radius: Float, chunk: Float = 20f, cell: Float = 10f / 3f): Node {
        val n = Node(name = "terrain")
        var cz = MIN_Z
        while (cz < MAX_Z) {
            var cx = MIN_X
            while (cx < MAX_X) {
                val mx = cx + chunk / 2; val mz = cz + chunk / 2
                if (dist(mx, mz, center) < radius + chunk) {
                    val x0 = cx; val z0 = cz
                    n.add(mesh {
                        terrain(x0, z0, x0 + chunk, z0 + chunk, cell, ::height, ::groundColor)
                    }, "chunk")
                }
                cx += chunk
            }
            cz += chunk
        }
        return n
    }

    fun rocksNode(center: Vec3, radius: Float): Node {
        val n = Node(name = "rocks")
        for (r in rocks) {
            if (dist(r.x, r.z, center) > radius) continue
            n.add(boulderNode(r.seed, r.size).apply {
                position = Vec3(r.x, height(r.x, r.z) - r.size * 0.25f, r.z)
                rotY = r.seed * 0.7f
            })
        }
        return n
    }

    fun podNode(): Node = podExteriorNode().apply { position = POD }

    /** Exhibit ids used for tapping and for the info cards. */
    object Exhibit {
        const val EAGLE = "eagle"
        const val PLAQUE = "plaque"
        const val FLAG = "flag"
        const val LASER = "laser"
        const val SEISMOMETER = "seismometer"
        const val FOOTPRINTS = "footprints"
        const val MEMORIAL = "memorial"
        const val SIGN = "sign"
    }

    /** Local positions (before [SITE_ROTATION]) of each exhibit's tap point. */
    val exhibitPoints = mapOf(
        Exhibit.EAGLE to Vec3(0f, 2f, 0f),
        Exhibit.PLAQUE to Vec3(0f, 1.45f, 3.1f),
        Exhibit.FLAG to Vec3(-3.8f, 1.6f, 6.6f),
        Exhibit.LASER to Vec3(-7.5f, 0.4f, -1.2f),
        Exhibit.SEISMOMETER to Vec3(-6f, 0.4f, -6.2f),
        Exhibit.FOOTPRINTS to Vec3(1.2f, 0.05f, 6.4f),
        Exhibit.MEMORIAL to Vec3(2.2f, 0.05f, 4.4f),
        Exhibit.SIGN to Vec3(5.2f, 1.25f, 13.6f),
    )

    fun siteToWorld(local: Vec3): Vec3 {
        val c = cos(SITE_ROTATION); val s = sin(SITE_ROTATION)
        return Vec3(SITE.x + local.x * c + local.z * s, local.y, SITE.z - local.x * s + local.z * c)
    }

    /**
     * Tranquility Base as Armstrong and Aldrin left it, with a museum rope around it.
     * When [pickable], each exhibit reports its id when tapped.
     */
    fun apolloSite(pickable: Boolean): Node {
        val site = Node(name = "tranquilityBase")
        site.position = SITE
        site.rotY = SITE_ROTATION

        fun pick(node: Node, id: String, radius: Float) {
            if (!pickable) return
            node.pickId = id
            node.pickRadius = radius
        }

        val eagle = site.add(eagleDescentStage())
        pick(eagle, Exhibit.EAGLE, 2.8f)
        eagle.pickOffset = Vec3(0f, 1.8f, 0f)
        val plaque = site.add(plaqueNode())
        pick(plaque, Exhibit.PLAQUE, 0.6f)
        plaque.pickOffset = Vec3(0f, 1.45f, 3.06f)

        site.add(flagNode().apply {
            position = Vec3(-3.8f, 0f, 6.6f); rotY = 0.5f
            pick(this, Exhibit.FLAG, 1.0f); pickOffset = Vec3(0.45f, 1.7f, 0f)
        })
        site.add(retroreflectorNode().apply {
            position = Vec3(-7.5f, 0f, -1.2f); rotY = 1.2f
            pick(this, Exhibit.LASER, 0.8f); pickOffset = Vec3(0f, 0.35f, 0f)
        })
        site.add(seismometerNode().apply {
            position = Vec3(-6f, 0f, -6.2f); rotY = 0.9f
            pick(this, Exhibit.SEISMOMETER, 0.9f); pickOffset = Vec3(0f, 0.4f, 0f)
        })
        site.add(memorialNode().apply {
            position = Vec3(2.2f, 0f, 4.4f)
            pick(this, Exhibit.MEMORIAL, 0.6f)
            depthBias = 0.3f
        })

        // Bootprints: from the ladder out to the flag and the experiments, and back.
        val prints = Node(name = "footprints")
        val printMesh = footprintMesh()
        val paths = listOf(
            listOf(Vec3(0.3f, 0f, 3.9f), Vec3(1.2f, 0f, 6.4f), Vec3(-1.5f, 0f, 7.4f), Vec3(-3.4f, 0f, 6.9f)),
            listOf(Vec3(-0.6f, 0f, 3.9f), Vec3(-3.5f, 0f, 3.5f), Vec3(-6.8f, 0f, -0.6f), Vec3(-6.1f, 0f, -5.4f)),
            listOf(Vec3(0.9f, 0f, 4.1f), Vec3(2.0f, 0f, 4.7f), Vec3(4.5f, 0f, 3.6f), Vec3(5.6f, 0f, 1.0f)),
        )
        var k = 0
        for (path in paths) {
            for (i in 0 until path.size - 1) {
                val a = path[i]; val b = path[i + 1]
                val d = b - a
                val len = d.length()
                val steps = (len / 0.45f).toInt()
                val heading = atan2(d.x, d.z)
                val side = Vec3(d.z, 0f, -d.x).normalized()
                for (s in 0 until steps) {
                    val p = a + d * (s / steps.toFloat()) + side * (if (k % 2 == 0) 0.13f else -0.13f)
                    prints.add(printMesh) { position = p; rotY = heading + (if (k % 2 == 0) 0.08f else -0.08f) }
                    k++
                }
            }
        }
        prints.depthBias = 0.15f
        site.add(prints)
        // An invisible tap target for the prints right by the ladder.
        site.add(Node(name = "printsTap").apply {
            position = Vec3(1.2f, 0.05f, 6.4f)
            pick(this, Exhibit.FOOTPRINTS, 0.8f)
        })

        // Museum rope on short posts, and a sign where visitors arrive.
        site.add(mesh {
            barrier(BARRIER_RADIUS, 28)
        }, "barrier")
        site.add(signNode().apply {
            position = Vec3(5.2f, 0f, 13.6f); rotY = 0.36f
            pick(this, Exhibit.SIGN, 0.9f); pickOffset = Vec3(0f, 1.25f, 0f)
        })
        return site
    }

    private fun MeshBuilder.barrier(radius: Float, posts: Int) {
        val postColor = Palette.silver
        val rope = Palette.lavender
        for (i in 0 until posts) {
            val a0 = i * 2f * kotlin.math.PI.toFloat() / posts
            val a1 = (i + 1) * 2f * kotlin.math.PI.toFloat() / posts
            val p0 = Vec3(sin(a0) * radius, 0f, cos(a0) * radius)
            val p1 = Vec3(sin(a1) * radius, 0f, cos(a1) * radius)
            rod(p0, p0 + Vec3(0f, 0.8f, 0f), 0.05f, 5, postColor)
            sphere(p0 + Vec3(0f, 0.82f, 0f), 0.07f, 3, 6, postColor)
            rod(p0 + Vec3(0f, 0.7f, 0f), p1 + Vec3(0f, 0.7f, 0f), 0.02f, 3, rope)
        }
    }
}
