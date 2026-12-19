package com.moonresidence.engine

import kotlin.math.floor

/** Deterministic value noise, for natural-looking variation in colours and terrain. */
object Noise {
    private fun hash(x: Int, y: Int, z: Int): Float {
        var h = x * 374761393 + y * 668265263 + z * 1274126177
        h = (h xor (h ushr 13)) * 1274126177
        h = h xor (h ushr 16)
        return (h and 0xFFFFFF) / 16777215f
    }

    fun value(x: Float, y: Float, z: Float): Float {
        val xi = floor(x).toInt(); val yi = floor(y).toInt(); val zi = floor(z).toInt()
        val xf = x - xi; val yf = y - yi; val zf = z - zi
        val u = xf * xf * (3 - 2 * xf); val v = yf * yf * (3 - 2 * yf); val w = zf * zf * (3 - 2 * zf)
        fun h(dx: Int, dy: Int, dz: Int) = hash(xi + dx, yi + dy, zi + dz)
        val x00 = lerp(h(0, 0, 0), h(1, 0, 0), u)
        val x10 = lerp(h(0, 1, 0), h(1, 1, 0), u)
        val x01 = lerp(h(0, 0, 1), h(1, 0, 1), u)
        val x11 = lerp(h(0, 1, 1), h(1, 1, 1), u)
        return lerp(lerp(x00, x10, v), lerp(x01, x11, v), w)
    }

    /** Fractal noise in roughly 0..1. */
    fun fbm(x: Float, y: Float, z: Float, octaves: Int = 4): Float {
        var sum = 0f; var amp = 0.5f; var freq = 1f; var norm = 0f
        repeat(octaves) {
            sum += value(x * freq, y * freq, z * freq) * amp
            norm += amp
            amp *= 0.5f
            freq *= 2.03f
        }
        return sum / norm
    }

    fun random(seed: Int, i: Int): Float = hash(seed, i, 911)
}
