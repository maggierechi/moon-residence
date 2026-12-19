package com.moonresidence.scenes

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.moonresidence.avatar.Avatar
import com.moonresidence.content.Exhibits
import com.moonresidence.engine.Camera
import com.moonresidence.engine.DEG
import com.moonresidence.engine.Node
import com.moonresidence.engine.OrbitRig
import com.moonresidence.engine.PI_F
import com.moonresidence.engine.Scene3D
import com.moonresidence.engine.Sprite
import com.moonresidence.engine.Vec3
import com.moonresidence.engine.angleDelta
import com.moonresidence.engine.ease
import com.moonresidence.engine.lerp
import com.moonresidence.engine.mesh
import com.moonresidence.engine.rgba
import com.moonresidence.models.Rover
import com.moonresidence.models.earthNode
import com.moonresidence.world.MoonWorld
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Outside on the Moon. Two modes in one continuous world:
 * - [Mode.Driving]: steer the rover from the pod to Tranquility Base.
 * - [Mode.Exploring]: parked at the site; orbit the camera and tap exhibits to learn about them.
 */
class SurfaceScene(startMode: Mode = Mode.Driving) : Scene3D {
    enum class Mode { Driving, Exploring }

    override val root = Node(name = "surface")
    override val camera = Camera().apply { fovY = 60f * DEG; near = 0.15f; far = 170f }

    // Early lunar morning sun, low in the east, as when Apollo 11 landed.
    override val sunDirection = Vec3(0.75f, 0.5f, 0.3f).normalized()
    override val ambient = 0.24f
    override val diffuse = 0.95f

    var mode by mutableStateOf(startMode)
        private set

    /** Metres to Tranquility Base, for the on-screen readout. */
    var distanceLeft by mutableIntStateOf(0)
        private set

    /** Direction to the site relative to where the rover points (radians, 0 = straight ahead). */
    var bearing by mutableStateOf(0f)
        private set
    var speedKmh by mutableIntStateOf(0)
        private set
    var arrived by mutableStateOf(false)
        private set
    var autopilot by mutableStateOf(false)
    var openExhibit by mutableStateOf<String?>(null)
    var visited by mutableStateOf(setOf<String>())
        private set

    /** Joystick input in -1..1; x = steer right, y = forward. */
    var steerInput = 0f
    var throttleInput = 0f

    private val rover = Rover()
    private val avatar = Avatar()
    private val earth = earthNode(7.5f)
    private val earthDir = Vec3(0.02f, 0.38f, -0.92f).normalized()

    // Rover state.
    private var x = 0f
    private var z = 0f
    private var y = 0f
    private var vy = 0f
    private var heading = 0f
    private var speed = 0f
    private var pitch = 0f
    private var roll = 0f
    private var lastGround = 0f
    private var airborne = false

    // Chase camera.
    private var camYawOffset = 0f
    private var camDistance = 8f
    private var camEye = Vec3.ZERO

    private val rig = OrbitRig(
        target = MoonWorld.SITE + Vec3(0f, 1.4f, 0f), yaw = 0f, pitch = 22f * DEG, distance = 22f,
        minPitch = 6f * DEG, maxPitch = 80f * DEG, minDistance = 7f, maxDistance = 40f,
    )

    private class Dust(var p: Vec3, var v: Vec3, var life: Float, val sprite: Sprite)
    private val dust = ArrayList<Dust>()
    private val rnd = Random(4)
    private val beacon = Sprite(MoonWorld.SITE + Vec3(0f, 30f, 0f), 1.2f, rgba(0x7FE7FF, 0.9f))
    private val exhibitMarkers = MoonWorld.exhibitPoints.mapValues { (_, p) ->
        Sprite(MoonWorld.siteToWorld(p) + Vec3(0f, 0.7f, 0f), 0.12f, rgba(0x7FE7FF, 0.95f))
    }
    private val beaconColumn = Node(mesh(emissive = true) {
        cylinder(Vec3(0f, 0f, 0f), 0.5f, 0.5f, 30f, 10, rgba(0x7FE7FF, 0.22f), capTop = false, capBottom = false)
    }, "beacon").apply { position = MoonWorld.SITE }
    private val spriteList = ArrayList<Sprite>()
    override val sprites: List<Sprite> get() = spriteList

    private var time = 0f
    private var hudTimer = 0f
    private val visitorSpot: Vec3
    private val overviewTarget: Vec3
    private var avatarTarget: Vec3? = null

    init {
        root.add(MoonWorld.terrain(Vec3(-25f, 0f, -80f), 170f)).depthBias = -1.5f
        root.add(MoonWorld.rocksNode(Vec3(-25f, 0f, -80f), 200f))
        root.add(MoonWorld.podNode())
        root.add(MoonWorld.apolloSite(pickable = true))
        root.add(earth)
        // A soft light column marking the landing site from far away.
        root.add(beaconColumn)

        root.add(rover.node)
        rover.body.add(avatar.node)
        avatar.node.position = rover.driverSeat
        avatar.helmetOn = true
        avatar.sit(true)

        // Start beside the pod, on the side facing the site.
        val start = Vec3(9f, 0f, -5f)
        x = start.x; z = start.z
        heading = atan2(MoonWorld.SITE.x - x, MoonWorld.SITE.z - z) + 0.35f
        y = MoonWorld.height(x, z)
        lastGround = y

        // Where the girl stands to look at the exhibits: just outside the rope, on the arrival side.
        visitorSpot = MoonWorld.siteToWorld(Vec3(2.5f, 0f, MoonWorld.BARRIER_RADIUS + 1.3f))
        overviewTarget = lerp(MoonWorld.SITE, visitorSpot, 0.3f) + Vec3(0f, 1.4f, 0f)

        if (startMode == Mode.Exploring) {
            val park = MoonWorld.siteToWorld(Vec3(7f, 0f, 19f))
            x = park.x; z = park.z
            heading = atan2(MoonWorld.SITE.x - x, MoonWorld.SITE.z - z)
            y = MoonWorld.height(x, z)
            arrived = true
            beginExploring(instant = true)
        }
        placeRover()
        updateHud()
        camEye = chaseEye()
        camera.eye = camEye
        camera.target = Vec3(x, y + 1.2f, z)
        if (mode == Mode.Exploring) rig.apply(camera)
    }

    override fun update(dt: Float) {
        time += dt
        when (mode) {
            Mode.Driving -> drive(dt)
            Mode.Exploring -> explore(dt)
        }
        updateDust(dt)
        earth.position = camera.eye + earthDir * 150f
        earth.rotY += dt * 0.02f

        spriteList.clear()
        for (d in dust) spriteList.add(d.sprite)
        if (mode == Mode.Driving && !arrived) {
            beacon.size = 1.0f + 0.4f * sin(time * 3f)
            spriteList.add(beacon)
        }
        if (mode == Mode.Exploring) {
            val pulse = 0.11f + 0.04f * sin(time * 4f)
            for ((id, s) in exhibitMarkers) if (id !in visited) spriteList.add(s.also { it.size = pulse })
        }
    }

    private fun drive(dt: Float) {
        var steer = steerInput
        var throttle = throttleInput
        if (autopilot && !arrived) {
            val want = atan2(MoonWorld.SITE.x - x, MoonWorld.SITE.z - z)
            steer = (-angleDelta(heading, want) * 2f).coerceIn(-1f, 1f)
            // Swerve around rocks in the way.
            val fx = sin(heading); val fz = cos(heading)
            for (r in MoonWorld.rocks) {
                val rx = r.x - x; val rz = r.z - z
                val ahead = rx * fx + rz * fz
                val side = -rx * fz + rz * fx // > 0: rock is on the right
                if (ahead > 0f && ahead < 12f && abs(side) < r.size + 2.2f) {
                    steer -= (if (side > 0f) 1f else -1f) * (1.4f - ahead / 12f)
                }
            }
            steer = steer.coerceIn(-1f, 1f)
            throttle = if (distanceToSite() > 24f) 0.85f else 0f
        }

        // Throttle, rolling resistance and top speed (the real Apollo rover did about 13 km/h; ours is a bit quicker).
        if (!airborne) {
            speed += throttle * 4.5f * dt
            if (abs(throttle) < 0.05f) speed *= (1f - 1.6f * dt)
        }
        speed = speed.coerceIn(-3f, 7.5f)
        val turn = steer * 1.25f * (speed / 3f).coerceIn(-1f, 1f)
        heading -= turn * dt
        rover.steer(-steer * 0.45f)

        var nx = x + sin(heading) * speed * dt
        var nz = z + cos(heading) * speed * dt

        // Bump off rocks, the pod and the museum rope.
        for (r in MoonWorld.rocks) {
            val minD = r.size * 0.9f + 1.1f
            val dx = nx - r.x; val dz = nz - r.z
            val d = sqrt(dx * dx + dz * dz)
            if (d < minD && d > 1e-3f) {
                nx = r.x + dx / d * minD; nz = r.z + dz / d * minD
                speed *= 0.4f
                vy = max(vy, 0.8f)
            }
        }
        for ((c, minD) in listOf(MoonWorld.POD to 6.2f, MoonWorld.SITE to MoonWorld.BARRIER_RADIUS + 1.6f)) {
            val dx = nx - c.x; val dz = nz - c.z
            val d = sqrt(dx * dx + dz * dz)
            if (d < minD && d > 1e-3f) {
                nx = c.x + dx / d * minD; nz = c.z + dz / d * minD
                speed *= 0.5f
            }
        }
        nx = nx.coerceIn(MoonWorld.MIN_X + 6f, MoonWorld.MAX_X - 6f)
        nz = nz.coerceIn(MoonWorld.MIN_Z + 6f, MoonWorld.MAX_Z - 6f)
        val moved = sqrt((nx - x) * (nx - x) + (nz - z) * (nz - z))
        rover.spinWheels(if (speed >= 0) moved else -moved)
        x = nx; z = nz

        // Low gravity: going over a bump launches the rover into a slow, floaty hop.
        val ground = MoonWorld.height(x, z)
        if (y > ground + 0.02f) {
            vy -= 1.62f * 1.6f * dt
            y += vy * dt
            airborne = true
        }
        if (y <= ground) {
            val climb = ((ground - lastGround) / max(dt, 1e-3f)).coerceIn(0f, 4f)
            if (airborne && vy < -1.5f) kickDust(8)
            y = ground
            vy = climb
            airborne = false
        }
        lastGround = ground

        if (abs(speed) > 1.5f && !airborne && rnd.nextFloat() < abs(speed) * dt * 3f) kickDust(1)

        placeRover(dt)
        avatar.animate(dt, 0f)
        updateHud(dt)
        if (!arrived && distanceToSite() < MoonWorld.BARRIER_RADIUS + 9f) {
            arrived = true
            autopilot = false
            beaconColumn.visible = false
        }

        // Chase camera, behind and above the rover.
        val desired = chaseEye()
        camEye = lerp(camEye, desired, ease(3.5f, dt))
        val minY = MoonWorld.height(camEye.x, camEye.z) + 1.2f
        if (camEye.y < minY) camEye = Vec3(camEye.x, minY, camEye.z)
        camera.eye = camEye
        val fwd = Vec3(sin(heading), 0f, cos(heading))
        camera.target = lerp(camera.target, Vec3(x, y + 1.1f, z) + fwd * 2.5f, ease(8f, dt))
        camYawOffset *= (1f - (if (abs(speed) > 0.5f) 0.8f else 0f) * dt)
    }

    private fun chaseEye(): Vec3 {
        val a = heading + PI_F + camYawOffset
        return Vec3(x + sin(a) * camDistance, y + 3.1f + camDistance * 0.12f, z + cos(a) * camDistance)
    }

    private fun placeRover(dt: Float = 1f) {
        rover.node.position = Vec3(x, y, z)
        rover.node.rotY = heading
        if (!airborne) {
            val fx = sin(heading); val fz = cos(heading)
            val hf = MoonWorld.height(x + fx * 1.1f, z + fz * 1.1f)
            val hb = MoonWorld.height(x - fx * 1.1f, z - fz * 1.1f)
            val hl = MoonWorld.height(x + fz * 0.8f, z - fx * 0.8f)
            val hr = MoonWorld.height(x - fz * 0.8f, z + fx * 0.8f)
            val k = ease(10f, dt)
            pitch = lerp(pitch, atan2(hb - hf, 2.2f), k)
            roll = lerp(roll, atan2(hl - hr, 1.6f), k)
        }
        rover.body.rotX = pitch
        rover.body.rotZ = roll
    }

    private fun distanceToSite(): Float {
        val dx = MoonWorld.SITE.x - x; val dz = MoonWorld.SITE.z - z
        return sqrt(dx * dx + dz * dz)
    }

    private fun updateHud(dt: Float = 1f) {
        hudTimer += dt
        if (hudTimer < 0.1f) return
        hudTimer = 0f
        distanceLeft = max(0f, distanceToSite() - MoonWorld.BARRIER_RADIUS).toInt()
        bearing = angleDelta(heading, atan2(MoonWorld.SITE.x - x, MoonWorld.SITE.z - z))
        speedKmh = (abs(speed) * 3.6f).toInt()
    }

    private fun kickDust(count: Int) {
        val back = Vec3(-sin(heading), 0f, -cos(heading))
        repeat(count) {
            if (dust.size > 70) dust.removeAt(0)
            val side = Vec3(cos(heading), 0f, -sin(heading)) * ((rnd.nextFloat() - 0.5f) * 1.6f)
            val p = Vec3(x, y + 0.15f, z) + back * 1.0f + side
            val v = back * (1f + rnd.nextFloat() * 1.5f) + Vec3(0f, 1.2f + rnd.nextFloat() * 1.5f, 0f) + side * 0.5f
            dust.add(Dust(p, v, 1f, Sprite(p, 0.08f + rnd.nextFloat() * 0.06f, rgba(0xC9C3B5, 0.8f))))
        }
    }

    private fun updateDust(dt: Float) {
        val it = dust.iterator()
        while (it.hasNext()) {
            val d = it.next()
            d.life -= dt / 1.8f
            d.v = d.v + Vec3(0f, -1.62f * dt, 0f)
            d.p = d.p + d.v * dt
            val g = MoonWorld.height(d.p.x, d.p.z)
            if (d.p.y < g) {
                d.p = Vec3(d.p.x, g, d.p.z); d.v = Vec3.ZERO
            }
            d.sprite.position = d.p
            d.sprite.color = rgba(0xC9C3B5, 0.75f * d.life.coerceIn(0f, 1f))
            if (d.life <= 0f) it.remove()
        }
    }

    /** Parks the rover and lets the girl climb out to look around. */
    fun parkAndExplore() {
        if (mode == Mode.Exploring) return
        beginExploring(instant = false)
    }

    private fun beginExploring(instant: Boolean) {
        mode = Mode.Exploring
        beaconColumn.visible = false
        speed = 0f
        autopilot = false
        // Out of the seat and onto the ground next to the rover.
        val side = Vec3(cos(heading), 0f, -sin(heading))
        val out = Vec3(x, 0f, z) + side * 1.4f
        rover.body.remove(avatar.node)
        root.add(avatar.node)
        avatar.sit(false)
        avatar.node.position = Vec3(out.x, MoonWorld.height(out.x, out.z), out.z)
        avatarTarget = visitorSpot
        if (instant) {
            avatar.node.position = visitorSpot
            avatarTarget = null
        }
        avatar.heading = atan2(MoonWorld.SITE.x - visitorSpot.x, MoonWorld.SITE.z - visitorSpot.z)

        // Orbit the site, starting from behind the visitor.
        val fromSite = visitorSpot - MoonWorld.SITE
        rig.wantedYaw = atan2(fromSite.x, fromSite.z) + 0.12f
        rig.wantedPitch = 27f * DEG
        rig.wantedDistance = OVERVIEW_DISTANCE
        rig.wantedTarget = overviewTarget
        if (instant) {
            rig.snap()
        } else {
            // Start the orbit from where the chase camera is, then glide over.
            val off = camera.eye - rig.wantedTarget
            rig.target = camera.target
            rig.yaw = atan2(off.x, off.z)
            rig.distance = off.length().coerceIn(rig.minDistance, rig.maxDistance)
            rig.pitch = kotlin.math.asin((off.y / off.length()).coerceIn(-1f, 1f)).coerceIn(rig.minPitch, rig.maxPitch)
            rig.smoothing = 1.6f
        }
    }

    private fun explore(dt: Float) {
        if (time > 0f) rig.smoothing = lerp(rig.smoothing, 6f, ease(0.5f, dt))
        rig.update(dt, camera)
        val t = avatarTarget
        if (t != null) {
            val ground = Vec3(t.x, 0f, t.z)
            if (avatar.walkToward(ground, 1.3f, dt)) avatarTarget = null
            val p = avatar.node.position
            avatar.node.position = Vec3(p.x, MoonWorld.height(p.x, p.z), p.z)
        } else {
            avatar.face(MoonWorld.SITE, dt)
            avatar.animate(dt, 0f)
        }
    }

    override fun onDrag(dx: Float, dy: Float) {
        when (mode) {
            Mode.Driving -> camYawOffset -= dx * 0.006f
            Mode.Exploring -> rig.drag(dx, dy)
        }
    }

    override fun onPinch(zoom: Float) {
        when (mode) {
            Mode.Driving -> camDistance = (camDistance / zoom).coerceIn(5f, 16f)
            Mode.Exploring -> rig.pinch(zoom)
        }
    }

    override fun onTap(pickId: String?) {
        if (mode != Mode.Exploring || pickId == null) return
        if (Exhibits.byId(pickId) != null) openExhibitCard(pickId)
    }

    fun openExhibitCard(id: String) {
        openExhibit = id
        visited = visited + id
        // Glide the camera toward what was tapped.
        val p = MoonWorld.siteToWorld(MoonWorld.exhibitPoints[id] ?: return)
        rig.wantedTarget = lerp(MoonWorld.SITE + Vec3(0f, 1.4f, 0f), p, 0.6f)
        rig.wantedDistance = if (id == MoonWorld.Exhibit.EAGLE || id == MoonWorld.Exhibit.SIGN) 14f else 8f
    }

    fun closeExhibit() {
        openExhibit = null
        rig.wantedTarget = overviewTarget
        rig.wantedDistance = OVERVIEW_DISTANCE
    }

    val exhibitCount get() = MoonWorld.exhibitPoints.size

    private companion object {
        const val OVERVIEW_DISTANCE = 22f
    }
}
