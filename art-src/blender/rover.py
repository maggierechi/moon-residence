"""The rover: an open two-seat moon buggy, inspired by the Apollo Lunar Roving Vehicle.

Forward is +Y. Unity finds parts by name:
  Steer_FL/FR/RL/RR   pivots for steering (front and rear wheels both steer, like the LRV)
  Wheel_FL/FR/RL/RR   the wheels, spun around their axle
  ANCHOR_seat_driver  where the driver sits (hips)   ANCHOR_front  a point ahead of the rover
"""
import sys, os, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *

WHEEL_R = 0.41
WHEEL_W = 0.24
TRACK = 1.83 / 2       # half of the track width
BASE = 2.29 / 2        # half the wheelbase
DECK_Z = 0.62


def wheel(name, x, y, mats):
    steel, tire, chevron, hub_m = mats
    steer = anchor("Steer_" + name, (x, y, WHEEL_R), 0)
    w = anchor("Wheel_" + name, (0, 0, 0), 0, parent=steer)
    # wire-mesh tyre: a fat ring; the normal map gives the woven look
    bm = bmesh.new()
    prof = []
    for i in range(13):
        a = math.pi * i / 12
        prof.append((WHEEL_R - 0.07 + 0.07 * math.sin(a), WHEEL_W / 2 * math.cos(a)))
    vs = [bm.verts.new((z, r, 0)) for r, z in prof]       # axle along X
    for a, b in zip(vs, vs[1:]):
        bm.edges.new((a, b))
    bmesh.ops.spin(bm, geom=bm.verts[:] + bm.edges[:], cent=(0, 0, 0), axis=(1, 0, 0), angle=math.radians(360), steps=48, use_merge=True)
    bmesh.ops.remove_doubles(bm, verts=bm.verts, dist=1e-4)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces)
    t = mesh_obj(f"Tire_{name}", bm, tire, parent=w)
    # project UVs around the tyre so the weave wraps
    me = t.data
    me.uv_layers.new(name="UVMap")
    bm = bmesh.new(); bm.from_mesh(me); uv = bm.loops.layers.uv.active
    for f in bm.faces:
        for l in f.loops:
            co = l.vert.co
            l[uv].uv = ((math.atan2(co.z, co.y) / (2 * math.pi)) * 8, co.x * 4)
    bm.to_mesh(me); bm.free()
    # titanium chevrons over half the tread
    for i in range(18):
        a = 2 * math.pi * i / 18
        c = box(f"Chev_{name}_{i}", (WHEEL_W * 0.8, 0.05, 0.012), (0, math.cos(a) * (WHEEL_R + 0.003), math.sin(a) * (WHEEL_R + 0.003)), chevron, parent=w)
        c.rotation_euler = (a - math.pi / 2, 0, 0)
    hub = cylinder(f"Hub_{name}", 0.2, WHEEL_W * 0.7, (0, 0, 0), hub_m, verts=32, rot=(0, math.radians(90), 0), bev=0.02, parent=w)
    cap = cylinder(f"HubCap_{name}", 0.08, WHEEL_W * 0.85, (0, 0, 0), steel, verts=24, rot=(0, math.radians(90), 0), bev=0.01, parent=w)
    for k in range(5):        # a few bolts so the spin reads
        a = 2 * math.pi * k / 5
        cylinder(f"Bolt_{name}_{k}", 0.018, WHEEL_W * 0.75, (0, math.cos(a) * 0.13, math.sin(a) * 0.13), steel, verts=10, rot=(0, math.radians(90), 0), parent=w)
    # suspension arm up to the chassis
    side = 1 if x > 0 else -1
    arm = cylinder(f"Arm_{name}", 0.025, 0.42, (-side * 0.21, 0, 0.12), steel, rot=(0, math.radians(60 * side), 0), parent=steer)
    return steer


def build():
    reset()
    alu = pbr("MR_Aluminium", (0.78, 0.79, 0.8), rough=0.35, metal=1.0, tex="metal_plate", tiling=(1, 1), diff=False, normal_strength=0.4)
    steel = pbr("MR_Steel", (0.75, 0.75, 0.76), rough=0.25, metal=1.0)
    dark = pbr("MR_DarkMetal", (0.12, 0.12, 0.13), rough=0.3, metal=0.9)
    tire = pbr("MR_TireMesh", (0.6, 0.6, 0.6), rough=0.4, metal=0.9, tex="metal_plate", diff=False)  # weave normal is swapped in by textures.py
    chevron = pbr("MR_Titanium", (0.55, 0.55, 0.58), rough=0.3, metal=1.0)
    lav = pbr("MR_Lavender", (0.62, 0.52, 0.86), rough=0.4)
    lav_gloss = pbr("MR_LavenderGloss", (0.62, 0.52, 0.86), rough=0.2, metal=0.2)
    seat_m = pbr("MR_SeatLeather", (0.95, 0.95, 0.94), 0.5, tex="leather_white", tiling=(2, 2), diff=False)
    gold = pbr("MR_GoldFoil", (1.0, 0.72, 0.3), rough=0.25, metal=1.0)
    screen = pbr("MR_Screen", (0.05, 0.08, 0.12), 0.1, emission=(0.35, 0.75, 1.0), emit=3)
    white = pbr("MR_HelmetWhite", (0.95, 0.95, 0.94), rough=0.35)
    light_m = pbr("MR_LedCool", (0.9, 0.95, 1.0), 0.2, emission=(0.9, 0.95, 1.0), emit=10)
    red = pbr("MR_LedRed", (1, 0.1, 0.05), 0.3, emission=(1, 0.08, 0.04), emit=6)

    root = anchor("Rover", (0, 0, 0), 0)
    # deck and frame
    deck = box("Deck", (1.22, 2.4, 0.07), (0, 0, DECK_Z), alu, bev=0.02, parent=root)
    for sx in (-1, 1):
        cylinder(f"Rail_{sx}", 0.03, 2.9, (sx * 0.64, 0, DECK_Z + 0.02), alu, rot=(math.radians(90), 0, 0), parent=root)
        cylinder(f"Crossbar_F{sx}", 0.025, 1.9, (0, sx * 1.2, DECK_Z - 0.03), alu, rot=(0, math.radians(90), 0), parent=root)
    # fenders over each wheel
    for name, x, y in (("FL", -TRACK, BASE), ("FR", TRACK, BASE), ("RL", -TRACK, -BASE), ("RR", TRACK, -BASE)):
        bm = bmesh.new()
        bmesh.ops.create_cone(bm, cap_ends=False, segments=32, radius1=WHEEL_R + 0.07, radius2=WHEEL_R + 0.07, depth=WHEEL_W + 0.08)
        bmesh.ops.delete(bm, geom=[v for v in bm.verts if v.co.y < -0.05], context="VERTS")
        f = mesh_obj(f"Fender_{name}", bm, lav_gloss, parent=root)
        f.rotation_euler = (math.radians(90), 0, math.radians(90))   # axle along X, open side down
        f.location = (x, y, WHEEL_R)
        f.modifiers.new("S", "SOLIDIFY").thickness = 0.015
        apply_mods(f)
        wheel(name, x, y, (steel, tire, chevron, dark))
    # front electronics box under gold foil, and the battery pack
    box("ForwardChassis", (1.0, 0.55, 0.32), (0, 1.0, DECK_Z + 0.2), gold, bev=0.03, parent=root)
    box("ForwardLid", (1.02, 0.57, 0.03), (0, 1.0, DECK_Z + 0.37), white, bev=0.012, parent=root)
    for sx in (-1, 1):
        hl = cylinder(f"Headlight_{sx}", 0.06, 0.06, (sx * 0.36, 1.29, DECK_Z + 0.22), dark, rot=(math.radians(90), 0, 0), bev=0.008, parent=root)
        cylinder(f"HeadlightLens_{sx}", 0.05, 0.02, (sx * 0.36, 1.32, DECK_Z + 0.22), light_m, rot=(math.radians(90), 0, 0), parent=root)
        cylinder(f"Tail_{sx}", 0.03, 0.02, (sx * 0.55, -1.32, DECK_Z + 0.1), red, rot=(math.radians(90), 0, 0), parent=root)
    # seats (two, side by side, facing +Y)
    for sx, nm in ((-0.3, "driver"), (0.3, "passenger")):
        base = box(f"Seat_{nm}", (0.5, 0.5, 0.08), (sx, 0.0, DECK_Z + 0.18), seat_m, bev=0.035, parent=root)
        back = box(f"SeatBack_{nm}", (0.5, 0.08, 0.5), (sx, -0.27, DECK_Z + 0.44), seat_m, bev=0.035, parent=root)
        back.rotation_euler = (math.radians(-12), 0, 0)
        for lx in (-0.2, 0.2):
            cylinder(f"SeatLeg_{nm}{lx}", 0.018, 0.16, (sx + lx, 0.0, DECK_Z + 0.08), alu, parent=root)
        box(f"SeatBelt_{nm}", (0.06, 0.02, 0.5), (sx, 0.1, DECK_Z + 0.42), lav, parent=root).rotation_euler = (math.radians(-12), math.radians(25), 0)
    anchor("ANCHOR_seat_driver", (-0.3, -0.02, DECK_Z + 0.24), 0, parent=root)
    anchor("ANCHOR_seat_passenger", (0.3, -0.02, DECK_Z + 0.24), 0, parent=root)
    # control console between the seats, and the T-handle
    con = box("Console", (0.28, 0.22, 0.34), (0, 0.42, DECK_Z + 0.42), white, bev=0.025, parent=root)
    con.rotation_euler = (math.radians(-20), 0, 0)
    scr = box("ConsoleScreen", (0.22, 0.012, 0.15), (0, 0.112, 0.06), screen, parent=con)
    box("ConsoleStripe", (0.285, 0.225, 0.03), (0, 0, -0.1), lav, parent=con)
    cylinder("Stick", 0.012, 0.18, (-0.12, 0.3, DECK_Z + 0.32), dark, parent=root)
    box("StickGrip", (0.11, 0.03, 0.03), (-0.12, 0.3, DECK_Z + 0.42), dark, bev=0.01, parent=root)
    # high-gain antenna (umbrella dish) and a camera mast at the front
    cylinder("Mast", 0.02, 1.0, (0.45, 0.85, DECK_Z + 0.85), alu, parent=root)
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=36, v_segments=14, radius=0.5)
    bmesh.ops.delete(bm, geom=[v for v in bm.verts if v.co.z > -0.3], context="VERTS")
    bmesh.ops.translate(bm, vec=(0, 0, 0.5), verts=bm.verts)      # bowl now sits on its origin
    dish = mesh_obj("Dish", bm, white, parent=root)
    dish.location = (0.45, 0.85, DECK_Z + 1.33)
    dish.rotation_euler = (math.radians(-25), 0, math.radians(20))
    dish.modifiers.new("S", "SOLIDIFY").thickness = 0.01
    apply_mods(dish)
    cylinder("Feed", 0.012, 0.36, (0.45, 0.78, DECK_Z + 1.52), alu, rot=(math.radians(-25), 0, math.radians(20)), parent=root)
    cylinder("CamMast", 0.02, 0.55, (-0.45, 1.05, DECK_Z + 0.62), alu, parent=root)
    cam = box("Camera", (0.16, 0.22, 0.14), (-0.45, 1.08, DECK_Z + 0.95), white, bev=0.02, parent=root)
    cylinder("CamLens", 0.04, 0.06, (0, 0.13, 0), dark, rot=(math.radians(90), 0, 0), parent=cam)
    # rear tool rack and a cargo crate
    box("Rack", (1.1, 0.5, 0.04), (0, -1.0, DECK_Z + 0.25), alu, bev=0.01, parent=root)
    box("Crate", (0.6, 0.4, 0.3), (0.15, -1.0, DECK_Z + 0.42), lav, bev=0.03, parent=root)
    box("SampleBag", (0.3, 0.3, 0.22), (-0.35, -1.0, DECK_Z + 0.38), pbr("MR_Canvas", (0.85, 0.84, 0.8), 0.9, tex="rough_linen", tiling=(3, 3), diff=False), bev=0.04, parent=root)
    anchor("ANCHOR_front", (0, 3.0, 0.5), 0, parent=root)
    anchor("LIGHT_head_L", (-0.36, 1.35, DECK_Z + 0.22), 0, parent=root)
    anchor("LIGHT_head_R", (0.36, 1.35, DECK_Z + 0.22), 0, parent=root)
    return root


def preview(out_dir):
    sun = bpy.data.objects.new("Sun", bpy.data.lights.new("Sun", "SUN"))
    sun.data.energy = 5
    sun.data.angle = math.radians(0.6)
    sun.rotation_euler = (math.radians(60), 0, math.radians(35))
    link(sun)
    ground = box("PreviewGround", (60, 60, 0.1), (0, 0, -0.05), pbr("MR_Regolith", (1, 1, 1), 0.95, tex="moon_01", tiling=(0.35, 0.35), tint=(0.62, 0.6, 0.58)))
    os.makedirs(out_dir, exist_ok=True)
    render(os.path.join(out_dir, "rover.png"), (4.2, 4.0, 2.1), (0, 0.1, 0.6), lens=35, world=(0.0, 0.0, 0.0), samples=32, res=(1000, 650))


if __name__ == "__main__":
    build()
    export("Rover")
    if "--render" in sys.argv:
        preview(sys.argv[sys.argv.index("--render") + 1])
