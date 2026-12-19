package com.moonresidence.engine

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

const val PI_F = PI.toFloat()
const val DEG = PI_F / 180f

data class Vec3(val x: Float, val y: Float, val z: Float) {
    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(s: Float) = Vec3(x * s, y * s, z * s)
    operator fun div(s: Float) = Vec3(x / s, y / s, z / s)
    operator fun unaryMinus() = Vec3(-x, -y, -z)
    infix fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    infix fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun length() = sqrt(x * x + y * y + z * z)
    fun normalized(): Vec3 {
        val l = length()
        return if (l < 1e-8f) this else this / l
    }

    companion object {
        val ZERO = Vec3(0f, 0f, 0f)
        val UP = Vec3(0f, 1f, 0f)
    }
}

fun vec(x: Float, y: Float, z: Float) = Vec3(x, y, z)
fun vec(x: Double, y: Double, z: Double) = Vec3(x.toFloat(), y.toFloat(), z.toFloat())

fun lerp(a: Float, b: Float, t: Float) = a + (b - a) * t
fun lerp(a: Vec3, b: Vec3, t: Float) = Vec3(lerp(a.x, b.x, t), lerp(a.y, b.y, t), lerp(a.z, b.z, t))
fun smoothstep(t: Float): Float {
    val c = t.coerceIn(0f, 1f)
    return c * c * (3f - 2f * c)
}

/** Shortest signed difference between two angles in radians, in [-PI, PI]. */
fun angleDelta(from: Float, to: Float): Float {
    var d = (to - from) % (2f * PI_F)
    if (d > PI_F) d -= 2f * PI_F
    if (d < -PI_F) d += 2f * PI_F
    return d
}

/** Exponential smoothing factor for frame-rate independent easing. */
fun ease(rate: Float, dt: Float): Float = 1f - kotlin.math.exp(-rate * dt)

/** Point on a unit sphere from latitude/longitude in degrees (east = +x, north = +y, lon 0 = +z). */
fun latLonToUnit(latDeg: Float, lonDeg: Float): Vec3 {
    val lat = latDeg * DEG
    val lon = lonDeg * DEG
    return Vec3(cos(lat) * sin(lon), sin(lat), cos(lat) * cos(lon))
}

/** 4x4 matrix, column-major (m[col * 4 + row]). */
class Mat4(val m: FloatArray = FloatArray(16)) {

    operator fun times(o: Mat4): Mat4 {
        val r = FloatArray(16)
        val a = m
        val b = o.m
        for (c in 0 until 4) {
            for (row in 0 until 4) {
                r[c * 4 + row] = a[row] * b[c * 4] + a[4 + row] * b[c * 4 + 1] +
                    a[8 + row] * b[c * 4 + 2] + a[12 + row] * b[c * 4 + 3]
            }
        }
        return Mat4(r)
    }

    fun transformPoint(p: Vec3): Vec3 = Vec3(
        m[0] * p.x + m[4] * p.y + m[8] * p.z + m[12],
        m[1] * p.x + m[5] * p.y + m[9] * p.z + m[13],
        m[2] * p.x + m[6] * p.y + m[10] * p.z + m[14],
    )

    fun transformDir(d: Vec3): Vec3 = Vec3(
        m[0] * d.x + m[4] * d.y + m[8] * d.z,
        m[1] * d.x + m[5] * d.y + m[9] * d.z,
        m[2] * d.x + m[6] * d.y + m[10] * d.z,
    )

    /** Largest axis scale of the upper 3x3 part. */
    fun maxScale(): Float {
        val sx = sqrt(m[0] * m[0] + m[1] * m[1] + m[2] * m[2])
        val sy = sqrt(m[4] * m[4] + m[5] * m[5] + m[6] * m[6])
        val sz = sqrt(m[8] * m[8] + m[9] * m[9] + m[10] * m[10])
        return maxOf(sx, sy, sz)
    }

    companion object {
        fun identity() = Mat4(floatArrayOf(1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 0f, 1f))

        fun translation(x: Float, y: Float, z: Float) = identity().also {
            it.m[12] = x; it.m[13] = y; it.m[14] = z
        }

        fun translation(v: Vec3) = translation(v.x, v.y, v.z)

        fun scale(x: Float, y: Float = x, z: Float = x) = identity().also {
            it.m[0] = x; it.m[5] = y; it.m[10] = z
        }

        fun rotationX(a: Float): Mat4 {
            val c = cos(a); val s = sin(a)
            return identity().also { it.m[5] = c; it.m[6] = s; it.m[9] = -s; it.m[10] = c }
        }

        fun rotationY(a: Float): Mat4 {
            val c = cos(a); val s = sin(a)
            return identity().also { it.m[0] = c; it.m[2] = -s; it.m[8] = s; it.m[10] = c }
        }

        fun rotationZ(a: Float): Mat4 {
            val c = cos(a); val s = sin(a)
            return identity().also { it.m[0] = c; it.m[1] = s; it.m[4] = -s; it.m[5] = c }
        }

        /** View matrix: the camera sits at [eye] looking at [target]; view space looks down -Z. */
        fun lookAt(eye: Vec3, target: Vec3, up: Vec3 = Vec3.UP): Mat4 {
            val f = (target - eye).normalized()
            var s = (f cross up)
            if (s.length() < 1e-5f) s = f cross Vec3(0f, 0f, 1f)
            s = s.normalized()
            val u = s cross f
            return Mat4(
                floatArrayOf(
                    s.x, u.x, -f.x, 0f,
                    s.y, u.y, -f.y, 0f,
                    s.z, u.z, -f.z, 0f,
                    -(s dot eye), -(u dot eye), (f dot eye), 1f,
                )
            )
        }
    }
}

/** Focal length in pixels for a vertical field of view. */
fun focalLength(fovYRadians: Float, viewportHeight: Float) = (viewportHeight / 2f) / tan(fovYRadians / 2f)
