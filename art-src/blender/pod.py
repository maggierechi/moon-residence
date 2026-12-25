"""The pod: a small domed lunar home, inside and out.

Run:  blender -b --factory-startup -P art-src/blender/pod.py [-- --render out.png]

Layout (angles are degrees around the room centre, 0 = +X, 90 = +Y):
  door / airlock  -90      helmet stand -62, key hook -112
  living room     -40..60  sofa 20, lounge chair -22, window -38
  bedroom          70..125 bed 100, skylight above it (Earth is high in the sky here)
  grow shelf       140
  kitchen         165..245 counter along the wall, window 200, fridge 247, table 205
"""
import sys, os, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *

R = 4.0        # inner radius
H = 2.5        # straight wall height
D = 1.45       # dome rise
T = 0.22       # shell thickness
TOP = H + D


def dome_z(r):
    if r >= R:
        return H
    return H + D * math.sqrt(max(0.0, 1 - (r / R) ** 2))


def shell():
    """Wall + dome, normals facing in; solidify outward with a second material for the outside."""
    inner = pbr("MR_PodWallInner", (0.93, 0.93, 0.92), rough=0.8, tex="beige_wall_001", tiling=(0.5, 0.5),
                diff=False, normal_strength=0.35)
    outer = pbr("MR_PodShellOuter", (0.86, 0.86, 0.84), rough=0.75, tex="waffle_pique_cotton", tiling=(1.5, 1.5),
                diff=False, normal_strength=1.2)
    bm = bmesh.new()
    prof = [(R, 0.0)]
    for i in range(1, 6):
        prof.append((R, H * i / 5))
    for i in range(1, 19):
        a = math.radians(90 * i / 18)
        prof.append((R * math.cos(a) if i < 18 else 0.0, H + D * math.sin(a)))
    verts = [bm.verts.new((x, 0, z)) for x, z in prof]
    for a, b in zip(verts, verts[1:]):
        bm.edges.new((a, b))
    bmesh.ops.spin(bm, geom=bm.verts[:] + bm.edges[:], cent=(0, 0, 0), axis=(0, 0, 1), angle=math.radians(360),
                   steps=72, use_merge=True)
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-4)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    for f in bm.faces:            # point normals to the inside
        if f.normal.dot(f.calc_center_median()) > 0:
            f.normal_flip()
    o = mesh_obj("PodShell", bm, inner, smooth=True)
    o.data.materials.append(outer)
    s = o.modifiers.new("Solid", "SOLIDIFY")
    s.thickness = T
    s.offset = 1.0           # grow along the normal's opposite side is offset -1; normals point in, so +1 grows... outward check below
    s.offset = -1.0
    s.material_offset = 1
    s.use_even_offset = True
    apply_mods(o)
    uv_cube(o, 1.0)
    return o


def cut(target, cutter):
    m = target.modifiers.new("Cut", "BOOLEAN")
    m.operation = "DIFFERENCE"
    m.object = cutter
    m.solver = "EXACT"
    apply_mods(target)
    bpy.data.objects.remove(cutter, do_unlink=True)


def rounded_box(name, w, d, h, r, loc, rot_z, mat=None):
    o = box(name, (w, d, h), loc, mat)
    o.rotation_euler = (0, 0, rot_z)
    b = o.modifiers.new("B", "BEVEL")
    b.width = r
    b.segments = 10
    b.affect = "EDGES"
    b.limit_method = "ANGLE"
    b.angle_limit = math.radians(30)
    return o


def window(shell_obj, deg, zc, w=1.5, h=1.0, name="Window"):
    frame_m = pbr("MR_WindowFrame", (0.2, 0.21, 0.23), rough=0.35, metal=0.8)
    glass_m = pbr("MR_Glass", (0.6, 0.7, 0.8), rough=0.03, alpha=0.18)
    c = polar(R + T / 2, deg, zc)
    # cutter: a box whose depth goes through the wall; rotated so its depth axis is radial
    cutter = box(name + "_cut", (w, 1.2, h), c)
    cutter.rotation_euler = (0, 0, math.radians(deg - 90))
    b = cutter.modifiers.new("B", "BEVEL")
    b.width = 0.28
    b.segments = 8
    b.limit_method = "ANGLE"
    b.angle_limit = math.radians(60)
    apply_mods(cutter)
    cut(shell_obj, cutter)
    # frame: outer rounded box minus inner
    fr = box(name + "Frame", (w + 0.16, T + 0.1, h + 0.16), c, frame_m)
    fr.rotation_euler = cutter.rotation_euler if False else (0, 0, math.radians(deg - 90))
    b = fr.modifiers.new("B", "BEVEL"); b.width = 0.32; b.segments = 8; b.limit_method = "ANGLE"; b.angle_limit = math.radians(60)
    apply_mods(fr)
    inner = box(name + "_fcut", (w - 0.02, 1.0, h - 0.02), c)
    inner.rotation_euler = (0, 0, math.radians(deg - 90))
    b = inner.modifiers.new("B", "BEVEL"); b.width = 0.27; b.segments = 8; b.limit_method = "ANGLE"; b.angle_limit = math.radians(60)
    apply_mods(inner)
    cut(fr, inner)
    gl = box(name + "Glass", (w - 0.02, 0.02, h - 0.02), polar(R + 0.04, deg, zc), glass_m)
    gl.rotation_euler = (0, 0, math.radians(deg - 90))
    b = gl.modifiers.new("B", "BEVEL"); b.width = 0.27; b.segments = 8; b.limit_method = "ANGLE"; b.angle_limit = math.radians(60)
    apply_mods(gl)
    # a deep sill on the inside
    sill = box(name + "Sill", (w + 0.1, 0.22, 0.05), polar(R - 0.08, deg, zc - h / 2 - 0.05), pbr("MR_WoodLight", (1, 1, 1), 0.55, tex="ash_veneer", tiling=(1, 1)), bev=0.012)
    sill.rotation_euler = (0, 0, math.radians(deg - 90))
    return fr


def skylight(shell_obj, r, deg):
    frame_m = pbr("MR_WindowFrame", (0.2, 0.21, 0.23), rough=0.35, metal=0.8)
    glass_m = pbr("MR_Glass", (0.6, 0.7, 0.8), rough=0.03, alpha=0.18)
    p = polar(r, deg, 0)
    z = dome_z(r)
    cutter = cylinder("Sky_cut", 0.62, 2.0, (p.x, p.y, z), verts=48)
    # tilt the cutter to follow the dome normal
    n = Vector((p.x / R ** 2, p.y / R ** 2, (z - H) / D ** 2)).normalized()
    cutter.rotation_euler = n.to_track_quat("Z", "Y").to_euler()
    cut(shell_obj, cutter)
    ring = torus("SkylightFrame", 0.66, 0.06, (p.x, p.y, z), frame_m, rot=n.to_track_quat("Z", "Y").to_euler())
    gl = cylinder("SkylightGlass", 0.64, 0.02, (p.x, p.y, z + 0.1), glass_m, verts=48, rot=n.to_track_quat("Z", "Y").to_euler())
    return ring


def door(shell_obj, deg):
    frame_m = pbr("MR_DoorFrame", (0.22, 0.23, 0.26), rough=0.4, metal=0.7)
    door_m = pbr("MR_DoorPanel", (0.9, 0.9, 0.92), rough=0.45, metal=0.1)
    accent = pbr("MR_Lavender", (0.62, 0.52, 0.86), rough=0.4)
    glass_m = pbr("MR_Glass", (0.6, 0.7, 0.8), rough=0.03, alpha=0.18)
    rz = math.radians(deg - 90)
    w, h = 1.1, 2.1
    cutter = box("Door_cut", (w, 1.4, h), polar(R + T / 2, deg, h / 2 + 0.02))
    cutter.rotation_euler = (0, 0, rz)
    b = cutter.modifiers.new("B", "BEVEL"); b.width = 0.4; b.segments = 10; b.limit_method = "ANGLE"; b.angle_limit = math.radians(60)
    apply_mods(cutter)
    # keep the bottom square: re-flatten by cutting only above the floor is fine; the bevel rounds the top
    cut(shell_obj, cutter)
    fr = box("DoorFrame", (w + 0.24, T + 0.14, h + 0.14), polar(R + T / 2, deg, h / 2 + 0.06), frame_m)
    fr.rotation_euler = (0, 0, rz)
    b = fr.modifiers.new("B", "BEVEL"); b.width = 0.44; b.segments = 10; b.limit_method = "ANGLE"; b.angle_limit = math.radians(60)
    apply_mods(fr)
    inner = box("DoorFrame_cut", (w - 0.02, 1.2, h - 0.02), polar(R + T / 2, deg, h / 2 + 0.02))
    inner.rotation_euler = (0, 0, rz)
    b = inner.modifiers.new("B", "BEVEL"); b.width = 0.39; b.segments = 10; b.limit_method = "ANGLE"; b.angle_limit = math.radians(60)
    apply_mods(inner)
    cut(fr, inner)
    # the sliding panel (Unity slides it along its local X)
    panel = box("Door", (w + 0.1, 0.07, h + 0.05), polar(R + 0.07, deg, h / 2 + 0.02), door_m, bev=0.02)
    panel.rotation_euler = (0, 0, rz)
    stripe = box("DoorStripe", (w + 0.11, 0.075, 0.08), (0, 0, 0.35), accent, parent=panel)
    port = cylinder("DoorPortGlass", 0.18, 0.08, (0, 0, 0.45), glass_m, verts=32, rot=(math.radians(90), 0, 0), parent=panel)
    port_ring = torus("DoorPortRing", 0.19, 0.025, (0, 0, 0.45), frame_m, rot=(math.radians(90), 0, 0), parent=panel)
    handle = box("DoorHandle", (0.04, 0.06, 0.35), (-0.42, -0.05, 0.0), frame_m, bev=0.015, parent=panel)
    # control panel by the door
    cp = box("DoorPad", (0.16, 0.04, 0.24), polar(R - 0.02, deg + 11, 1.25), frame_m, bev=0.01)
    cp.rotation_euler = (0, 0, math.radians(deg + 11 - 90))
    led = box("DoorPadLight", (0.1, 0.01, 0.06), (0, -0.025, 0.05), pbr("MR_LedGreen", (0.2, 1, 0.5), 0.3, emission=(0.2, 1, 0.5), emit=4), parent=cp)
    # airlock tunnel outside
    tun_m = pbr("MR_PodShellOuter", (0.82, 0.82, 0.8))
    tdir = polar(1, deg)
    bm = bmesh.new()
    bmesh.ops.create_cone(bm, cap_ends=False, segments=40, radius1=1.05, radius2=1.05, depth=2.3)
    tunnel = mesh_obj("Airlock", bm, tun_m)
    tunnel.location = tuple(tdir * (R + 1.3) + Vector((0, 0, 1.05)))
    tunnel.rotation_euler = (math.radians(90), 0, rz)
    tunnel.modifiers.new("S", "SOLIDIFY").thickness = 0.12
    apply_mods(tunnel)
    uv_cube(tunnel)
    bm = bmesh.new()
    bmesh.ops.create_cone(bm, cap_ends=False, segments=40, radius1=0.98, radius2=0.98, depth=2.3)
    for f in bm.faces:
        f.normal_flip()
    inner_t = mesh_obj("AirlockInside", bm, pbr("MR_AirlockInside", (0.32, 0.33, 0.36), rough=0.6, metal=0.3))
    inner_t.location = tunnel.location
    inner_t.rotation_euler = tunnel.rotation_euler
    floor_t = box("AirlockFloor", (1.2, 2.3, 0.04), tuple(tdir * (R + 1.3) + Vector((0, 0, 0.12))), pbr("MR_DarkMetal", (0.12, 0.12, 0.13), rough=0.3, metal=0.9))
    floor_t.rotation_euler = (0, 0, rz)
    cap = cylinder("AirlockHatch", 0.75, 0.08, tuple(tdir * (R + 2.42) + Vector((0, 0, 1.0))), door_m, verts=40,
                   rot=(math.radians(90), 0, rz), bev=0.02)
    rim = torus("AirlockRim", 1.05, 0.07, tuple(tdir * (R + 2.4) + Vector((0, 0, 1.05))), frame_m, rot=(math.radians(90), 0, rz))
    hs = box("AirlockStripe", (0.08, 2.2, 0.5), tuple(tdir * (R + 1.2) + Vector((0, 0, 2.05))), accent)
    hs.rotation_euler = (0, 0, rz)
    anchor("ANCHOR_door_open", tuple(Vector(panel.location) + polar(1.15, deg + 90)), deg)
    anchor("ANCHOR_outside", tuple(tdir * (R + 3.6)), deg)
    return panel


def floor_and_trim():
    floor_m = pbr("MR_FloorParquet", (1, 1, 1), 0.6, tex="herringbone_parquet", tiling=(0.45, 0.45),
                  tint=(0.9, 0.86, 0.82), rough_mul=2.3)
    trim_m = pbr("MR_Trim", (0.9, 0.9, 0.88), rough=0.5)
    bm = bmesh.new()
    bmesh.ops.create_circle(bm, cap_ends=True, segments=96, radius=R + 0.02)
    fl = mesh_obj("Floor", bm, floor_m, smooth=False)
    uv_cube(fl)
    # baseboard
    bm = bmesh.new()
    bmesh.ops.create_cone(bm, cap_ends=False, segments=96, radius1=R - 0.015, radius2=R - 0.015, depth=0.1)
    bb = mesh_obj("Baseboard", bm, trim_m)
    bb.location = (0, 0, 0.05)
    # LED cove ring where the dome starts
    cove_m = pbr("MR_LedWarm", (1.0, 0.86, 0.68), 0.4, emission=(1.0, 0.8, 0.6), emit=6)
    torus("CoveLight", R - 0.09, 0.025, (0, 0, H - 0.02), cove_m, major=96, minor=8)
    shelf = torus("CoveShelf", R - 0.06, 0.05, (0, 0, H - 0.07), trim_m, major=96, minor=8)
    shelf.scale = (1, 1, 0.6)
    # vertical ribs, skipping openings
    rib_m = pbr("MR_Rib", (0.78, 0.78, 0.76), rough=0.5)
    for deg in range(0, 360, 30):
        d = (deg + 15) % 360
        if any(abs(((d - a + 180) % 360) - 180) < 14 for a in (-90 % 360, -38 % 360, 200, 20, 100)):
            continue
        r = box(f"Rib_{d}", (0.08, 0.06, H - 0.15), polar(R - 0.03, d, (H - 0.15) / 2 + 0.1), rib_m, bev=0.02)
        r.rotation_euler = (0, 0, math.radians(d - 90))
    # arches up the dome to a hub ring around the lamp
    for k, a in enumerate(range(15, 375, 60)):
        pts = []
        for i in range(12):
            r = (R - 0.06) - (R - 0.5) * i / 11
            pts.append(polar(r, a, dome_z(r) - 0.035))
        cu = bpy.data.curves.new(f"Arch{k}", "CURVE"); cu.dimensions = "3D"
        sp = cu.splines.new("POLY"); sp.points.add(len(pts) - 1)
        for i, p in enumerate(pts):
            sp.points[i].co = (p.x, p.y, p.z, 1)
        cu.bevel_depth = 0.035; cu.bevel_resolution = 2; cu.use_fill_caps = True
        ob = bpy.data.objects.new(f"Arch{k}", cu); link(ob); active(ob)
        bpy.ops.object.convert(target="MESH")
        assign(bpy.context.active_object, rib_m)
    torus("DomeHub", 0.5, 0.05, (0, 0, dome_z(0.5) - 0.04), rib_m, major=48, minor=8)
    return fl


def rug(deg, r, radius):
    m = pbr("MR_Rug", (0.86, 0.82, 0.76), 0.95, tex="wool_boucle", tiling=(1.2, 1.2), diff=False, normal_strength=1.5)
    edge = pbr("MR_RugEdge", (0.55, 0.47, 0.72), 0.9, tex="wool_boucle", tiling=(1.2, 1.2), diff=False)
    p = polar(r, deg, 0.004)
    o = cylinder("Rug", radius, 0.012, (p.x, p.y, 0.006), m, verts=72)
    e = torus("RugEdge", radius - 0.02, 0.03, (p.x, p.y, 0.01), edge, major=72, minor=6)
    e.scale = (1, 1, 0.35)
    return o


def bed(deg):
    frame_m = pbr("MR_WoodLight", (1, 1, 1), 0.55, tex="ash_veneer")
    sheet = pbr("MR_Sheets", (0.95, 0.94, 0.92), 0.95, tex="rough_linen", tiling=(1.5, 1.5), diff=False)
    duvet = pbr("MR_Duvet", (0.66, 0.6, 0.86), 0.95, tex="knitted_fleece", tiling=(1.2, 1.2), diff=False, normal_strength=1.4)
    pillow = pbr("MR_Pillow", (0.97, 0.96, 0.94), 0.95, tex="rough_linen", tiling=(2, 2), diff=False)
    root = anchor("Bed", polar(R - 1.2, deg), deg - 90)
    L, W = 2.05, 1.45
    box("BedFrame", (W + 0.08, L, 0.28), (0, 0, 0.14), frame_m, bev=0.03, parent=root)
    box("Headboard", (W + 0.1, 0.08, 0.75), (0, L / 2 - 0.02, 0.62), frame_m, bev=0.03, parent=root)
    box("Mattress", (W, L - 0.12, 0.22), (0, -0.02, 0.39), sheet, bev=0.07, parent=root, segments=5)
    d = box("DuvetMain", (W + 0.06, L * 0.62, 0.1), (0, -L * 0.18, 0.52), duvet, bev=0.05, parent=root, segments=5)
    fold = box("DuvetFold", (W + 0.07, 0.22, 0.12), (0, L * 0.12, 0.53), sheet, bev=0.05, parent=root, segments=5)
    for i, x in enumerate((-0.36, 0.36)):
        p = sphere(f"Pillow{i}", 0.5, (x, L / 2 - 0.3, 0.6), pillow, scale=(0.62, 0.32, 0.16), parent=root)
    throw = box("Throw", (W + 0.08, 0.45, 0.03), (0, -L / 2 + 0.35, 0.585), pbr("MR_Throw", (0.95, 0.9, 0.8), 0.95, tex="knitted_fleece", tiling=(1.5, 1.5), diff=False), bev=0.012, parent=root)
    anchor("ANCHOR_bed", polar(R - 2.55, deg), deg + 90)
    return root


def kitchen(start=168, end=242):
    cab_m = pbr("MR_Cabinet", (0.94, 0.94, 0.92), rough=0.4)
    top_m = pbr("MR_Counter", (1, 1, 1), 0.3, tex="terrazzo_tiles", tiling=(1.2, 1.2))
    dark = pbr("MR_DarkMetal", (0.12, 0.12, 0.13), rough=0.3, metal=0.9)
    steel = pbr("MR_Steel", (0.75, 0.75, 0.76), rough=0.25, metal=1.0)
    hob = pbr("MR_Hob", (0.03, 0.03, 0.035), rough=0.08)
    hob_ring = pbr("MR_HobRing", (0.3, 0.05, 0.02), rough=0.3, emission=(1, 0.15, 0.05), emit=1.5)
    accent = pbr("MR_Lavender", (0.62, 0.52, 0.86), rough=0.4)
    n = 7
    step = (end - start) / n
    for i in range(n):
        a = start + step * (i + 0.5)
        chord = 2 * (R - 0.33) * math.sin(math.radians(step / 2)) + 0.02
        c = box(f"Cabinet{i}", (chord, 0.6, 0.86), polar(R - 0.36, a, 0.45), cab_m, bev=0.01)
        c.rotation_euler = (0, 0, math.radians(a - 90))
        # door seam + handle
        hd = box(f"Handle{i}", (chord * 0.5, 0.025, 0.02), (0, -0.31, 0.33), steel, bev=0.008, parent=c)
        kick = box(f"Kick{i}", (chord, 0.55, 0.08), (0, 0.04, -0.42), dark, parent=c)
        t = box(f"Counter{i}", (chord + 0.01, 0.66, 0.04), polar(R - 0.34, a, 0.9), top_m, bev=0.008)
        t.rotation_euler = (0, 0, math.radians(a - 90))
    # sink and hob on the counter
    a_s = start + step * 1.5
    s = box("Sink", (0.5, 0.38, 0.02), polar(R - 0.38, a_s, 0.925), steel, bev=0.01)
    s.rotation_euler = (0, 0, math.radians(a_s - 90))
    tap = cylinder("Tap", 0.018, 0.32, polar(R - 0.12, a_s, 1.08), steel)
    spout = cylinder("TapSpout", 0.015, 0.22, polar(R - 0.22, a_s, 1.23), steel, rot=(math.radians(90), 0, math.radians(a_s - 90)))
    a_h = start + step * 4.5
    h = box("Hob", (0.58, 0.5, 0.012), polar(R - 0.36, a_h, 0.925), hob, bev=0.005)
    h.rotation_euler = (0, 0, math.radians(a_h - 90))
    for j, (x, y, rr) in enumerate([(-0.14, 0.1, 0.09), (0.14, 0.1, 0.07), (-0.14, -0.12, 0.07), (0.14, -0.12, 0.09)]):
        torus(f"HobRing{j}", rr, 0.006, (x, y, 0.008), hob_ring, major=32, minor=4, parent=h)
    # open shelf with a few things on it
    sh_m = pbr("MR_WoodLight", (1, 1, 1), 0.55, tex="ash_veneer")
    for i in range(2):
        a = start + step * (2.0 + i * 3.0)
        sh = box(f"KitchenShelf{i}", (1.3, 0.26, 0.04), polar(R - 0.15, a, 1.62), sh_m, bev=0.008)
        sh.rotation_euler = (0, 0, math.radians(a - 90))
    # fridge
    a_f = end + 6
    fr = box("Fridge", (0.72, 0.68, 1.95), polar(R - 0.42, a_f, 0.99), cab_m, bev=0.025)
    fr.rotation_euler = (0, 0, math.radians(a_f - 90))
    box("FridgeHandle", (0.03, 0.05, 0.7), (-0.3, -0.36, 0.25), steel, bev=0.01, parent=fr)
    box("FridgeSeam", (0.72, 0.005, 0.01), (0, -0.342, 0.35), dark, parent=fr)
    box("FridgeStripe", (0.722, 0.682, 0.06), (0, 0, 0.82), accent, parent=fr)
    anchor("ANCHOR_kitchen", polar(R - 1.35, start + step * 3.5), start + step * 3.5 + 90)
    return a_s, a_h


def dining(deg, r):
    top_m = pbr("MR_Counter", (1, 1, 1), 0.3, tex="terrazzo_tiles", tiling=(1.2, 1.2))
    steel = pbr("MR_Steel", (0.75, 0.75, 0.76), rough=0.25, metal=1.0)
    p = polar(r, deg)
    t = cylinder("DiningTop", 0.42, 0.035, (p.x, p.y, 0.74), top_m, verts=48, bev=0.01)
    cylinder("DiningLeg", 0.035, 0.72, (p.x, p.y, 0.37), steel)
    cylinder("DiningFoot", 0.22, 0.02, (p.x, p.y, 0.01), steel, verts=32)
    stool = import_ph("metal_stool_02", "Stool0", max_tris=2500)
    for i, off in enumerate((-55, 55)):
        s = stool if i == 0 else duplicate(stool, "Stool1")
        q = p + polar(0.62, deg + off + 180)
        place(s, (q.x, q.y, 0), deg + off)
    return t


def grow_shelf(deg):
    shelf = import_ph("wooden_display_shelves_01", "GrowShelf")
    p = polar(R - 0.3, deg)
    place(shelf, (p.x, p.y, 0), deg)          # its long side is along local Y
    grow = pbr("MR_GrowLight", (1, 0.4, 0.85), 0.4, emission=(1.0, 0.35, 0.8), emit=8)
    plant = import_ph("potted_plant_04", "Herb0", keep=lambda n: not n.endswith("ground"), max_tris=1500)
    k = 0
    for i, z in enumerate((0.42, 0.82, 1.22)):
        bar = box(f"GrowBar{i}", (0.03, 0.9, 0.015), (0, 0, 0), grow)
        bar.parent = shelf
        bar.location = (0.0, 0.0, z + 0.34)
        for j, y in enumerate((-0.3, 0.05, 0.33)):
            h = plant if k == 0 else duplicate(plant, f"Herb{k}")
            h.parent = shelf
            h.location = (0.0, y, z)
            h.rotation_euler = (0, 0, k * 1.7)
            h.scale = (1.15, 1.15, 1.15)
            k += 1
    anchor("ANCHOR_plants", polar(R - 1.3, deg), deg + 90)
    anchor("LIGHT_grow", polar(R - 0.7, deg, 1.0), deg)
    return shelf


def living():
    sofa = import_ph("sofa_02", "Sofa")
    p = polar(R - 0.62, 20)
    place(sofa, (p.x, p.y, 0), 20 + 90)          # this model's front faces +Y
    assign(sofa, pbr("MR_SofaFabric", (0.56, 0.64, 0.56), 0.95, tex="wool_boucle", tiling=(5, 5), diff=False, normal_strength=1.3))
    pil = import_ph("throw_pillows_01", "Pillows")
    q = polar(R - 0.75, 20)
    place(pil, (q.x, q.y, 0.42), 20 + 90)
    table = import_ph("modern_coffee_table_01", "CoffeeTable")
    q = polar(2.25, 20)
    place(table, (q.x, q.y, 0), 20)
    vase = import_ph("ceramic_vase_01", "Vase", max_tris=1500)
    place(vase, (q.x + 0.12, q.y - 0.1, 0.39), 0, 0.7)
    chair = import_ph("mid_century_lounge_chair", "LoungeChair")
    q = polar(2.95, -22)
    place(chair, (q.x, q.y, 0), -22 - 90 + 20)    # front faces -Y
    side = import_ph("side_table_01", "SideTable")
    q = polar(R - 0.5, 52)
    place(side, (q.x, q.y, 0), 52 - 90)
    plant = import_ph("anthurium_botany_01", "Anthurium", keep=lambda n: n.endswith("_b"), max_tris=5000)
    place(plant, (q.x, q.y, 0.55), 0, 0.55)
    big = import_ph("calathea_orbifolia_01", "Calathea", keep=lambda n: n.endswith("_b"))
    q = polar(R - 0.55, -8)
    place(big, (q.x, q.y, 0), 30, 1.0)
    poster = pbr("MR_PosterMoon", (1, 1, 1), 0.6, image=os.path.join(GENERATED, "poster_moonphases.png"))
    frame_m = pbr("MR_PosterFrame", (0.08, 0.08, 0.09), 0.4)
    q = polar(R - 0.06, 20, 1.62)
    fr = box("PosterFrame", (0.66, 0.035, 0.88), tuple(q), frame_m, bev=0.008)
    fr.rotation_euler = (0, 0, math.radians(20 - 90))
    bm = bmesh.new()
    bmesh.ops.create_grid(bm, x_segments=1, y_segments=1, size=0.5)
    bmesh.ops.scale(bm, vec=(0.6, 0.82, 1), verts=bm.verts)
    bmesh.ops.rotate(bm, cent=(0, 0, 0), matrix=Matrix.Rotation(math.radians(90), 3, "X"), verts=bm.verts)
    pl = mesh_obj("Poster", bm, poster, smooth=False)
    pl.data.uv_layers.new(name="UVMap")
    for loop in pl.data.loops:
        co = pl.data.vertices[loop.vertex_index].co
        pl.data.uv_layers[0].data[loop.index].uv = (co.x / 0.6 + 0.5, co.z / 0.82 + 0.5)
    pl.parent = fr
    pl.location = (0, -0.02, 0)
    rug(20, 2.15, 1.35)
    anchor("ANCHOR_sofa", polar(2.75, 20), 20 + 90)   # where she sits, facing the room
    anchor("ANCHOR_spawn", polar(1.4, 10), 190)


def bedroom():
    bed(100)
    ns = import_ph("side_table_01", "Nightstand")
    q = polar(R - 0.42, 76)
    place(ns, (q.x, q.y, 0), 76 - 90, 0.9)
    clock = import_ph("alarm_clock_01", "AlarmClock", max_tris=2000)
    place(clock, (q.x + 0.05, q.y, 0.5), 76 + 90, 1.0)
    photo = import_ph("standing_picture_frame_01", "FamilyPhoto")
    place(photo, (q.x - 0.12, q.y - 0.06, 0.5), 76 + 70, 1.0)
    wc = import_ph("wall_clock", "WallClock")
    q = polar(R - 0.03, 205, 1.95)
    place(wc, (q.x, q.y, q.z), 205 - 90)


def entry(door_deg=-90):
    steel = pbr("MR_Steel", (0.75, 0.75, 0.76), rough=0.25, metal=1.0)
    accent = pbr("MR_Lavender", (0.62, 0.52, 0.86), rough=0.4)
    white = pbr("MR_SuitWhite", (0.93, 0.93, 0.92), rough=0.6, tex="waffle_pique_cotton", tiling=(3, 3), tint=(0.96, 0.96, 0.95), normal_strength=0.6)
    # key hook with the rover keys
    kd = door_deg - 22
    hook = box("KeyHook", (0.36, 0.04, 0.08), polar(R - 0.03, kd, 1.38), pbr("MR_WoodLight", (1, 1, 1), 0.55, tex="ash_veneer"), bev=0.01)
    hook.rotation_euler = (0, 0, math.radians(kd - 90))
    keys = anchor("Keys", polar(R - 0.08, kd, 1.3), kd - 90)
    torus("KeyRing", 0.025, 0.004, (0, 0, 0.06), steel, major=24, minor=6, rot=(math.radians(90), 0, 0), parent=keys)
    box("KeyBlade", (0.012, 0.006, 0.06), (0.012, 0, 0.0), steel, parent=keys)
    box("KeyFob", (0.035, 0.016, 0.055), (-0.02, 0, 0.0), accent, bev=0.008, parent=keys)
    for i in range(3):
        cylinder(f"HookPeg{i}", 0.006, 0.05, (-0.12 + i * 0.12, -0.04, 0.0), steel, rot=(math.radians(90), 0, 0), parent=hook)
    anchor("ANCHOR_keys_stand", polar(R - 0.75, kd), kd + 90)
    # helmet on a stand
    hd = door_deg + 28
    p = polar(R - 0.45, hd)
    cylinder("HelmetStandBase", 0.2, 0.04, (p.x, p.y, 0.02), steel, verts=32, bev=0.01)
    cylinder("HelmetStandPole", 0.025, 1.1, (p.x, p.y, 0.57), steel)
    helmet = anchor("Helmet", (p.x, p.y, 1.14), hd - 90)
    helmet_parts(helmet)
    anchor("ANCHOR_helmet_stand", polar(R - 1.05, hd), hd + 90)
    anchor("ANCHOR_door_stand", polar(R - 0.9, door_deg), door_deg + 90)
    # boots mat
    box("DoorMat", (1.0, 0.6, 0.012), polar(R - 0.55, door_deg, 0.006), pbr("MR_Mat", (0.3, 0.29, 0.34), 0.95, tex="wool_boucle", tiling=(2, 2), diff=False)).rotation_euler = (0, 0, math.radians(door_deg - 90))


def helmet_parts(parent):
    """Clear bubble visor + white neck ring + lavender band. Origin at neck ring centre."""
    glass = pbr("MR_Visor", (0.75, 0.82, 0.9), rough=0.02, alpha=0.22)
    white = pbr("MR_HelmetWhite", (0.95, 0.95, 0.94), rough=0.35)
    accent = pbr("MR_Lavender", (0.62, 0.52, 0.86), rough=0.4)
    gold = pbr("MR_VisorGold", (1.0, 0.76, 0.35), rough=0.15, metal=1.0)
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=40, v_segments=20, radius=0.19)
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if v.co.z < -0.06], context="VERTS")
    mesh_obj("HelmetBubble", bm, glass, parent=parent).location = (0, 0, 0.13)
    torus("HelmetRing", 0.13, 0.032, (0, 0, 0.06), white, major=40, minor=10, parent=parent)
    torus("HelmetBand", 0.135, 0.012, (0, 0, 0.09), accent, major=40, minor=6, parent=parent)
    for i, side in enumerate((-1, 1)):
        cylinder(f"HelmetLamp{i}", 0.025, 0.05, (side * 0.17, 0, 0.12), white, rot=(0, math.radians(90), 0), parent=parent)


def exterior():
    berm_m = pbr("MR_Regolith", (1, 1, 1), 0.95, tex="moon_01", tiling=(0.35, 0.35), tint=(0.62, 0.6, 0.58))
    bm = bmesh.new()
    prof = []
    for i in range(13):
        t = i / 12
        prof.append((R + T + 0.02 + 2.6 * t, 0.72 * (1 - t) ** 1.6))
    verts = [bm.verts.new((x, 0, z)) for x, z in prof]
    for a, b in zip(verts, verts[1:]):
        bm.edges.new((a, b))
    bmesh.ops.spin(bm, geom=bm.verts[:] + bm.edges[:], cent=(0, 0, 0), axis=(0, 0, 1), angle=math.radians(360), steps=72, use_merge=True)
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-4)
    berm = mesh_obj("Berm", bm, berm_m)
    uv_cube(berm)
    # outdoor lamp and a little name plate by the airlock
    lamp_m = pbr("MR_LedWarm", (1.0, 0.86, 0.68), 0.4, emission=(1.0, 0.8, 0.6), emit=6)
    p = polar(R + T + 0.02, -90 + 22, 2.2)
    sphere("PorchLamp", 0.09, (p.x, p.y, p.z), lamp_m, scale=(1, 1, 0.6))
    anchor("LIGHT_porch", tuple(polar(R + 0.8, -90 + 22, 2.0)), -90)
    # antenna mast on the dome
    steel = pbr("MR_Steel", (0.75, 0.75, 0.76), rough=0.25, metal=1.0)
    p = polar(2.2, 210)
    cylinder("Mast", 0.03, 1.4, (p.x, p.y, dome_z(2.2) + 0.6), steel)
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=32, v_segments=12, radius=0.4)
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if v.co.z > -0.18], context="VERTS")
    dish = mesh_obj("Dish", bm, pbr("MR_HelmetWhite", (0.95, 0.95, 0.94), rough=0.35))
    dish.location = (p.x, p.y, dome_z(2.2) + 1.55)
    dish.rotation_euler = (math.radians(-60), 0, math.radians(30))
    for i in range(2):
        q = polar(2.9, 300 + i * 18)
        pnl = box(f"SolarPanel{i}", (1.4, 0.8, 0.03), (q.x, q.y, dome_z(2.9) + 0.22), pbr("MR_Solar", (0.05, 0.08, 0.2), 0.15, metal=0.6), bev=0.01)
        pnl.rotation_euler = (math.radians(35), 0, math.radians(300 + i * 18 + 90))


def lights():
    anchor("LIGHT_ceiling", (0, 0, 2.95))
    for i, a in enumerate(range(0, 360, 90)):
        anchor(f"LIGHT_cove{i}", polar(R - 0.4, a + 45, H - 0.15))
    anchor("ANCHOR_cam_pivot", (0, 0, 1.25))


def build():
    reset()
    sh = shell()
    window(sh, -38, 1.35, 1.5, 1.0, "WindowLiving")
    window(sh, 200, 1.55, 1.3, 0.75, "WindowKitchen")
    skylight(sh, 1.9, 108)
    door(sh, -90)
    floor_and_trim()
    living()
    bedroom()
    kitchen()
    dining(205, 2.15)
    grow_shelf(140)
    entry(-90)
    lamp = import_ph("modern_ceiling_lamp_01", "CeilingLamp")
    place(lamp, (0, 0, TOP - 0.97), 0)
    exterior()
    lights()
    return sh


def preview(out_dir):
    """Cycles stills of the inside and outside, lit roughly the way Unity will light it."""
    sc = bpy.context.scene
    def light(name, kind, loc, energy, color, size=0.2, rot=None):
        l = bpy.data.lights.new(name, kind)
        l.energy = energy
        l.color = color
        if kind == "AREA":
            l.size = size
        if kind == "POINT":
            l.shadow_soft_size = size
        o = bpy.data.objects.new(name, l)
        o.location = loc
        if rot:
            o.rotation_euler = rot
        link(o)
        return o
    sun = light("Sun", "SUN", (0, 0, 10), 4.5, (1, 0.98, 0.95), rot=(math.radians(55), 0, math.radians(-60)))
    sun.data.angle = math.radians(0.6)
    light("Ceiling", "POINT", (0, 0, 2.85), 180, (1, 0.86, 0.7), 0.2)
    for i, a in enumerate(range(0, 360, 90)):
        light(f"Cove{i}", "POINT", tuple(polar(R - 0.4, a + 45, H - 0.15)), 60, (1, 0.85, 0.68), 0.3)
    light("Grow", "POINT", tuple(polar(R - 0.7, 140, 1.0)), 25, (1, 0.4, 0.85), 0.2)
    # a chunk of regolith outside the windows
    g = box("PreviewGround", (80, 80, 0.1), (0, 0, -0.06), pbr("MR_Regolith", (1, 1, 1)))
    os.makedirs(out_dir, exist_ok=True)
    render(os.path.join(out_dir, "pod_living.png"), polar(1.9, 205, 1.45), polar(2.5, 25, 0.9), lens=20, world=(0, 0, 0))
    if os.environ.get("MR_QUICK"):
        return
    render(os.path.join(out_dir, "pod_kitchen_bed.png"), polar(1.6, 10, 1.5), polar(2.6, 165, 1.0), lens=18, world=(0, 0, 0))
    render(os.path.join(out_dir, "pod_entry.png"), polar(1.4, 80, 1.5), polar(3.2, -95, 1.0), lens=22, world=(0, 0, 0))
    render(os.path.join(out_dir, "pod_outside.png"), polar(13, -60, 3.2), (0, 0, 1.8), lens=35, world=(0, 0, 0))


if __name__ == "__main__":
    build()
    export("Pod")
    if "--render" in sys.argv:
        preview(sys.argv[sys.argv.index("--render") + 1])
