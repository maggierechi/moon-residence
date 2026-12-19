package com.moonresidence.scenes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.moonresidence.engine.Camera
import com.moonresidence.engine.DEG
import com.moonresidence.engine.Mesh
import com.moonresidence.engine.Node
import com.moonresidence.engine.Noise
import com.moonresidence.engine.OrbitRig
import com.moonresidence.engine.Scene3D
import com.moonresidence.engine.Sprite
import com.moonresidence.engine.Vec3
import com.moonresidence.engine.latLonToUnit
import com.moonresidence.engine.mesh
import com.moonresidence.engine.mixColor
import com.moonresidence.engine.rgb
import com.moonresidence.engine.rgba
import com.moonresidence.engine.shade
import com.moonresidence.engine.smoothstep
import kotlin.math.acos
import kotlin.math.sin

/**
 * Opening scene: the Moon in space, with the near side's real seas (maria) in roughly
 * the right places. Drag to spin it, tap it to dive down to your pod.
 */
class MoonGlobeScene(private val onArrived: () -> Unit) : Scene3D {
    override val root = Node(name = "space")
    override val camera = Camera().apply { near = 0.01f; far = 50f; fovY = 45f * DEG }
    override val sunDirection = Vec3(1f, 0.25f, 0.75f).normalized()
    override val ambient = 0.10f
    override val diffuse = 1.0f

    private val rig = OrbitRig(
        target = Vec3.ZERO, yaw = 0f, pitch = 8f * DEG, distance = 3.1f,
        minPitch = -75f * DEG, maxPitch = 75f * DEG, minDistance = 2.0f, maxDistance = 5.5f,
    ).apply { smoothing = 5f }

    /** Where the pod is: the Sea of Tranquility, a short drive from the Apollo 11 site. */
    val podUnit = latLonToUnit(POD_LAT, POD_LON)
    private val marker = Sprite(podUnit * 1.01f, 0.025f, rgba(0x7FE7FF, 0.95f))
    private val halo = Sprite(podUnit * 1.012f, 0.05f, rgba(0x7FE7FF, 0.3f))
    override val sprites = listOf(halo, marker)

    private var time = 0f
    private var idle = 0f
    var diving by mutableStateOf(false)
        private set
    private var diveTime = 0f
    private var arrived = false

    /** 0..1 progress of the final dive, for the fade to the pod. */
    var diveProgress = 0f
        private set

    init {
        root.add(moonMesh(), "moon") {
            pickId = "moon"
            pickRadius = 1f
        }
        rig.apply(camera)
    }

    override fun update(dt: Float) {
        time += dt
        idle += dt
        val pulse = 0.5f + 0.5f * sin(time * 3f)
        halo.size = 0.035f + 0.03f * pulse
        if (diving) {
            diveTime += dt
            diveProgress = (diveTime / DIVE_SECONDS).coerceIn(0f, 1f)
            val t = smoothstep(diveProgress)
            rig.wantedYaw = POD_LON * DEG
            rig.wantedPitch = POD_LAT * DEG
            rig.minDistance = 1.0f
            rig.wantedDistance = 3.1f - (3.1f - 1.05f) * t
            rig.smoothing = 2.5f + 6f * t
            if (diveProgress >= 1f && !arrived) {
                arrived = true
                onArrived()
            }
        } else if (idle > 2.5f) {
            rig.wantedYaw += dt * 0.12f // Slow spin while nobody touches it.
        }
        rig.update(dt, camera)
    }

    override fun onDrag(dx: Float, dy: Float) {
        if (diving) return
        idle = 0f
        rig.drag(dx * 0.9f, dy * 0.9f)
    }

    override fun onPinch(zoom: Float) {
        if (!diving) rig.pinch(zoom)
    }

    override fun onTap(pickId: String?) {
        if (pickId == "moon") startDive()
    }

    fun startDive() {
        if (!diving) {
            diving = true
            diveTime = 0f
        }
    }

    companion object {
        const val POD_LAT = 1.6f
        const val POD_LON = 22.4f
        const val DIVE_SECONDS = 2.6f
    }
}

private class Mare(lat: Float, lon: Float, val radiusDeg: Float) {
    val center = latLonToUnit(lat, lon)
}

// Approximate positions and sizes of the near-side seas.
private val maria = listOf(
    Mare(8.5f, 31.4f, 13f),    // Tranquillitatis (Tranquility)
    Mare(28f, 17.5f, 10.5f),   // Serenitatis
    Mare(33f, -16f, 17f),      // Imbrium
    Mare(18f, -57f, 17f),      // Oceanus Procellarum
    Mare(-2f, -50f, 15f),      // Oceanus Procellarum (south)
    Mare(35f, -45f, 12f),      // Oceanus Procellarum (north)
    Mare(17f, 59f, 8.5f),      // Crisium
    Mare(-7.8f, 51.3f, 11f),   // Fecunditatis
    Mare(-21f, -17f, 10f),     // Nubium
    Mare(-15f, 35.5f, 5.5f),   // Nectaris
    Mare(-24.4f, -38.6f, 6f),  // Humorum
    Mare(56f, -20f, 7f),       // Frigoris
    Mare(56f, 5f, 6f),         // Frigoris
    Mare(55f, 30f, 5f),        // Frigoris
    Mare(-8f, -20f, 7f),       // Insularum / Cognitum
    Mare(13f, 3f, 5f),         // Vaporum
)

private class Crater(val center: Vec3, val radiusDeg: Float, val bright: Boolean)

private val craters: List<Crater> = buildList {
    add(Crater(latLonToUnit(-43.3f, -11.2f), 2.6f, true)) // Tycho
    add(Crater(latLonToUnit(9.6f, -20.1f), 2.4f, true))   // Copernicus
    add(Crater(latLonToUnit(23.7f, -47.4f), 1.6f, true))  // Aristarchus
    for (i in 0 until 90) {
        val z = Noise.random(3, i) * 2f - 1f
        val lon = Noise.random(5, i) * 360f - 180f
        val lat = (kotlin.math.asin(z.coerceIn(-1f, 1f)) / DEG)
        add(Crater(latLonToUnit(lat, lon), 0.8f + 3.2f * Noise.random(9, i) * Noise.random(11, i), false))
    }
}

private fun angularDistanceDeg(a: Vec3, b: Vec3) = acos((a dot b).coerceIn(-1f, 1f)) / DEG

private fun moonMesh(): Mesh = mesh {
    val highland = rgb(0xC9C4BA)
    val mare = rgb(0x6F6D6B)
    icosphere(
        center = Vec3.ZERO, radius = 1f, subdivisions = 4, color = highland,
        displace = { u ->
            var d = 1f
            for (c in craters) {
                val a = angularDistanceDeg(u, c.center)
                if (a < c.radiusDeg * 1.4f) {
                    val x = a / c.radiusDeg
                    d += if (x < 1f) -0.006f * (1f - x * x) else 0.003f * (1.4f - x) / 0.4f
                }
            }
            d + (Noise.fbm(u.x * 6f, u.y * 6f, u.z * 6f) - 0.5f) * 0.008f
        },
        colorAt = { u ->
            var seaness = 0f
            for (m in maria) {
                val a = angularDistanceDeg(u, m.center)
                val wobble = (Noise.fbm(u.x * 5f + 3f, u.y * 5f, u.z * 5f) - 0.5f) * m.radiusDeg * 0.5f
                seaness = maxOf(seaness, 1f - smoothstep((a + wobble - m.radiusDeg * 0.75f) / (m.radiusDeg * 0.5f)))
            }
            var c = mixColor(highland, mare, seaness * 0.95f)
            for (cr in craters) {
                val a = angularDistanceDeg(u, cr.center)
                if (cr.bright && a < cr.radiusDeg * 4f) c = mixColor(c, rgb(0xF2F0EA), 0.45f * (1f - a / (cr.radiusDeg * 4f)))
                else if (a < cr.radiusDeg) c = shade(c, 0.9f)
            }
            shade(c, 0.9f + 0.2f * Noise.fbm(u.x * 9f, u.y * 9f, u.z * 9f))
        },
    )
}
