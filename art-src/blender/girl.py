"""The resident: a blonde girl in a white suit with lavender trim, rigged and animated.

Front faces -Y, feet on z = 0, about 1.66 m tall with hair.
Bones (Unity finds them by name): Hips Spine Chest Neck Head, Shoulder/UpperArm/LowerArm/Hand .L/.R,
UpperLeg/LowerLeg/Foot .L/.R. Every bone's local X is its "swing forward" axis.

Animations (FBX takes): Idle, Walk, Sit, Drive, Grab, PutOnHelmet, Wave.
Props on bones, hidden or shown by Unity: Helmet (Head), Backpack (Chest), HandKeys (Hand.R).
"""
import sys, os, math, random
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *

HIP = 0.92
HEAD_SCALE = 1.22
FPS = 25

BONES = [  # name, head, tail, parent
    ("Hips", (0, 0, HIP), (0, 0, 1.02), None),
    ("Spine", (0, 0, 1.02), (0, 0, 1.18), "Hips"),
    ("Chest", (0, 0, 1.18), (0, 0, 1.37), "Spine"),
    ("Neck", (0, 0, 1.37), (0, 0, 1.47), "Chest"),
    ("Head", (0, 0, 1.47), (0, 0, 1.72), "Neck"),
]
for s, sx in (("L", 1), ("R", -1)):
    BONES += [
        (f"Shoulder.{s}", (sx * 0.03, 0, 1.35), (sx * 0.165, 0, 1.36), "Chest"),
        (f"UpperArm.{s}", (sx * 0.17, 0, 1.355), (sx * 0.225, 0.01, 1.11), f"Shoulder.{s}"),
        (f"LowerArm.{s}", (sx * 0.225, 0.01, 1.11), (sx * 0.255, -0.01, 0.875), f"UpperArm.{s}"),
        (f"Hand.{s}", (sx * 0.255, -0.01, 0.875), (sx * 0.262, -0.02, 0.78), f"LowerArm.{s}"),
        (f"UpperLeg.{s}", (sx * 0.09, 0, 0.9), (sx * 0.1, 0, 0.5), "Hips"),
        (f"LowerLeg.{s}", (sx * 0.1, 0, 0.5), (sx * 0.1, 0.01, 0.1), f"UpperLeg.{s}"),
        (f"Foot.{s}", (sx * 0.1, 0.01, 0.1), (sx * 0.1, -0.12, 0.035), f"LowerLeg.{s}"),
    ]


def materials():
    return dict(
        skin=pbr("MR_GirlSkin", (0.96, 0.78, 0.68), rough=0.55),
        cheek=pbr("MR_GirlCheek", (0.97, 0.66, 0.62), rough=0.6),
        hair=pbr("MR_GirlHair", (0.95, 0.73, 0.36), rough=0.42),
        hair_dark=pbr("MR_GirlHairShade", (0.82, 0.58, 0.27), rough=0.45),
        brow=pbr("MR_GirlBrow", (0.62, 0.45, 0.26), rough=0.6),
        suit=pbr("MR_SuitWhite", (0.93, 0.93, 0.92), rough=0.6, tex="waffle_pique_cotton", tiling=(3, 3), diff=False, normal_strength=0.6),
        lav=pbr("MR_Lavender", (0.62, 0.52, 0.86), rough=0.4),
        grey=pbr("MR_SuitGrey", (0.45, 0.46, 0.5), rough=0.6),
        sole=pbr("MR_Sole", (0.12, 0.12, 0.13), rough=0.8),
        eye_white=pbr("MR_EyeWhite", (0.95, 0.95, 0.95), rough=0.2),
        iris=pbr("MR_Iris", (0.22, 0.5, 0.72), rough=0.15),
        pupil=pbr("MR_Pupil", (0.01, 0.01, 0.015), rough=0.1),
        glint=pbr("MR_Glint", (1, 1, 1), 0.1, emission=(1, 1, 1), emit=2),
        lash=pbr("MR_Lash", (0.08, 0.06, 0.05), rough=0.6),
        lips=pbr("MR_Lips", (0.86, 0.47, 0.48), rough=0.4),
    )


def body(M):
    """Skin-modifier skeleton -> smooth body in the suit."""
    pts = {
        "pelvis": ((0, 0, 0.93), (0.14, 0.095)), "waist": ((0, 0.005, 1.06), (0.115, 0.082)),
        "chest": ((0, -0.005, 1.22), (0.135, 0.095)), "upper": ((0, 0, 1.33), (0.15, 0.088)),
        "neck0": ((0, 0, 1.4), (0.05, 0.05)), "neck1": ((0, 0, 1.49), (0.043, 0.043)),
    }
    edges = [("pelvis", "waist"), ("waist", "chest"), ("chest", "upper"), ("upper", "neck0"), ("neck0", "neck1")]
    for s, sx in (("L", 1), ("R", -1)):
        pts.update({
            f"sh{s}": ((sx * 0.165, 0, 1.345), (0.058, 0.058)), f"el{s}": ((sx * 0.225, 0.01, 1.11), (0.045, 0.045)),
            f"wr{s}": ((sx * 0.255, -0.01, 0.885), (0.034, 0.034)),
            f"hp{s}": ((sx * 0.09, 0, 0.88), (0.085, 0.085)), f"kn{s}": ((sx * 0.1, 0, 0.5), (0.058, 0.058)),
            f"an{s}": ((sx * 0.1, 0.01, 0.13), (0.047, 0.047)),
        })
        edges += [("upper", f"sh{s}"), (f"sh{s}", f"el{s}"), (f"el{s}", f"wr{s}"),
                  ("pelvis", f"hp{s}"), (f"hp{s}", f"kn{s}"), (f"kn{s}", f"an{s}")]
    names = list(pts)
    me = bpy.data.meshes.new("Body")
    me.from_pydata([pts[n][0] for n in names], [(names.index(a), names.index(b)) for a, b in edges], [])
    o = bpy.data.objects.new("Body", me)
    link(o)
    sk = o.modifiers.new("Skin", "SKIN")
    sk.use_smooth_shade = True
    for i, n in enumerate(names):
        o.data.skin_vertices[0].data[i].radius = pts[n][1]
        o.data.skin_vertices[0].data[i].use_root = (n == "pelvis")
    subsurf(o, 2)
    apply_mods(o)
    assign(o, M["suit"])
    for p in o.data.polygons:
        p.use_smooth = True
    uv_cube(o, 0.5)
    return o


def trims(M):
    parts = []
    parts.append(torus("Belt", 0.122, 0.018, (0, 0.003, 1.02), M["lav"], major=40, minor=8))
    parts[-1].scale = (1, 0.72, 1)
    parts.append(torus("Collar", 0.06, 0.017, (0, 0, 1.415), M["lav"], major=32, minor=8))
    for s, sx in (("L", 1), ("R", -1)):
        k = sphere(f"KneePad.{s}", 0.05, (sx * 0.1, -0.035, 0.5), M["grey"], scale=(1, 0.6, 1.1))
        parts.append(k)
        cuff = torus(f"Cuff.{s}", 0.034, 0.012, (sx * 0.252, -0.008, 0.9), M["lav"], major=24, minor=6, rot=(0, math.radians(8 * sx), 0))
        parts.append(cuff)
        patch = cylinder(f"ArmPatch.{s}", 0.03, 0.006, (sx * 0.213, 0.0, 1.2), M["lav"], verts=24, rot=(0, math.radians(90), 0))
        parts.append(patch)
    # chest patch: a small moon emblem
    parts.append(cylinder("ChestPatch", 0.03, 0.006, (0.06, -0.093, 1.27), M["lav"], verts=24, rot=(math.radians(90), 0, 0)))
    parts.append(cylinder("ChestMoon", 0.018, 0.008, (0.06, -0.096, 1.27), M["eye_white"], verts=24, rot=(math.radians(90), 0, 0)))
    return parts


def boots_and_gloves(M):
    out = []
    for s, sx in (("L", 1), ("R", -1)):
        b = box(f"Boot.{s}", (0.1, 0.22, 0.1), (sx * 0.1, -0.04, 0.06), M["suit"], bev=0.04, segments=4)
        out.append(b)
        sole = box(f"Sole.{s}", (0.105, 0.225, 0.025), (sx * 0.1, -0.04, 0.0125), M["sole"], bev=0.01)
        out.append(sole)
        shaft = cylinder(f"BootShaft.{s}", 0.055, 0.14, (sx * 0.1, 0.005, 0.16), M["suit"], verts=24, bev=0.01)
        out.append(shaft)
        band = torus(f"BootBand.{s}", 0.056, 0.01, (sx * 0.1, 0.005, 0.23), M["lav"], major=24, minor=6)
        out.append(band)
        # mitten glove with a thumb
        g = sphere(f"Glove.{s}", 0.045, (sx * 0.262, -0.015, 0.83), M["suit"], scale=(0.55, 0.85, 1.1))
        out.append(g)
        t = sphere(f"Thumb.{s}", 0.018, (sx * 0.25, -0.05, 0.85), M["suit"], scale=(0.9, 0.9, 1.6))
        t.rotation_euler = (math.radians(20), 0, 0)
        out.append(t)
    return out


def head(M):
    parts = []
    hc = Vector((0, -0.005, 1.585))
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=40, v_segments=24, radius=0.1)
    for v in bm.verts:
        x, y, z = v.co
        sx = 0.9
        if z < 0:                       # narrow the jaw and bring the chin forward a little
            t = min(1.0, -z / 0.1)
            sx *= 1 - 0.32 * t ** 1.5
            y = y * (1 - 0.15 * t) - 0.012 * t ** 2 * (1 if y < 0 else 0)
            z = z * 1.12
        if y < 0:                       # flatter face
            y *= 0.94
        v.co = Vector((x * sx, y, z * 1.06))
    skull = mesh_obj("Head", bm, M["skin"])
    skull.location = hc
    parts.append(skull)
    # ears
    for sx in (1, -1):
        parts.append(sphere(f"Ear{sx}", 0.022, (hc.x + sx * 0.088, hc.y + 0.01, hc.z - 0.005), M["skin"], scale=(0.4, 0.75, 1.1)))
    # eyes: big and friendly
    for sx in (1, -1):
        ex = hc.x + sx * 0.035
        ey = hc.y - 0.079
        ez = hc.z - 0.005
        w = sphere(f"EyeWhite{sx}", 0.019, (ex, ey, ez), M["eye_white"], scale=(1.0, 0.55, 1.15))
        parts.append(w)
        parts.append(sphere(f"Iris{sx}", 0.0125, (ex, ey - 0.0085, ez - 0.001), M["iris"], scale=(1, 0.35, 1.15)))
        parts.append(sphere(f"Pupil{sx}", 0.0062, (ex, ey - 0.0118, ez - 0.001), M["pupil"], scale=(1, 0.3, 1.15)))
        parts.append(sphere(f"Glint{sx}", 0.0026, (ex + 0.004, ey - 0.0135, ez + 0.006), M["glint"]))
        lid = torus(f"Lash{sx}", 0.019, 0.0028, (ex, ey - 0.002, ez + 0.002), M["lash"], major=24, minor=4, rot=(math.radians(90), 0, 0))
        bm2 = bmesh.new(); bm2.from_mesh(lid.data)
        bmesh.ops.delete(bm2, geom=[v for v in bm2.verts if v.co.y < 0.004], context="VERTS")   # keep the top arc
        bm2.to_mesh(lid.data); bm2.free()
        lid.scale = (1.05, 1, 1.15)
        parts.append(lid)
        brow = torus(f"Brow{sx}", 0.024, 0.0032, (ex + sx * 0.002, ey + 0.004, ez + 0.03), M["brow"], major=24, minor=4, rot=(math.radians(90), 0, 0))
        bm2 = bmesh.new(); bm2.from_mesh(brow.data)
        bmesh.ops.delete(bm2, geom=[v for v in bm2.verts if v.co.y < 0.012], context="VERTS")
        bm2.to_mesh(brow.data); bm2.free()
        parts.append(brow)
        cheek = sphere(f"Cheek{sx}", 0.014, (hc.x + sx * 0.05, hc.y - 0.071, hc.z - 0.032), M["cheek"], scale=(1.2, 0.3, 0.8))
        parts.append(cheek)
    parts.append(sphere("Nose", 0.009, (hc.x, hc.y - 0.094, hc.z - 0.026), M["skin"], scale=(0.9, 1.0, 1.1)))
    smile = torus("Mouth", 0.014, 0.0028, (hc.x, hc.y - 0.083, hc.z - 0.05), M["lips"], major=24, minor=4, rot=(math.radians(90), 0, 0))
    bm2 = bmesh.new(); bm2.from_mesh(smile.data)
    bmesh.ops.delete(bm2, geom=[v for v in bm2.verts if v.co.y > -0.004], context="VERTS")      # keep the lower arc: a smile
    bm2.to_mesh(smile.data); bm2.free()
    smile.scale = (1.1, 1, 0.7)
    parts.append(smile)
    return parts, hc


def hair(M, hc):
    """Blonde hair: a cap, side-swept bangs and long strands down past the shoulders."""
    random.seed(7)
    parts = []
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=40, v_segments=24, radius=0.112)
    for v in bm.verts:
        v.co = Vector((v.co.x * 0.93, v.co.y * 1.02, v.co.z * 1.04))
    face = [v for v in bm.verts if v.co.y < -0.035 and v.co.z < 0.035 + 0.25 * abs(v.co.x)]
    low = [v for v in bm.verts if v.co.z < -0.05 and v.co.y < 0.03]
    bmesh.ops.delete(bm, geom=list(set(face + low)), context="VERTS")
    cap = mesh_obj("HairCap", bm, M["hair"])
    cap.location = (hc.x, hc.y + 0.004, hc.z + 0.012)
    s = cap.modifiers.new("S", "SOLIDIFY"); s.thickness = 0.01
    apply_mods(cap)
    parts.append(cap)

    def strand(name, pts, r0, r1, mat, flat=0.55):
        cu = bpy.data.curves.new(name, "CURVE")
        cu.dimensions = "3D"
        sp = cu.splines.new("BEZIER")
        sp.bezier_points.add(len(pts) - 1)
        for i, p in enumerate(pts):
            bp = sp.bezier_points[i]
            bp.co = p
            bp.handle_left_type = bp.handle_right_type = "AUTO"
            bp.radius = r0 + (r1 - r0) * (i / (len(pts) - 1)) ** 1.3
        cu.bevel_depth = 1.0
        cu.bevel_resolution = 3
        cu.resolution_u = 8
        cu.use_fill_caps = True
        ob = bpy.data.objects.new(name, cu)
        link(ob)
        ob.scale = (1, 1, 1)
        active(ob)
        bpy.ops.object.convert(target="MESH")
        ob = bpy.context.active_object
        assign(ob, mat)
        for p in ob.data.polygons:
            p.use_smooth = True
        parts.append(ob)
        return ob

    # long hair: strands from the crown around the back and sides, down to the shoulder blades
    n = 40
    for i in range(n):
        a = math.radians(-120 + 240 * i / (n - 1)) + random.uniform(-0.04, 0.04)   # around the back (+Y is back)
        dx, dy = math.sin(a), math.cos(a)
        top = hc + Vector((dx * 0.04, dy * 0.04 + 0.01, 0.1))
        mid = hc + Vector((dx * 0.118, dy * 0.112 + 0.012, 0.02))
        low1 = hc + Vector((dx * 0.12, dy * 0.105 + 0.03, -0.08))
        end_len = random.uniform(0.2, 0.27) if abs(a) < math.radians(95) else random.uniform(0.12, 0.17)
        low2 = hc + Vector((dx * (0.115 + 0.02 * random.random()), dy * 0.11 + 0.05, -0.08 - end_len))
        tip = low2 + Vector((dx * 0.01, 0.015, -0.03))
        mat = M["hair"] if i % 4 else M["hair_dark"]
        strand(f"HairStrand{i}", [top, mid, low1, low2, tip], 0.03, 0.008, mat)
    # side-swept bangs across the forehead
    for i in range(7):
        t = i / 6
        x0 = -0.06 + 0.1 * t
        start = hc + Vector((0.025 - 0.015 * t, -0.03, 0.118))
        mid = hc + Vector((x0 * 0.85, -0.079, 0.075 - 0.008 * t))
        end = hc + Vector((x0 + 0.025 + 0.02 * t, -0.093, 0.036 - 0.018 * t))
        strand(f"Bang{i}", [start, mid, end], 0.016, 0.004, M["hair"])
    # side locks framing the face
    for sx in (1, -1):
        for k in range(2):
            top = hc + Vector((sx * 0.07, -0.055 + 0.02 * k, 0.07))
            mid = hc + Vector((sx * 0.1, -0.06 + 0.02 * k, -0.02))
            end = hc + Vector((sx * 0.095, -0.045 + 0.02 * k, -0.13 - 0.03 * k))
            strand(f"SideLock{sx}{k}", [top, mid, end], 0.016, 0.005, M["hair"])
    return parts


def props(M):
    """Backpack (life support) and helmet; Unity shows them when she suits up."""
    white = pbr("MR_HelmetWhite", (0.95, 0.95, 0.94), rough=0.35)
    pack = box("Backpack", (0.3, 0.16, 0.42), (0, 0.17, 1.2), white, bev=0.04, segments=4)
    box("BackpackStripe", (0.305, 0.165, 0.04), (0, 0, 0.12), M["lav"], parent=pack)
    box("BackpackVent", (0.18, 0.02, 0.08), (0, 0.085, -0.1), M["grey"], bev=0.01, parent=pack)
    helmet = anchor("Helmet", (0, -0.005, 1.36), 0)
    import pod
    pod.helmet_parts(helmet)
    k = 1.34                           # scaled up from the stand's helmet to clear the bigger head and hair
    for c in helmet.children:
        c.scale = (k, k, k)
        c.location = c.location * k
    keys = anchor("HandKeys", (-0.262, -0.04, 0.8), 0)
    steel = pbr("MR_Steel", (0.75, 0.75, 0.76), rough=0.25, metal=1.0)
    torus("HandKeyRing", 0.022, 0.004, (0, 0, 0.0), steel, major=24, minor=6, rot=(math.radians(90), 0, 0), parent=keys)
    box("HandKeyFob", (0.035, 0.016, 0.055), (0, 0, -0.035), M["lav"], bev=0.008, parent=keys)
    return pack, helmet, keys


def armature():
    arm = bpy.data.armatures.new("GirlRig")
    rig = bpy.data.objects.new("GirlRig", arm)
    link(rig)
    active(rig)
    bpy.ops.object.mode_set(mode="EDIT")
    eb = {}
    for name, h, t, parent in BONES:
        b = arm.edit_bones.new(name)
        b.head = h
        b.tail = t
        b.align_roll(Vector((0, -1, 0)))     # local Z forward => local X is the swing-forward axis
        if parent:
            b.parent = eb[parent]
            b.use_connect = False
        eb[name] = b
    bpy.ops.object.mode_set(mode="OBJECT")
    return rig


def bind(rig, body_obj, rigid):
    """Body deforms with automatic weights; everything else rides rigidly on one bone."""
    active(body_obj)
    rig.select_set(True)
    bpy.context.view_layer.objects.active = rig
    bpy.ops.object.parent_set(type="ARMATURE_AUTO")
    for obj, bone in rigid:
        mw = obj.matrix_world.copy()
        obj.parent = rig
        obj.parent_type = "BONE"
        obj.parent_bone = bone
        bpy.context.view_layer.update()
        obj.matrix_world = mw


# ------------------------------------------------------------------ animation

def pose(rig, frame, d):
    for bname, rot in d.items():
        pb = rig.pose.bones[bname]
        pb.rotation_mode = "XYZ"
        pb.rotation_euler = tuple(math.radians(a) for a in rot)
        pb.keyframe_insert("rotation_euler", frame=frame)


def action(rig, name, keys, loop=True):
    rig.animation_data_create()
    act = bpy.data.actions.new(name)
    rig.animation_data.action = act
    for pb in rig.pose.bones:
        pb.rotation_mode = "XYZ"
        pb.rotation_euler = (0, 0, 0)
    allb = [b[0] for b in BONES]
    for frame, d in keys:
        full = {b: (0, 0, 0) for b in allb}
        full.update(d)
        pose(rig, frame, full)
    act.use_fake_user = True
    for fc in act.fcurves:
        for kp in fc.keyframe_points:
            kp.interpolation = "BEZIER"
    return act


def L(**kw):
    """Shorthand: arm/leg rotations for both sides, mirrored where it makes sense."""
    return kw


def build_actions(rig):
    A = 8  # arms hang a little away from the body (local Z)
    rest = {"UpperArm.L": (0, 0, A), "UpperArm.R": (0, 0, -A), "LowerArm.L": (8, 0, 0), "LowerArm.R": (8, 0, 0)}
    acts = []
    # Idle: breathing and a gentle sway, 2.4 s
    acts.append(action(rig, "Idle", [
        (1, {**rest, "Spine": (0, 0, 0), "Chest": (1, 0, 0), "Head": (0, 0, 0)}),
        (31, {**rest, "Spine": (1.5, 1, 0), "Chest": (2.5, 0, 0), "Head": (-2, 3, 0), "UpperArm.L": (2, 0, A + 1), "UpperArm.R": (2, 0, -A - 1)}),
        (61, {**rest, "Spine": (0, 0, 0), "Chest": (1, 0, 0), "Head": (0, 0, 0)}),
    ]))
    # Walk: one cycle in 1.04 s; Unity moves her forward at about 1.2 m/s
    def walk(ph):  # ph 0..1
        s = math.sin(2 * math.pi * ph)
        c = math.cos(2 * math.pi * ph)
        knee_l = -8 - 45 * max(0.0, math.sin(2 * math.pi * (ph - 0.2)))
        knee_r = -8 - 45 * max(0.0, math.sin(2 * math.pi * (ph + 0.3)))
        return {
            "UpperLeg.L": (24 * s, 0, 0), "UpperLeg.R": (-24 * s, 0, 0),
            "LowerLeg.L": (knee_l, 0, 0), "LowerLeg.R": (knee_r, 0, 0),
            "Foot.L": (-8 * s, 0, 0), "Foot.R": (8 * s, 0, 0),
            "UpperArm.L": (-20 * s, 0, A), "UpperArm.R": (20 * s, 0, -A),
            "LowerArm.L": (18 + 8 * max(0, -s), 0, 0), "LowerArm.R": (18 + 8 * max(0, s), 0, 0),
            "Spine": (3, 5 * s, 0), "Chest": (0, -7 * s, 0), "Head": (-2, 2 * s, 0), "Hips": (0, -4 * s, 2 * c),
        }
    acts.append(action(rig, "Walk", [(1 + i * 3.25, walk(i / 8)) for i in range(9)]))
    # Sit: on the sofa or in the rover; hips sit at the seat anchor
    sit = {"UpperLeg.L": (88, 0, -4), "UpperLeg.R": (88, 0, 4), "LowerLeg.L": (-88, 0, 0), "LowerLeg.R": (-88, 0, 0),
           "Foot.L": (5, 0, 0), "Foot.R": (5, 0, 0), "Spine": (-4, 0, 0),
           "UpperArm.L": (22, 0, A), "UpperArm.R": (22, 0, -A), "LowerArm.L": (38, 0, 0), "LowerArm.R": (38, 0, 0)}
    acts.append(action(rig, "Sit", [(1, sit), (31, {**sit, "Chest": (2, 0, 0), "Head": (-3, 4, 0)}), (61, sit)]))
    # Drive: seated, left hand on the stick, looking ahead
    drive = {**sit, "UpperArm.L": (40, 0, 4), "LowerArm.L": (45, 0, 0), "UpperArm.R": (30, 0, -10), "LowerArm.R": (50, 0, 0), "Head": (-6, 0, 0)}
    acts.append(action(rig, "Drive", [(1, drive), (26, {**drive, "Head": (-6, 6, 0)}), (51, {**drive, "Head": (-6, -4, 0)}), (76, drive)]))
    # Grab: reach up to the key hook with the right hand, then bring it down (keys attach at frame 14)
    reach = {**rest, "UpperArm.R": (95, 0, -14), "LowerArm.R": (20, 0, 0), "Hand.R": (-10, 0, 0), "Spine": (2, -8, 0), "Head": (-12, -8, 0)}
    acts.append(action(rig, "Grab", [(1, rest), (12, reach), (17, reach), (30, {**rest, "LowerArm.R": (60, 0, 0), "UpperArm.R": (20, 0, -A)}), (40, rest)], loop=False))
    # PutOnHelmet: both arms over the head (frames 1-16), helmet drops on (16-30), arms back down (30-42)
    up = {"UpperArm.L": (160, 0, 18), "UpperArm.R": (160, 0, -18), "LowerArm.L": (40, 0, 0), "LowerArm.R": (40, 0, 0), "Head": (-6, 0, 0), "Spine": (-3, 0, 0)}
    acts.append(action(rig, "PutOnHelmet", [(1, rest), (16, up), (24, {**up, "UpperArm.L": (150, 0, 25), "UpperArm.R": (150, 0, -25)}), (32, {**rest, "LowerArm.L": (30, 0, 0), "LowerArm.R": (30, 0, 0)}), (42, rest)], loop=False))
    # Wave hello
    wave_up = {**rest, "UpperArm.R": (10, 0, -150), "LowerArm.R": (25, 0, 0)}
    acts.append(action(rig, "Wave", [(1, rest), (10, wave_up), (16, {**wave_up, "LowerArm.R": (25, 0, 35)}), (22, wave_up), (28, {**wave_up, "LowerArm.R": (25, 0, 35)}), (34, wave_up), (44, rest)], loop=False))
    rig.animation_data.action = bpy.data.actions["Idle"]
    return acts


def build():
    reset()
    M = materials()
    b = body(M)
    t = trims(M)
    bg = boots_and_gloves(M)
    hd, hc = head(M)
    hr = hair(M, hc)
    pack, helmet, keys = props(M)
    rig = armature()
    # join the rigid pieces per bone so Unity gets few objects
    def join(objs, name):
        active(objs[0])
        for o in objs:
            o.select_set(True)
        bpy.ops.object.join()
        o = bpy.context.active_object
        o.name = name
        return o
    head_obj = join(hd + hr, "HeadAndHair")
    # a slightly bigger head reads friendlier at phone size
    piv = head_obj.matrix_world.inverted() @ Vector((0, 0, 1.45))      # neck, in the object's own space
    head_obj.data.transform(Matrix.Translation(piv) @ Matrix.Scale(HEAD_SCALE, 4) @ Matrix.Translation(-piv))
    rigid = [(head_obj, "Head")]
    by_side = {"L": [], "R": []}
    for o in bg:
        side = o.name.split(".")[-1]
        by_side[side].append(o)
    for s in ("L", "R"):
        boots = [o for o in by_side[s] if not o.name.startswith(("Glove", "Thumb"))]
        gloves = [o for o in by_side[s] if o.name.startswith(("Glove", "Thumb"))]
        rigid.append((join(boots, f"Boot.{s}"), f"Foot.{s}"))
        rigid.append((join(gloves, f"Glove.{s}"), f"Hand.{s}"))
    trim_parts = {"Chest": [o for o in t if o.name in ("Collar", "ChestPatch", "ChestMoon")], "Hips": [o for o in t if o.name == "Belt"]}
    for s in ("L", "R"):
        trim_parts[f"LowerLeg.{s}"] = [o for o in t if o.name == f"KneePad.{s}"]
        trim_parts[f"LowerArm.{s}"] = [o for o in t if o.name == f"Cuff.{s}"]
        trim_parts[f"UpperArm.{s}"] = [o for o in t if o.name == f"ArmPatch.{s}"]
    for bone, objs in trim_parts.items():
        if objs:
            rigid.append((join(objs, f"Trim_{bone}"), bone))
    rigid += [(pack, "Chest"), (helmet, "Head"), (keys, "Hand.R")]
    bind(rig, b, rigid)
    front = anchor("ANCHOR_front", (0, -1.0, 0.0), 0)      # Unity reads her facing from this
    front.parent = rig
    build_actions(rig)
    bpy.context.scene.render.fps = FPS
    return rig


def preview(out_dir, rig):
    sun = bpy.data.objects.new("Sun", bpy.data.lights.new("Sun", "SUN"))
    sun.data.energy = 4
    sun.rotation_euler = (math.radians(50), 0, math.radians(-30))
    link(sun)
    fill = bpy.data.objects.new("Fill", bpy.data.lights.new("Fill", "AREA"))
    fill.data.energy = 60; fill.data.size = 2
    fill.location = (-1.5, -2.0, 1.6); fill.rotation_euler = (math.radians(70), 0, math.radians(-35))
    link(fill)
    box("PreviewGround", (10, 10, 0.1), (0, 0, -0.05), pbr("MR_FloorParquet", (1, 1, 1)))
    for n in ("Helmet", "Backpack", "HandKeys"):
        o = bpy.data.objects[n]
        o.hide_render = True
        for c in o.children_recursive:
            c.hide_render = True
    os.makedirs(out_dir, exist_ok=True)
    sc = bpy.context.scene
    sc.frame_set(1)
    render(os.path.join(out_dir, "girl_front.png"), (0.9, -2.6, 1.25), (0, 0, 0.95), lens=50, world=(0.05, 0.05, 0.06), samples=32, res=(700, 900))
    render(os.path.join(out_dir, "girl_face.png"), (0.25, -0.75, 1.62), (0, 0, 1.57), lens=60, world=(0.05, 0.05, 0.06), samples=32, res=(700, 700))
    rig.animation_data.action = bpy.data.actions["Walk"]
    sc.frame_set(7)
    for n in ("Helmet", "Backpack"):
        o = bpy.data.objects[n]
        o.hide_render = False
        for c in o.children_recursive:
            c.hide_render = False
    render(os.path.join(out_dir, "girl_suited_walk.png"), (2.0, -1.6, 1.3), (0, 0, 0.9), lens=50, world=(0.05, 0.05, 0.06), samples=32, res=(700, 900))


if __name__ == "__main__":
    rig = build()
    export("Girl", armature_anim=True)
    if "--render" in sys.argv:
        preview(sys.argv[sys.argv.index("--render") + 1], rig)
