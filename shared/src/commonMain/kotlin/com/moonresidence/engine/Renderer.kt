package com.moonresidence.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.VertexMode
import androidx.compose.ui.graphics.Vertices
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Timing of the last frame, for performance checks. */
object RenderStats {
    /** Milliseconds spent preparing triangles (transform, light, clip, sort), excluding the GPU draw. */
    var prepareMs = 0.0
    var triangles = 0
}

/** A camera-facing glowing dot (dust, beacons, sparkles). [size] is its radius in metres. */
class Sprite(var position: Vec3, var size: Float, var color: Int)

/** Everything the renderer needs to know about a scene. */
interface Scene3D {
    val root: Node
    val camera: Camera

    /** Unit vector pointing toward the Sun, in world space. */
    val sunDirection: Vec3
    val ambient: Float get() = 0.30f
    val diffuse: Float get() = 0.85f
    val skyTop: Int get() = rgb(0x02030A)
    val skyBottom: Int get() = rgb(0x0B1026)
    val starCount: Int get() = 1500
    val sprites: List<Sprite> get() = emptyList()

    fun update(dt: Float)
    fun onDrag(dx: Float, dy: Float) {}
    fun onPinch(zoom: Float) {}
    fun onTap(pickId: String?) {}
}

/**
 * Small software 3D renderer on top of Compose drawing.
 *
 * Per frame: walk the scene graph, transform vertices to camera space, drop
 * back faces and off-screen meshes, clip against the near plane, light each
 * vertex from the Sun, project, sort every triangle back to front (painter's
 * algorithm) and draw them all in one batched call.
 */
class Renderer {
    private class PickTarget(val id: String, val x: Float, val y: Float, val radius: Float, val depth: Float)

    // Output triangles (screen space).
    private var sx = FloatArray(3 * 4096)
    private var sy = FloatArray(3 * 4096)
    private var sc = IntArray(3 * 4096)
    private var keys = LongArray(4096)
    private var n = 0

    // Camera-space scratch for the mesh being processed.
    private var vx = FloatArray(3 * 1024)
    private var vy = FloatArray(3 * 1024)
    private var vz = FloatArray(3 * 1024)
    private var vl = FloatArray(3 * 1024)

    private val picks = ArrayList<PickTarget>()
    private val stars: List<Pair<Vec3, Float>> = Random(7).let { rnd ->
        List(1500) {
            val z = rnd.nextFloat() * 2f - 1f
            val a = rnd.nextFloat() * 2f * PI_F
            val r = sqrt(1f - z * z)
            Vec3(r * cos(a), z, r * sin(a)) to (0.35f + rnd.nextFloat() * rnd.nextFloat() * 0.65f)
        }
    }

    private val vertexPaint = Paint().apply { color = Color.White }
    private val pathPaint = Paint().apply { isAntiAlias = false; style = PaintingStyle.Fill }
    private val path = Path()

    /** Triangles drawn in the last frame. */
    var lastTriangles = 0
        private set

    // Frame constants.
    private var focal = 1f
    private var cx = 0f
    private var cy = 0f
    private var width = 0f
    private var height = 0f
    private var near = 0.1f
    private var far = 400f
    private var tanX = 1f
    private var tanY = 1f
    private var sunX = 0f
    private var sunY = 1f
    private var sunZ = 0f
    private var ambient = 0.3f
    private var diffuse = 0.8f

    fun render(ds: DrawScope, scene: Scene3D, fastTriangles: Boolean) {
        width = ds.size.width
        height = ds.size.height
        if (width <= 0f || height <= 0f) return
        val cam = scene.camera
        val view = cam.viewMatrix()
        // The field of view applies to the shorter side, so portrait phones see as much as landscape ones.
        focal = focalLength(cam.fovY, minOf(width, height))
        cx = width / 2f
        cy = height / 2f
        near = cam.near
        far = cam.far
        tanY = (height / 2f) / focal
        tanX = (width / 2f) / focal
        val sun = view.transformDir(scene.sunDirection).normalized()
        sunX = sun.x; sunY = sun.y; sunZ = sun.z
        ambient = scene.ambient
        diffuse = scene.diffuse

        ds.drawRect(Brush.verticalGradient(listOf(Color(scene.skyTop), Color(scene.skyBottom))))
        drawStars(ds, view, scene.starCount)

        val started = kotlin.time.TimeSource.Monotonic.markNow()
        n = 0
        picks.clear()
        traverse(scene.root, Mat4.identity(), view)
        for (s in scene.sprites) emitSprite(view, s)
        lastTriangles = n

        val order = keys.copyOf(n)
        order.sort()
        RenderStats.prepareMs = started.elapsedNow().inWholeMicroseconds / 1000.0
        RenderStats.triangles = n
        if (fastTriangles) drawBatched(ds, order) else drawPaths(ds, order)
    }

    /** The pickable object nearest the camera under a screen point, if any. */
    fun pick(x: Float, y: Float, slopPixels: Float = 36f): String? {
        var best: PickTarget? = null
        for (p in picks) {
            val dx = x - p.x
            val dy = y - p.y
            val r = max(p.radius, slopPixels)
            if (dx * dx + dy * dy <= r * r && (best == null || p.depth < best.depth)) best = p
        }
        return best?.id
    }

    /** Projects a world point to the screen (for overlays such as labels). Null when behind the camera. */
    fun project(scene: Scene3D, world: Vec3): Offset? {
        val v = scene.camera.viewMatrix().transformPoint(world)
        if (v.z >= -near) return null
        return Offset(cx + v.x * focal / -v.z, cy - v.y * focal / -v.z)
    }

    private fun drawStars(ds: DrawScope, view: Mat4, count: Int) {
        if (count <= 0) return
        val bright = ArrayList<Offset>()
        val dim = ArrayList<Offset>()
        for (i in 0 until minOf(count, stars.size)) {
            val (dir, b) = stars[i]
            val d = view.transformDir(dir)
            if (d.z >= -0.05f) continue
            val px = cx + d.x * focal / -d.z
            val py = cy - d.y * focal / -d.z
            if (px < 0 || py < 0 || px > width || py > height) continue
            if (b > 0.7f) bright.add(Offset(px, py)) else dim.add(Offset(px, py))
        }
        val px = ds.density
        ds.drawPoints(dim, PointMode.Points, Color(0x99C9D6FF), strokeWidth = 1.3f * px, cap = StrokeCap.Round)
        ds.drawPoints(bright, PointMode.Points, Color(0xEEFFFFFF), strokeWidth = 2.0f * px, cap = StrokeCap.Round)
    }

    private fun traverse(node: Node, parentWorld: Mat4, view: Mat4) {
        if (!node.visible) return
        val world = parentWorld * node.localMatrix()
        val mv = view * world
        val id = node.pickId
        if (id != null) {
            val p = mv.transformPoint(node.pickOffset)
            if (p.z < -near) {
                val d = -p.z
                picks.add(
                    PickTarget(
                        id, cx + p.x * focal / d, cy - p.y * focal / d,
                        node.pickRadius * mv.maxScale() * focal / d, d,
                    )
                )
            }
        }
        node.mesh?.let { drawMesh(it, mv, node.brightness, node.depthBias) }
        for (child in node.children) traverse(child, world, view)
    }

    private fun drawMesh(mesh: Mesh, mv: Mat4, brightness: Float, bias: Float) {
        if (mesh.triangleCount == 0) return
        // Whole-mesh culling with the bounding sphere.
        val c = mv.transformPoint(mesh.boundsCenter)
        val r = mesh.boundsRadius * mv.maxScale()
        val depth = -c.z
        if (depth + r < near) return
        if (depth - r > far) return
        val reach = depth + r
        if (abs(c.x) - r > reach * tanX * 1.05f) return
        if (abs(c.y) - r > reach * tanY * 1.05f) return

        val vc = mesh.triangleCount * 3
        if (vx.size < vc) {
            val sz = vc * 2
            vx = FloatArray(sz); vy = FloatArray(sz); vz = FloatArray(sz); vl = FloatArray(sz)
        }
        val m = mv.m
        val pos = mesh.positions
        val nor = mesh.normals
        val emissive = mesh.emissive
        for (i in 0 until vc) {
            val o = i * 3
            val px = pos[o]; val py = pos[o + 1]; val pz = pos[o + 2]
            vx[i] = m[0] * px + m[4] * py + m[8] * pz + m[12]
            vy[i] = m[1] * px + m[5] * py + m[9] * pz + m[13]
            vz[i] = m[2] * px + m[6] * py + m[10] * pz + m[14]
            if (!emissive) {
                val nx = nor[o]; val ny = nor[o + 1]; val nz = nor[o + 2]
                val tx = m[0] * nx + m[4] * ny + m[8] * nz
                val ty = m[1] * nx + m[5] * ny + m[9] * nz
                val tz = m[2] * nx + m[6] * ny + m[10] * nz
                val len = sqrt(tx * tx + ty * ty + tz * tz)
                // Store the signed light term; the sign is fixed per triangle for two-sided faces.
                vl[i] = if (len > 0f) (tx * sunX + ty * sunY + tz * sunZ) / len else 0f
            }
        }

        val zNear = -near
        for (t in 0 until mesh.triangleCount) {
            val i0 = t * 3; val i1 = i0 + 1; val i2 = i0 + 2
            val ax = vx[i0]; val ay = vy[i0]; val az = vz[i0]
            val bx = vx[i1]; val by = vy[i1]; val bz = vz[i1]
            val qx = vx[i2]; val qy = vy[i2]; val qz = vz[i2]
            // Face normal, to tell front from back.
            val ux = bx - ax; val uy = by - ay; val uz = bz - az
            val wx = qx - ax; val wy = qy - ay; val wz = qz - az
            val fnx = uy * wz - uz * wy
            val fny = uz * wx - ux * wz
            val fnz = ux * wy - uy * wx
            val facing = fnx * ax + fny * ay + fnz * az
            if (mesh.cull && facing >= 0f) continue
            val flip = !mesh.cull && facing > 0f

            val colors = mesh.colors
            val c0 = colors[i0]; val c1 = colors[i1]; val c2 = colors[i2]
            val l0: Float; val l1: Float; val l2: Float
            if (emissive) {
                l0 = brightness; l1 = brightness; l2 = brightness
            } else {
                val s = if (flip) -1f else 1f
                l0 = (ambient + diffuse * max(0f, vl[i0] * s)) * brightness
                l1 = (ambient + diffuse * max(0f, vl[i1] * s)) * brightness
                l2 = (ambient + diffuse * max(0f, vl[i2] * s)) * brightness
            }

            val in0 = az < zNear; val in1 = bz < zNear; val in2 = qz < zNear
            if (in0 && in1 && in2) {
                emit(ax, ay, az, light(c0, l0), bx, by, bz, light(c1, l1), qx, qy, qz, light(c2, l2), bias)
            } else if (in0 || in1 || in2) {
                clipAndEmit(
                    floatArrayOf(ax, bx, qx), floatArrayOf(ay, by, qy), floatArrayOf(az, bz, qz),
                    floatArrayOf(l0, l1, l2), intArrayOf(c0, c1, c2), zNear, bias,
                )
            }
        }
    }

    /** Sutherland-Hodgman clip of one triangle against the near plane, emitted as a fan. */
    private fun clipAndEmit(xs: FloatArray, ys: FloatArray, zs: FloatArray, ls: FloatArray, cs: IntArray, zNear: Float, bias: Float) {
        val ox = FloatArray(4); val oy = FloatArray(4); val oz = FloatArray(4); val ol = IntArray(4)
        var k = 0
        for (i in 0 until 3) {
            val j = (i + 1) % 3
            val iIn = zs[i] < zNear
            val jIn = zs[j] < zNear
            if (iIn) {
                ox[k] = xs[i]; oy[k] = ys[i]; oz[k] = zs[i]; ol[k] = light(cs[i], ls[i]); k++
            }
            if (iIn != jIn) {
                val t = (zNear - zs[i]) / (zs[j] - zs[i])
                ox[k] = xs[i] + (xs[j] - xs[i]) * t
                oy[k] = ys[i] + (ys[j] - ys[i]) * t
                oz[k] = zNear - 1e-4f
                ol[k] = mixColor(light(cs[i], ls[i]), light(cs[j], ls[j]), t)
                k++
            }
        }
        for (i in 1 until k - 1) {
            emit(ox[0], oy[0], oz[0], ol[0], ox[i], oy[i], oz[i], ol[i], ox[i + 1], oy[i + 1], oz[i + 1], ol[i + 1], bias)
        }
    }

    private fun emit(
        ax: Float, ay: Float, az: Float, ca: Int,
        bx: Float, by: Float, bz: Float, cb: Int,
        qx: Float, qy: Float, qz: Float, cq: Int,
        bias: Float,
    ) {
        val pax = cx + ax * focal / -az; val pay = cy - ay * focal / -az
        val pbx = cx + bx * focal / -bz; val pby = cy - by * focal / -bz
        val pqx = cx + qx * focal / -qz; val pqy = cy - qy * focal / -qz
        if (pax < 0 && pbx < 0 && pqx < 0) return
        if (pay < 0 && pby < 0 && pqy < 0) return
        if (pax > width && pbx > width && pqx > width) return
        if (pay > height && pby > height && pqy > height) return
        val depth = (-(az + bz + qz) / 3f - bias).coerceAtLeast(1e-4f)
        push(pax, pay, pbx, pby, pqx, pqy, depth, ca, cb, cq)
    }

    private fun push(ax: Float, ay: Float, bx: Float, by: Float, qx: Float, qy: Float, depth: Float, c0: Int, c1: Int, c2: Int) {
        if (n >= keys.size) {
            keys = keys.copyOf(keys.size * 2)
            sx = sx.copyOf(sx.size * 2); sy = sy.copyOf(sy.size * 2); sc = sc.copyOf(sc.size * 2)
        }
        val o = n * 3
        sx[o] = ax; sy[o] = ay; sc[o] = c0
        sx[o + 1] = bx; sy[o + 1] = by; sc[o + 1] = c1
        sx[o + 2] = qx; sy[o + 2] = qy; sc[o + 2] = c2
        keys[n] = (depth.toRawBits().toLong() shl 32) or n.toLong()
        n++
    }

    private fun emitSprite(view: Mat4, s: Sprite) {
        val p = view.transformPoint(s.position)
        if (p.z >= -near) return
        val d = -p.z
        val px = cx + p.x * focal / d
        val py = cy - p.y * focal / d
        val r = s.size * focal / d
        if (px + r < 0 || py + r < 0 || px - r > width || py - r > height) return
        // Hexagon: 4 triangles.
        val hx = FloatArray(6) { px + r * cos(it * PI_F / 3f) }
        val hy = FloatArray(6) { py + r * sin(it * PI_F / 3f) }
        for (i in 1 until 5) push(hx[0], hy[0], hx[i], hy[i], hx[i + 1], hy[i + 1], d, s.color, s.color, s.color)
    }

    private fun light(color: Int, k: Float): Int {
        val a = (color ushr 24) and 0xFF
        val r = (((color shr 16) and 0xFF) * k).toInt().coerceIn(0, 255)
        val g = (((color shr 8) and 0xFF) * k).toInt().coerceIn(0, 255)
        val b = ((color and 0xFF) * k).toInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }

    private fun drawBatched(ds: DrawScope, order: LongArray) {
        val count = order.size
        val positions = ArrayList<Offset>(count * 3)
        val colors = ArrayList<Color>(count * 3)
        for (k in count - 1 downTo 0) {
            val o = (order[k] and 0xFFFFFFFFL).toInt() * 3
            for (j in 0 until 3) {
                positions.add(Offset(sx[o + j], sy[o + j]))
                colors.add(Color(sc[o + j]))
            }
        }
        if (positions.isEmpty()) return
        val vertices = Vertices(VertexMode.Triangles, positions, positions, colors, emptyList())
        ds.drawIntoCanvas { it.drawVertices(vertices, BlendMode.Modulate, vertexPaint) }
    }

    /** Fallback for older Android versions: one path per triangle, flat colour. */
    private fun drawPaths(ds: DrawScope, order: LongArray) {
        ds.drawIntoCanvas { canvas ->
            for (k in order.size - 1 downTo 0) {
                val o = (order[k] and 0xFFFFFFFFL).toInt() * 3
                path.reset()
                path.moveTo(sx[o], sy[o])
                path.lineTo(sx[o + 1], sy[o + 1])
                path.lineTo(sx[o + 2], sy[o + 2])
                path.close()
                pathPaint.color = Color(mixColor(mixColor(sc[o], sc[o + 1], 0.5f), sc[o + 2], 0.33f))
                canvas.drawPath(path, pathPaint)
            }
        }
    }
}
