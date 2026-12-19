package com.moonresidence.engine

/**
 * A thing in the scene graph: optional mesh, a transform relative to its parent, and children.
 * Rotation order is yaw (Y), then pitch (X), then roll (Z).
 */
class Node(var mesh: Mesh? = null, val name: String = "") {
    var position: Vec3 = Vec3.ZERO
    var rotX = 0f
    var rotY = 0f
    var rotZ = 0f
    var scale = 1f
    var visible = true

    /** Multiplies the lit colour; values above 1 make it glow. */
    var brightness = 1f

    /** Positive values draw this node's triangles in front of others at a similar depth (decals, rugs). */
    var depthBias = 0f

    /** Tap target: when set, tapping near [pickOffset] (local space) within [pickRadius] reports this id. */
    var pickId: String? = null
    var pickRadius = 0.5f
    var pickOffset: Vec3 = Vec3.ZERO

    val children = mutableListOf<Node>()
    var parent: Node? = null
        private set

    fun add(child: Node): Node {
        child.parent?.children?.remove(child)
        children.add(child)
        child.parent = this
        return child
    }

    fun add(mesh: Mesh, name: String = "", configure: Node.() -> Unit = {}): Node =
        add(Node(mesh, name).apply(configure))

    fun remove(child: Node) {
        if (children.remove(child)) child.parent = null
    }

    fun localMatrix(): Mat4 {
        var m = Mat4.translation(position)
        if (rotY != 0f) m = m * Mat4.rotationY(rotY)
        if (rotX != 0f) m = m * Mat4.rotationX(rotX)
        if (rotZ != 0f) m = m * Mat4.rotationZ(rotZ)
        if (scale != 1f) m = m * Mat4.scale(scale)
        return m
    }

    fun worldMatrix(): Mat4 {
        val p = parent ?: return localMatrix()
        return p.worldMatrix() * localMatrix()
    }

    fun worldPosition(local: Vec3 = Vec3.ZERO): Vec3 = worldMatrix().transformPoint(local)
}
