package com.moonresidence

import com.moonresidence.engine.Mat4
import com.moonresidence.engine.PI_F
import com.moonresidence.engine.Vec3
import com.moonresidence.engine.angleDelta
import com.moonresidence.engine.latLonToUnit
import com.moonresidence.engine.mesh
import com.moonresidence.world.MoonWorld
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EngineTest {
    private fun assertNear(expected: Float, actual: Float, eps: Float = 1e-4f) =
        assertTrue(abs(expected - actual) < eps, "expected $expected but was $actual")

    @Test
    fun lookAtPutsTargetStraightAhead() {
        val view = Mat4.lookAt(Vec3(3f, 2f, 5f), Vec3(-1f, 0.5f, -2f))
        val t = view.transformPoint(Vec3(-1f, 0.5f, -2f))
        assertNear(0f, t.x)
        assertNear(0f, t.y)
        assertTrue(t.z < 0f, "target must be in front of the camera (negative z)")
        val eye = view.transformPoint(Vec3(3f, 2f, 5f))
        assertNear(0f, eye.length())
    }

    @Test
    fun rotationYTurnsForwardToTheLeft() {
        // Heading +90 degrees turns +Z (forward) toward +X.
        val p = Mat4.rotationY(PI_F / 2f).transformPoint(Vec3(0f, 0f, 1f))
        assertNear(1f, p.x)
        assertNear(0f, p.z)
    }

    @Test
    fun matrixProductAppliesRightToLeft() {
        val m = Mat4.translation(10f, 0f, 0f) * Mat4.scale(2f)
        val p = m.transformPoint(Vec3(1f, 1f, 1f))
        assertEquals(Vec3(12f, 2f, 2f), p)
    }

    @Test
    fun angleDeltaTakesShortestWay() {
        assertNear(0.2f, angleDelta(PI_F - 0.1f, -PI_F + 0.1f))
        assertNear(-0.5f, angleDelta(0.5f, 0f))
    }

    @Test
    fun latLonMatchesNearSideConvention() {
        val center = latLonToUnit(0f, 0f)
        assertEquals(Vec3(0f, 0f, 1f), center)
        val east = latLonToUnit(0f, 90f)
        assertNear(1f, east.x)
        val north = latLonToUnit(90f, 0f)
        assertNear(1f, north.y)
    }

    @Test
    fun boxFacesPointOutward() {
        val m = mesh { box(Vec3.ZERO, Vec3(1f, 1f, 1f), 0) }
        assertEquals(12, m.triangleCount)
        for (t in 0 until m.triangleCount) {
            val o = t * 9
            val a = Vec3(m.positions[o], m.positions[o + 1], m.positions[o + 2])
            val b = Vec3(m.positions[o + 3], m.positions[o + 4], m.positions[o + 5])
            val c = Vec3(m.positions[o + 6], m.positions[o + 7], m.positions[o + 8])
            val n = (b - a) cross (c - a)
            val centroid = (a + b + c) / 3f
            assertTrue((n dot centroid) > 0f, "triangle $t faces inward")
        }
    }

    @Test
    fun groundIsLevelAtPodAndLandingSite() {
        assertNear(0f, MoonWorld.height(MoonWorld.POD.x, MoonWorld.POD.z))
        assertNear(0f, MoonWorld.height(MoonWorld.SITE.x, MoonWorld.SITE.z))
        assertNear(0f, MoonWorld.height(MoonWorld.SITE.x + 10f, MoonWorld.SITE.z - 5f))
    }

    @Test
    fun siteToWorldMatchesNodeRotation() {
        val local = Vec3(2f, 0f, 5f)
        val node = com.moonresidence.engine.Node().apply {
            position = MoonWorld.SITE
            rotY = MoonWorld.SITE_ROTATION
        }
        val viaNode = node.worldPosition(local)
        val viaHelper = MoonWorld.siteToWorld(local)
        assertNear(viaNode.x, viaHelper.x, 1e-3f)
        assertNear(viaNode.z, viaHelper.z, 1e-3f)
    }
}
