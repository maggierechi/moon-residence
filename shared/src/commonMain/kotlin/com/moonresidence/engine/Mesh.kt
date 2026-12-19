package com.moonresidence.engine

import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Triangle soup: every triangle owns its three vertices.
 * [positions] and [normals] hold 9 floats per triangle; [colors] holds one ARGB value per vertex (3 per triangle).
 */
class Mesh(
    val positions: FloatArray,
    val normals: FloatArray,
    val colors: IntArray,
    /** Skip triangles facing away from the camera. Turn off for thin, open surfaces. */
    val cull: Boolean = true,
    /** Ignore lighting (lamps, screens, beacons, the sky). */
    val emissive: Boolean = false,
) {
    val triangleCount = colors.size / 3
    val boundsCenter: Vec3
    val boundsRadius: Float

    init {
        var minX = Float.MAX_VALUE; var minY = Float.MAX_VALUE; var minZ = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE; var maxY = -Float.MAX_VALUE; var maxZ = -Float.MAX_VALUE
        var i = 0
        while (i < positions.size) {
            val x = positions[i]; val y = positions[i + 1]; val z = positions[i + 2]
            if (x < minX) minX = x; if (x > maxX) maxX = x
            if (y < minY) minY = y; if (y > maxY) maxY = y
            if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
            i += 3
        }
        if (positions.isEmpty()) {
            boundsCenter = Vec3.ZERO; boundsRadius = 0f
        } else {
            boundsCenter = Vec3((minX + maxX) / 2f, (minY + maxY) / 2f, (minZ + maxZ) / 2f)
            var r2 = 0f
            i = 0
            while (i < positions.size) {
                val dx = positions[i] - boundsCenter.x
                val dy = positions[i + 1] - boundsCenter.y
                val dz = positions[i + 2] - boundsCenter.z
                r2 = max(r2, dx * dx + dy * dy + dz * dz)
                i += 3
            }
            boundsRadius = sqrt(r2)
        }
    }
}

/** Packs an opaque RGB colour like 0xRRGGBB into ARGB. */
fun rgb(hex: Int): Int = (0xFF shl 24) or (hex and 0xFFFFFF)

/** RGB colour with alpha in 0..1. */
fun rgba(hex: Int, alpha: Float): Int = ((alpha.coerceIn(0f, 1f) * 255f).toInt() shl 24) or (hex and 0xFFFFFF)

/** Scales an ARGB colour's RGB channels, keeping alpha. */
fun shade(color: Int, k: Float): Int {
    val a = (color ushr 24) and 0xFF
    val r = (((color shr 16) and 0xFF) * k).toInt().coerceIn(0, 255)
    val g = (((color shr 8) and 0xFF) * k).toInt().coerceIn(0, 255)
    val b = ((color and 0xFF) * k).toInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

fun mixColor(c1: Int, c2: Int, t: Float): Int {
    val k = t.coerceIn(0f, 1f)
    fun ch(s: Int) = ((((c1 shr s) and 0xFF) * (1 - k)) + (((c2 shr s) and 0xFF) * k)).toInt().coerceIn(0, 255)
    return (ch(24) shl 24) or (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
}

/**
 * Builds meshes from simple shapes. Every face takes an "outward" direction and
 * the builder fixes the winding to match, so shapes are never accidentally inside out.
 */
class MeshBuilder {
    private var pos = FloatArray(1024)
    private var nor = FloatArray(1024)
    private var col = IntArray(384)
    private var count = 0
    private var xf = Mat4.identity()

    val triangleCount get() = count

    fun <T> transformed(m: Mat4, block: MeshBuilder.() -> T): T {
        val old = xf
        xf = old * m
        try {
            return block()
        } finally {
            xf = old
        }
    }

    fun <T> at(x: Float, y: Float, z: Float, rotY: Float = 0f, block: MeshBuilder.() -> T): T =
        transformed(Mat4.translation(x, y, z) * Mat4.rotationY(rotY), block)

    private fun ensure() {
        if ((count + 1) * 9 > pos.size) {
            pos = pos.copyOf(pos.size * 2)
            nor = nor.copyOf(nor.size * 2)
        }
        if ((count + 1) * 3 > col.size) col = col.copyOf(col.size * 2)
    }

    private fun put(i: Int, p: Vec3, n: Vec3) {
        val o = count * 9 + i * 3
        pos[o] = p.x; pos[o + 1] = p.y; pos[o + 2] = p.z
        nor[o] = n.x; nor[o + 1] = n.y; nor[o + 2] = n.z
    }

    /** Flat triangle. If [outward] is given, the winding is flipped as needed so the front faces that way. */
    fun tri(a: Vec3, b: Vec3, c: Vec3, color: Int, outward: Vec3? = null) {
        val ta = xf.transformPoint(a)
        var tb = xf.transformPoint(b)
        var tc = xf.transformPoint(c)
        var n = (tb - ta) cross (tc - ta)
        if (outward != null && (n dot xf.transformDir(outward)) < 0f) {
            val t = tb; tb = tc; tc = t
            n = -n
        }
        n = n.normalized()
        ensure()
        put(0, ta, n); put(1, tb, n); put(2, tc, n)
        col[count * 3] = color; col[count * 3 + 1] = color; col[count * 3 + 2] = color
        count++
    }

    /** Smooth-shaded triangle with per-vertex normals (normals also give the outward side). */
    fun triSmooth(a: Vec3, b: Vec3, c: Vec3, na: Vec3, nb: Vec3, nc: Vec3, color: Int, colorB: Int = color, colorC: Int = color) {
        var cb = colorB
        var cc = colorC
        val ta = xf.transformPoint(a)
        var tb = xf.transformPoint(b)
        var tc = xf.transformPoint(c)
        var tna = xf.transformDir(na).normalized()
        var tnb = xf.transformDir(nb).normalized()
        var tnc = xf.transformDir(nc).normalized()
        val face = (tb - ta) cross (tc - ta)
        if ((face dot (tna + tnb + tnc)) < 0f) {
            val t = tb; tb = tc; tc = t
            val tn = tnb; tnb = tnc; tnc = tn
            val tcol = cb; cb = cc; cc = tcol
        }
        ensure()
        put(0, ta, tna); put(1, tb, tnb); put(2, tc, tnc)
        col[count * 3] = color; col[count * 3 + 1] = cb; col[count * 3 + 2] = cc
        count++
    }

    fun quad(a: Vec3, b: Vec3, c: Vec3, d: Vec3, color: Int, outward: Vec3? = null) {
        tri(a, b, c, color, outward)
        tri(a, c, d, color, outward)
    }

    /** Axis-aligned box from its centre and full size. */
    fun box(center: Vec3, size: Vec3, color: Int, topColor: Int = color, inward: Boolean = false) {
        val hx = size.x / 2; val hy = size.y / 2; val hz = size.z / 2
        val (cx, cy, cz) = center
        val s = if (inward) -1f else 1f
        fun p(x: Float, y: Float, z: Float) = Vec3(cx + x, cy + y, cz + z)
        quad(p(-hx, hy, -hz), p(hx, hy, -hz), p(hx, hy, hz), p(-hx, hy, hz), topColor, Vec3(0f, s, 0f))
        quad(p(-hx, -hy, -hz), p(hx, -hy, -hz), p(hx, -hy, hz), p(-hx, -hy, hz), color, Vec3(0f, -s, 0f))
        quad(p(-hx, -hy, hz), p(hx, -hy, hz), p(hx, hy, hz), p(-hx, hy, hz), color, Vec3(0f, 0f, s))
        quad(p(-hx, -hy, -hz), p(hx, -hy, -hz), p(hx, hy, -hz), p(-hx, hy, -hz), color, Vec3(0f, 0f, -s))
        quad(p(hx, -hy, -hz), p(hx, hy, -hz), p(hx, hy, hz), p(hx, -hy, hz), color, Vec3(s, 0f, 0f))
        quad(p(-hx, -hy, -hz), p(-hx, hy, -hz), p(-hx, hy, hz), p(-hx, -hy, hz), color, Vec3(-s, 0f, 0f))
    }

    /** Box spanning two corners. */
    fun boxFrom(min: Vec3, max: Vec3, color: Int, topColor: Int = color) =
        box((min + max) / 2f, max - min, color, topColor)

    /**
     * Cylinder or truncated cone standing on [base] along +Y.
     * [smooth] gives rounded shading on the sides.
     */
    fun cylinder(
        base: Vec3, radiusBottom: Float, radiusTop: Float, height: Float, segments: Int, color: Int,
        capTop: Boolean = true, capBottom: Boolean = true, topColor: Int = color,
        smooth: Boolean = true, inward: Boolean = false,
    ) {
        val s = if (inward) -1f else 1f
        val slope = (radiusBottom - radiusTop) / height
        for (i in 0 until segments) {
            val a0 = i * 2f * PI_F / segments
            val a1 = (i + 1) * 2f * PI_F / segments
            val d0 = Vec3(sin(a0), 0f, cos(a0))
            val d1 = Vec3(sin(a1), 0f, cos(a1))
            val b0 = base + d0 * radiusBottom
            val b1 = base + d1 * radiusBottom
            val t0 = base + d0 * radiusTop + Vec3(0f, height, 0f)
            val t1 = base + d1 * radiusTop + Vec3(0f, height, 0f)
            if (smooth) {
                val n0 = (d0 + Vec3(0f, slope, 0f)).normalized() * s
                val n1 = (d1 + Vec3(0f, slope, 0f)).normalized() * s
                if (radiusBottom > 0f) triSmooth(b0, b1, t1, n0, n1, n1, color)
                if (radiusTop > 0f) triSmooth(b0, t1, t0, n0, n1, n0, color)
                if (radiusTop == 0f) triSmooth(b0, b1, t0, n0, n1, (n0 + n1).normalized(), color)
            } else {
                val out = (d0 + d1).normalized() * s
                if (radiusBottom > 0f) tri(b0, b1, t1, color, out)
                if (radiusTop > 0f) tri(b0, t1, t0, color, out)
                if (radiusTop == 0f) tri(b0, b1, t0, color, out)
            }
            if (capTop && radiusTop > 0f) tri(base + Vec3(0f, height, 0f), t0, t1, topColor, Vec3(0f, s, 0f))
            if (capBottom && radiusBottom > 0f) tri(base, b0, b1, color, Vec3(0f, -s, 0f))
        }
    }

    /** Cylinder between two arbitrary points (for limbs, poles, struts). */
    fun rod(from: Vec3, to: Vec3, radius: Float, segments: Int, color: Int, radiusTo: Float = radius) {
        val dir = to - from
        val len = dir.length()
        if (len < 1e-5f) return
        val d = dir / len
        // Rotation taking +Y onto d.
        val axis = Vec3.UP cross d
        val m = if (axis.length() < 1e-5f) {
            if (d.y > 0) Mat4.identity() else Mat4.rotationX(PI_F)
        } else {
            rotationAxis(axis.normalized(), kotlin.math.acos(d.y.coerceIn(-1f, 1f)))
        }
        transformed(Mat4.translation(from) * m) {
            cylinder(Vec3.ZERO, radius, radiusTo, len, segments, color)
        }
    }

    /** UV sphere (or a band of it, between latitudes in degrees). */
    fun sphere(
        center: Vec3, radius: Float, rings: Int, segments: Int, color: Int,
        latFrom: Float = -90f, latTo: Float = 90f, scale: Vec3 = Vec3(1f, 1f, 1f),
        smooth: Boolean = true, inward: Boolean = false, colorAt: ((Vec3) -> Int)? = null,
    ) {
        val s = if (inward) -1f else 1f
        fun unit(lat: Float, lon: Float) = Vec3(cos(lat) * sin(lon), sin(lat), cos(lat) * cos(lon))
        fun point(u: Vec3) = center + Vec3(u.x * radius * scale.x, u.y * radius * scale.y, u.z * radius * scale.z)
        fun normal(u: Vec3) = Vec3(u.x / scale.x, u.y / scale.y, u.z / scale.z).normalized() * s
        for (r in 0 until rings) {
            val la0 = (latFrom + (latTo - latFrom) * r / rings) * DEG
            val la1 = (latFrom + (latTo - latFrom) * (r + 1) / rings) * DEG
            for (i in 0 until segments) {
                val lo0 = i * 2f * PI_F / segments
                val lo1 = (i + 1) * 2f * PI_F / segments
                val u00 = unit(la0, lo0); val u01 = unit(la0, lo1)
                val u10 = unit(la1, lo0); val u11 = unit(la1, lo1)
                val c = colorAt?.invoke((u00 + u11).normalized()) ?: color
                if (smooth) {
                    if (la0 > -PI_F / 2 + 1e-4f) triSmooth(point(u00), point(u01), point(u11), normal(u00), normal(u01), normal(u11), c)
                    if (la1 < PI_F / 2 - 1e-4f) triSmooth(point(u00), point(u11), point(u10), normal(u00), normal(u11), normal(u10), c)
                    if (la0 <= -PI_F / 2 + 1e-4f) triSmooth(point(u00), point(u11), point(u10), normal(u00), normal(u11), normal(u10), c)
                } else {
                    val out = normal((u00 + u11).normalized())
                    if (la0 > -PI_F / 2 + 1e-4f) tri(point(u00), point(u01), point(u11), c, out)
                    if (la1 < PI_F / 2 - 1e-4f || la0 <= -PI_F / 2 + 1e-4f) tri(point(u00), point(u11), point(u10), c, out)
                }
            }
        }
    }

    /**
     * Icosphere: evenly sized triangles, good for planets and rocks.
     * [displace] can push vertices in or out (unit direction -> radius multiplier).
     */
    fun icosphere(
        center: Vec3, radius: Float, subdivisions: Int, color: Int,
        smooth: Boolean = true,
        displace: ((Vec3) -> Float)? = null,
        colorAt: ((Vec3) -> Int)? = null,
    ) {
        val t = (1f + sqrt(5f)) / 2f
        var verts = listOf(
            Vec3(-1f, t, 0f), Vec3(1f, t, 0f), Vec3(-1f, -t, 0f), Vec3(1f, -t, 0f),
            Vec3(0f, -1f, t), Vec3(0f, 1f, t), Vec3(0f, -1f, -t), Vec3(0f, 1f, -t),
            Vec3(t, 0f, -1f), Vec3(t, 0f, 1f), Vec3(-t, 0f, -1f), Vec3(-t, 0f, 1f),
        ).map { it.normalized() }
        var faces = listOf(
            intArrayOf(0, 11, 5), intArrayOf(0, 5, 1), intArrayOf(0, 1, 7), intArrayOf(0, 7, 10), intArrayOf(0, 10, 11),
            intArrayOf(1, 5, 9), intArrayOf(5, 11, 4), intArrayOf(11, 10, 2), intArrayOf(10, 7, 6), intArrayOf(7, 1, 8),
            intArrayOf(3, 9, 4), intArrayOf(3, 4, 2), intArrayOf(3, 2, 6), intArrayOf(3, 6, 8), intArrayOf(3, 8, 9),
            intArrayOf(4, 9, 5), intArrayOf(2, 4, 11), intArrayOf(6, 2, 10), intArrayOf(8, 6, 7), intArrayOf(9, 8, 1),
        )
        repeat(subdivisions) {
            val vs = verts.toMutableList()
            val cache = HashMap<Long, Int>()
            fun mid(a: Int, b: Int): Int {
                val key = if (a < b) (a.toLong() shl 32) or b.toLong() else (b.toLong() shl 32) or a.toLong()
                return cache.getOrPut(key) {
                    vs.add(((vs[a] + vs[b]) / 2f).normalized())
                    vs.size - 1
                }
            }
            val nf = ArrayList<IntArray>(faces.size * 4)
            for (f in faces) {
                val ab = mid(f[0], f[1]); val bc = mid(f[1], f[2]); val ca = mid(f[2], f[0])
                nf.add(intArrayOf(f[0], ab, ca)); nf.add(intArrayOf(f[1], bc, ab))
                nf.add(intArrayOf(f[2], ca, bc)); nf.add(intArrayOf(ab, bc, ca))
            }
            verts = vs
            faces = nf
        }
        val scaled = verts.map { u -> u * (radius * (displace?.invoke(u) ?: 1f)) }
        // Vertex normals: average of adjacent face normals (handles displacement).
        val vn = Array(verts.size) { Vec3.ZERO }
        if (smooth) {
            for (f in faces) {
                val n = (scaled[f[1]] - scaled[f[0]]) cross (scaled[f[2]] - scaled[f[0]])
                val fixed = if ((n dot verts[f[0]]) < 0) -n else n
                for (i in f) vn[i] = vn[i] + fixed
            }
        }
        // Smooth meshes get one colour per vertex (blended across triangles); flat ones one per face.
        val vcol = if (smooth && colorAt != null) IntArray(verts.size) { colorAt(verts[it]) } else null
        for (f in faces) {
            val c = colorAt?.invoke(((verts[f[0]] + verts[f[1]] + verts[f[2]]) / 3f).normalized()) ?: color
            val a = center + scaled[f[0]]; val b = center + scaled[f[1]]; val cc = center + scaled[f[2]]
            if (smooth) {
                if (vcol != null) {
                    triSmooth(a, b, cc, vn[f[0]].normalized(), vn[f[1]].normalized(), vn[f[2]].normalized(), vcol[f[0]], vcol[f[1]], vcol[f[2]])
                } else {
                    triSmooth(a, b, cc, vn[f[0]].normalized(), vn[f[1]].normalized(), vn[f[2]].normalized(), c)
                }
            } else {
                tri(a, b, cc, c, (verts[f[0]] + verts[f[1]] + verts[f[2]]))
            }
        }
    }

    /** Flat disc facing up (or down), split into rings so depth sorting stays stable. */
    fun disc(center: Vec3, radius: Float, segments: Int, color: Int, rings: Int = 1, facingUp: Boolean = true, colorAt: ((Float, Float) -> Int)? = null) {
        val up = Vec3(0f, if (facingUp) 1f else -1f, 0f)
        for (r in 0 until rings) {
            val r0 = radius * r / rings
            val r1 = radius * (r + 1) / rings
            for (i in 0 until segments) {
                val a0 = i * 2f * PI_F / segments
                val a1 = (i + 1) * 2f * PI_F / segments
                val p00 = center + Vec3(sin(a0) * r0, 0f, cos(a0) * r0)
                val p01 = center + Vec3(sin(a1) * r0, 0f, cos(a1) * r0)
                val p10 = center + Vec3(sin(a0) * r1, 0f, cos(a0) * r1)
                val p11 = center + Vec3(sin(a1) * r1, 0f, cos(a1) * r1)
                val c = colorAt?.invoke((r0 + r1) / 2f, (a0 + a1) / 2f) ?: color
                if (r == 0) tri(center, p10, p11, c, up) else quad(p00, p10, p11, p01, c, up)
            }
        }
    }

    /** Flat ring (annulus) facing up. */
    fun ring(center: Vec3, inner: Float, outer: Float, segments: Int, color: Int) {
        for (i in 0 until segments) {
            val a0 = i * 2f * PI_F / segments
            val a1 = (i + 1) * 2f * PI_F / segments
            val p00 = center + Vec3(sin(a0) * inner, 0f, cos(a0) * inner)
            val p01 = center + Vec3(sin(a1) * inner, 0f, cos(a1) * inner)
            val p10 = center + Vec3(sin(a0) * outer, 0f, cos(a0) * outer)
            val p11 = center + Vec3(sin(a1) * outer, 0f, cos(a1) * outer)
            quad(p00, p10, p11, p01, color, Vec3.UP)
        }
    }

    /** Heightfield over [x0, x1] x [z0, z1], in cells of [cell] metres. */
    fun terrain(
        x0: Float, z0: Float, x1: Float, z1: Float, cell: Float,
        height: (Float, Float) -> Float, color: (Float, Float, Float) -> Int,
    ) {
        val nx = ((x1 - x0) / cell).toInt()
        val nz = ((z1 - z0) / cell).toInt()
        for (iz in 0 until nz) {
            for (ix in 0 until nx) {
                val xa = x0 + ix * cell; val xb = xa + cell
                val za = z0 + iz * cell; val zb = za + cell
                val a = Vec3(xa, height(xa, za), za)
                val b = Vec3(xb, height(xb, za), za)
                val c = Vec3(xb, height(xb, zb), zb)
                val d = Vec3(xa, height(xa, zb), zb)
                val cx = (xa + xb) / 2; val cz = (za + zb) / 2
                val col1 = color(cx - cell / 4, (a.y + b.y + c.y) / 3, cz - cell / 4)
                val col2 = color(cx + cell / 4, (a.y + c.y + d.y) / 3, cz + cell / 4)
                // Alternate the diagonal for a less regular look.
                if ((ix + iz) % 2 == 0) {
                    tri(a, b, c, col1, Vec3.UP); tri(a, c, d, col2, Vec3.UP)
                } else {
                    tri(a, b, d, col1, Vec3.UP); tri(b, c, d, col2, Vec3.UP)
                }
            }
        }
    }

    fun build(cull: Boolean = true, emissive: Boolean = false) = Mesh(
        positions = pos.copyOf(count * 9),
        normals = nor.copyOf(count * 9),
        colors = col.copyOf(count * 3),
        cull = cull,
        emissive = emissive,
    )
}

fun mesh(cull: Boolean = true, emissive: Boolean = false, block: MeshBuilder.() -> Unit): Mesh =
    MeshBuilder().apply(block).build(cull, emissive)

/** Rotation of [angle] radians about a unit [axis] (Rodrigues). */
fun rotationAxis(axis: Vec3, angle: Float): Mat4 {
    val c = cos(angle); val s = sin(angle); val t = 1 - c
    val (x, y, z) = axis
    return Mat4(
        floatArrayOf(
            t * x * x + c, t * x * y + s * z, t * x * z - s * y, 0f,
            t * x * y - s * z, t * y * y + c, t * y * z + s * x, 0f,
            t * x * z + s * y, t * y * z - s * x, t * z * z + c, 0f,
            0f, 0f, 0f, 1f,
        )
    )
}
