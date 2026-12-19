package com.moonresidence.engine

import kotlin.math.cos
import kotlin.math.sin

class Camera {
    var eye = Vec3(0f, 2f, 6f)
    var target = Vec3.ZERO
    var up = Vec3.UP
    var fovY = 55f * DEG
    var near = 0.08f
    var far = 450f

    fun viewMatrix() = Mat4.lookAt(eye, target, up)
}

/**
 * Orbit camera: looks at [target] from [distance], at [yaw] around the vertical axis
 * and [pitch] above the horizon. Drag and pinch move the "wanted" values; the
 * actual values ease toward them so motion always feels smooth.
 */
class OrbitRig(
    var target: Vec3,
    var yaw: Float,
    var pitch: Float,
    var distance: Float,
    var minPitch: Float = 5f * DEG,
    var maxPitch: Float = 85f * DEG,
    var minDistance: Float = 2f,
    var maxDistance: Float = 20f,
) {
    var wantedTarget = target
    var wantedYaw = yaw
    var wantedPitch = pitch
    var wantedDistance = distance

    /** How quickly the camera catches up (per second). */
    var smoothing = 8f

    fun drag(dxPixels: Float, dyPixels: Float) {
        wantedYaw -= dxPixels * 0.008f
        wantedPitch = (wantedPitch + dyPixels * 0.006f).coerceIn(minPitch, maxPitch)
    }

    fun pinch(zoom: Float) {
        if (zoom <= 0f) return
        wantedDistance = (wantedDistance / zoom).coerceIn(minDistance, maxDistance)
    }

    fun snap() {
        target = wantedTarget; yaw = wantedYaw; pitch = wantedPitch; distance = wantedDistance
    }

    fun update(dt: Float, camera: Camera) {
        val k = ease(smoothing, dt)
        target = lerp(target, wantedTarget, k)
        yaw += angleDelta(yaw, wantedYaw) * k
        pitch = lerp(pitch, wantedPitch, k)
        distance = lerp(distance, wantedDistance, k)
        apply(camera)
    }

    fun apply(camera: Camera) {
        val offset = Vec3(cos(pitch) * sin(yaw), sin(pitch), cos(pitch) * cos(yaw)) * distance
        camera.eye = target + offset
        camera.target = target
    }
}
