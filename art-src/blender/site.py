"""Tranquility Base, as Apollo 11 left it on 21 July 1969 (simplified, distances squeezed a little).

The Eagle descent stage sits at the origin, ladder (front leg) facing +Y toward the visitor path.
Unity reads: ANCHOR_exhibit_<id> (info markers), ANCHOR_visitor (where she stops), ANCHOR_site_center,
BARRIER_RADIUS (in the name of the empty BARRIER_r17).
"""
import sys, os, math, random
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *

BARRIER_R = 17.0


def mats():
    return dict(
        gold=pbr("MR_GoldFoil", (1.0, 0.74, 0.32), rough=0.28, metal=1.0, normal_image=os.path.join(GENERATED, "goldfoil_normal.png"), tiling=(1.5, 1.5)),
        black=pbr("MR_BlackPanel", (0.04, 0.04, 0.045), rough=0.5),
        silver=pbr("MR_SilverFoil", (0.85, 0.85, 0.86), rough=0.22, metal=1.0, normal_image=os.path.join(GENERATED, "goldfoil_normal.png"), tiling=(1.5, 1.5)),
        alu=pbr("MR_Aluminium", (0.78, 0.79, 0.8), rough=0.35, metal=1.0, tex="metal_plate", diff=False, normal_strength=0.4),
        steel=pbr("MR_Steel", (0.75, 0.75, 0.76), rough=0.25, metal=1.0),
        dark=pbr("MR_DarkMetal", (0.12, 0.12, 0.13), rough=0.3, metal=0.9),
        white=pbr("MR_HelmetWhite", (0.95, 0.95, 0.94), rough=0.35),
        plaque=pbr("MR_Plaque", (1, 1, 1), 0.35, metal=0.8, image=os.path.join(GENERATED, "plaque_apollo11.png")),
        flag=pbr("MR_Flag", (1, 1, 1), 0.8, image=os.path.join(GENERATED, "flag_us.png"), double=True),
        lav=pbr("MR_Lavender", (0.62, 0.52, 0.86), rough=0.4),
        rope=pbr("MR_Rope", (0.62, 0.52, 0.86), rough=0.7),
    )


def strut(name, a, b, r, mat, parent=None):
    a, b = Vector(a), Vector(b)
    d = b - a
    o = cylinder(name, r, d.length, tuple((a + b) / 2), mat, verts=12, parent=parent)
    o.rotation_euler = d.to_track_quat("Z", "Y").to_euler()
    return o


def descent_stage(M):
    root = anchor("Eagle", (0, 0, 0), 0)
    z0, z1 = 1.35, 3.0
    # octagonal body, gold foil with black panels on the diagonals
    bm = bmesh.new()
    bmesh.ops.create_cone(bm, cap_ends=True, segments=8, radius1=2.25, radius2=2.25, depth=z1 - z0)
    bmesh.ops.rotate(bm, cent=(0, 0, 0), matrix=Matrix.Rotation(math.radians(22.5), 3, "Z"), verts=bm.verts)
    body = mesh_obj("DescentBody", bm, M["gold"], smooth=False, parent=root)
    body.location = (0, 0, (z0 + z1) / 2)
    body.data.materials.append(M["silver"])
    for p in body.data.polygons:
        c = p.center
        ang = math.degrees(math.atan2(c.y, c.x)) % 90
        if abs(p.normal.z) > 0.5:          # silver top and bottom, gold foil around the sides
            p.material_index = 1
    uv_cube(body, 1.0)
    bevel(body, 0.04, 2, 30); apply_mods(body)
    # foil bulges: soft pillows of insulation on the four main faces
    for k in range(4):
        a = math.radians(90 * k)
        pil = sphere(f"FoilPillow{k}", 1.0, (math.cos(a) * 2.05, math.sin(a) * 2.05, (z0 + z1) / 2), M["gold"], scale=(0.35, 1.1, 0.7), parent=root)
        pil.rotation_euler = (0, 0, a)
    # the top deck where the ascent stage sat, and the engine bell underneath
    box("TopDeck", (3.2, 3.2, 0.08), (0, 0, z1 + 0.04), M["silver"], bev=0.02, parent=root)
    for k in range(4):
        a = math.radians(45 + 90 * k)
        cylinder(f"InterstageFitting{k}", 0.08, 0.25, (math.cos(a) * 1.2, math.sin(a) * 1.2, z1 + 0.2), M["alu"], verts=12, parent=root)
    bm = bmesh.new()
    bmesh.ops.create_cone(bm, cap_ends=False, segments=32, radius1=0.75, radius2=0.42, depth=0.6)
    bell = mesh_obj("EngineBell", bm, M["dark"], parent=root)
    bell.location = (0, 0, z0 - 0.25)
    bell.modifiers.new("S", "SOLIDIFY").thickness = 0.02
    apply_mods(bell)
    # four legs on the diagonals... the ladder leg points +Y, so the legs sit at 0/90/180/270 degrees
    pads = []
    for k, deg in enumerate((90, 0, 270, 180)):
        d = polar(1, deg)
        side = Vector((-d.y, d.x, 0))
        top = d * 2.15 + Vector((0, 0, z1 - 0.3))
        knee = d * 3.6 + Vector((0, 0, 1.1))
        pad = d * 4.2 + Vector((0, 0, 0.12))
        strut(f"PrimaryStrut{k}", top, pad + Vector((0, 0, 0.12)), 0.075, M["gold"], root)
        strut(f"LowerStrut{k}", d * 2.2 + Vector((0, 0, z0 + 0.1)), knee, 0.045, M["alu"], root)
        for sgn in (-1, 1):
            strut(f"SideStrut{k}{sgn}", d * 2.1 + side * (1.2 * sgn) + Vector((0, 0, z0 + 0.15)), knee, 0.035, M["alu"], root)
        cylinder(f"Footpad{k}", 0.47, 0.12, tuple(pad), M["silver"], verts=32, r2=0.4, parent=root)
        pads.append((deg, pad))
        if deg != 90:      # contact probes hang under three pads
            strut(f"Probe{k}", pad + Vector((0, 0, 0.05)), pad + d * 0.2 + Vector((0, 0, -0.02)) + Vector((0, 0, 0.0)), 0.008, M["steel"], root)
    # ladder on the front (+Y) leg, with the porch at the top and the plaque on the strut
    d = polar(1, 90)
    for sgn in (-1, 1):
        strut(f"LadderRail{sgn}", Vector((sgn * 0.3, 2.35, z1 - 0.15)), Vector((sgn * 0.3, 3.95, 0.45)), 0.03, M["alu"], root)
    for i in range(9):
        t = (i + 0.5) / 9
        a = Vector((0, 2.35, z1 - 0.15)).lerp(Vector((0, 3.95, 0.45)), t)
        strut(f"Rung{i}", a + Vector((-0.3, 0, 0)), a + Vector((0.3, 0, 0)), 0.018, M["alu"], root)
    box("Porch", (1.0, 0.8, 0.05), (0, 2.6, z1 + 0.02), M["alu"], bev=0.01, parent=root)
    for sgn in (-1, 1):
        strut(f"PorchRail{sgn}", Vector((sgn * 0.48, 2.25, z1 + 0.05)), Vector((sgn * 0.48, 2.95, z1 + 0.65)), 0.015, M["alu"], root)
    pl = box("PlaqueBacking", (0.24, 0.02, 0.18), (0, 0, 0), M["steel"], bev=0.004, parent=root)
    pl.location = Vector((0, 2.95, 1.75)) + Vector((0, -0.04, 0))
    pl.rotation_euler = (math.radians(-29), 0, 0)
    bm = bmesh.new()
    bmesh.ops.create_grid(bm, x_segments=1, y_segments=1, size=0.5)
    bmesh.ops.scale(bm, vec=(0.22, 0.15, 1), verts=bm.verts)
    bmesh.ops.rotate(bm, cent=(0, 0, 0), matrix=Matrix.Rotation(math.radians(90), 3, "X"), verts=bm.verts)
    face = mesh_obj("Plaque", bm, M["plaque"], smooth=False, parent=pl)
    face.location = (0, -0.012, 0)
    face.data.uv_layers.new(name="UVMap")
    for loop in face.data.loops:
        co = face.data.vertices[loop.vertex_index].co
        face.data.uv_layers[0].data[loop.index].uv = (co.x / 0.22 + 0.5, co.z / 0.15 + 0.5)
    # antennas, thrusters quads are on the ascent stage (gone); a few boxes and the MESA door
    box("MESA", (1.3, 0.12, 1.0), polar(2.28, 135 + 45 / 2, (z0 + z1) / 2), M["silver"], bev=0.02, parent=root).rotation_euler = (0, 0, math.radians(135 + 22.5 - 90))
    anchor("ANCHOR_exhibit_eagle", (0, 0, z1 + 1.2), 0)
    anchor("ANCHOR_exhibit_plaque", (0, 3.1, 1.75), 0)
    return root, pads


def flag(M):
    root = anchor("FlagAssembly", (2.6, 7.0, 0), 0)
    cylinder("FlagPole", 0.016, 2.4, (0, 0, 1.2), M["alu"], verts=12, parent=root)
    cylinder("FlagCrossbar", 0.012, 1.55, (0.75, 0, 2.3), M["alu"], verts=10, rot=(0, math.radians(90), 0), parent=root)
    bm = bmesh.new()
    nx, nz = 24, 12
    W, H = 1.52, 0.8
    verts = []
    for j in range(nz + 1):
        row = []
        for i in range(nx + 1):
            x = W * i / nx
            z = -H * j / nz
            y = 0.05 * math.sin(x * 5.5 + 0.5) * (x / W) + 0.02 * math.sin(z * 9) * (x / W)   # the famous ripple
            row.append(bm.verts.new((0.03 + x, y, 2.29 + z)))
        verts.append(row)
    uv_layer = bm.loops.layers.uv.new("UVMap")
    for j in range(nz):
        for i in range(nx):
            f = bm.faces.new((verts[j][i], verts[j + 1][i], verts[j + 1][i + 1], verts[j][i + 1]))
            for l, (u, v) in zip(f.loops, ((i, j), (i, j + 1), (i + 1, j + 1), (i + 1, j))):
                l[uv_layer].uv = (u / nx, 1 - v / nz)
    cloth = mesh_obj("FlagCloth", bm, M["flag"], parent=root)
    cloth.modifiers.new("S", "SOLIDIFY").thickness = 0.004
    apply_mods(cloth)
    anchor("ANCHOR_exhibit_flag", (3.3, 7.0, 2.9), 0)
    return root


def retroreflector(M):
    root = anchor("LRRR", (-6.0, -11.0, 0), 25)
    panel = box("LRRRPanel", (0.46, 0.46, 0.06), (0, 0, 0.42), M["alu"], bev=0.008, parent=root)
    panel.rotation_euler = (math.radians(-20), 0, 0)
    glass = pbr("MR_Reflector", (0.2, 0.22, 0.25), rough=0.02, metal=1.0)
    for i in range(10):
        for j in range(10):
            cylinder(f"Cube{i}_{j}", 0.019, 0.02, (-0.2 + i * 0.044, -0.2 + j * 0.044, 0.03), glass, verts=10, parent=panel)
    for sx in (-1, 1):
        strut(f"LRRRLeg{sx}", Vector((sx * 0.2, 0.15, 0.32)), Vector((sx * 0.25, 0.3, 0.0)), 0.015, M["alu"], root)
        strut(f"LRRRLegF{sx}", Vector((sx * 0.2, -0.15, 0.45)), Vector((sx * 0.25, -0.35, 0.0)), 0.015, M["alu"], root)
    anchor("ANCHOR_exhibit_laser", (-6.0, -11.0, 1.3), 0)
    return root


def seismometer(M):
    root = anchor("PSEP", (-1.5, -13.0, 0), -10)
    core = box("PSEPCore", (0.4, 0.4, 0.45), (0, 0, 0.3), M["gold"], bev=0.02, parent=root)
    box("PSEPTop", (0.42, 0.42, 0.04), (0, 0, 0.55), M["silver"], bev=0.01, parent=root)
    solar = pbr("MR_Solar", (0.05, 0.08, 0.2), 0.15, metal=0.6)
    for sx in (-1, 1):
        w = box(f"PSEPWing{sx}", (0.9, 0.6, 0.02), (sx * 0.68, 0, 0.52), solar, bev=0.005, parent=root)
        w.rotation_euler = (0, math.radians(-8 * sx), 0)
        box(f"PSEPWingFrame{sx}", (0.92, 0.62, 0.015), (sx * 0.68, 0, 0.51), M["alu"], parent=root).rotation_euler = w.rotation_euler
    cylinder("PSEPAntenna", 0.01, 0.5, (0.12, 0.12, 0.82), M["steel"], verts=8, parent=root)
    anchor("ANCHOR_exhibit_seismometer", (-1.5, -13.0, 1.4), 0)
    return root


def solar_wind(M):
    root = anchor("SolarWind", (4.5, 2.0, 0), 0)
    cylinder("SWCPole", 0.012, 1.4, (0, 0, 0.7), M["alu"], verts=8, parent=root)
    bm = bmesh.new()
    bmesh.ops.create_grid(bm, x_segments=4, y_segments=8, size=0.5)
    bmesh.ops.scale(bm, vec=(0.3, 1.4, 1), verts=bm.verts)
    bmesh.ops.rotate(bm, cent=(0, 0, 0), matrix=Matrix.Rotation(math.radians(90), 3, "X"), verts=bm.verts)
    sheet = mesh_obj("SWCFoil", bm, M["silver"], parent=root)
    sheet.location = (0.0, -0.02, 0.95)
    sheet.modifiers.new("S", "SOLIDIFY").thickness = 0.002
    apply_mods(sheet)
    return root


def memorial(M, pad):
    """Left near the ladder: Apollo 1 patch, medals for Gagarin and Komarov, the gold olive branch,
    and the silicon disc with goodwill messages from 73 countries."""
    root = anchor("Memorial", tuple(pad + Vector((0.6, 0.55, 0.0))), 0)
    goldm = pbr("MR_GoldSolid", (1.0, 0.78, 0.36), rough=0.2, metal=1.0)
    branch = strut("OliveBranchStem", Vector((-0.1, 0, 0.01)), Vector((0.1, 0.02, 0.01)), 0.004, goldm, root)
    for i in range(6):
        leaf = sphere(f"OliveLeaf{i}", 0.012, (-0.07 + i * 0.03, 0.012 * (1 if i % 2 else -1), 0.012), goldm, scale=(1.6, 0.6, 0.25), parent=root)
    cylinder("Apollo1Patch", 0.04, 0.004, (0.0, 0.12, 0.004), pbr("MR_Patch", (0.2, 0.3, 0.6), 0.7), verts=24, parent=root)
    for i in range(2):
        cylinder(f"Medal{i}", 0.018, 0.003, (-0.12 + i * 0.05, 0.1, 0.003), goldm, verts=16, parent=root)
    cylinder("GoodwillDisc", 0.019, 0.003, (0.12, 0.1, 0.003), pbr("MR_Silicon", (0.3, 0.3, 0.36), 0.1, metal=0.7), verts=24, parent=root)
    anchor("ANCHOR_exhibit_memorial", tuple(Vector(root.location) + Vector((0, 0, 0.7))), 0)
    return root


def tv_camera(M):
    root = anchor("TVCamera", (-9.0, 9.0, 0), 140)
    for k in range(3):
        a = math.radians(120 * k)
        strut(f"TripodLeg{k}", Vector((0, 0, 1.0)), Vector((math.cos(a) * 0.45, math.sin(a) * 0.45, 0)), 0.012, M["alu"], root)
    cam = box("TVBody", (0.17, 0.27, 0.1), (0, 0, 1.08), M["silver"], bev=0.01, parent=root)
    cylinder("TVLens", 0.04, 0.07, (0, -0.16, 0), M["dark"], verts=16, rot=(math.radians(90), 0, 0), parent=cam)
    return root


def footprints(M, pads):
    """Boot prints along the paths the crew walked (decals: Unity puts them a hair above the ground)."""
    m = pbr("MR_Bootprint", (0.55, 0.53, 0.5), 0.95, image=os.path.join(GENERATED, "bootprint_albedo.png"),
            normal_image=os.path.join(GENERATED, "bootprint_normal.png"), clip=True)
    random.seed(4)
    bm_all = bmesh.new()
    uvl = bm_all.loops.layers.uv.new("UVMap")
    ladder = Vector((0.0, 4.2, 0))
    trails = [
        (ladder, Vector((2.6, 6.6, 0))), (ladder, Vector((-1.5, -12.3, 0))), (Vector((-1.5, -12.3, 0)), Vector((-6.0, -10.4, 0))),
        (ladder, Vector((4.3, 2.4, 0))), (ladder, Vector((-8.6, 8.6, 0))), (Vector((2.6, 6.6, 0)), Vector((7.5, 11.0, 0))),
        (Vector((-6, -10.4, 0)), Vector((-12.0, -4.0, 0))), (Vector((7.5, 11.0, 0)), Vector((13.0, 14.0, 0))),
    ]
    count = 0
    for a, b in trails:
        d = b - a
        n = int(d.length / 0.36)
        dirn = d.normalized()
        side = Vector((-dirn.y, dirn.x, 0))
        yaw = math.atan2(dirn.y, dirn.x) - math.pi / 2
        for i in range(n):
            p = a + d * (i / max(1, n)) + side * (0.11 if i % 2 else -0.11) + Vector((random.uniform(-0.04, 0.04), random.uniform(-0.04, 0.04), 0))
            r = yaw + random.uniform(-0.12, 0.12)
            c, s = math.cos(r), math.sin(r)
            hw, hl = 0.07, 0.16
            corners = [(-hw, -hl), (hw, -hl), (hw, hl), (-hw, hl)]
            vs = [bm_all.verts.new((p.x + x * c - y * s, p.y + x * s + y * c, 0.012)) for x, y in corners]
            f = bm_all.faces.new(vs)
            for l, uv in zip(f.loops, ((0, 0), (1, 0), (1, 1), (0, 1))):
                l[uvl].uv = uv
            count += 1
    o = mesh_obj("Footprints", bm_all, m, smooth=False)
    anchor("ANCHOR_exhibit_footprints", (2.0, 9.0, 0.8), 0)
    print("footprints:", count)
    return o


def barrier(M):
    """A low rope fence that keeps visitors (and rovers) off the historic site."""
    n = 36
    posts = []
    for i in range(n):
        p = polar(BARRIER_R, 360 * i / n)
        if abs(((360 * i / n) - 90 + 180) % 360 - 180) < 6:
            continue        # a gap... no: keep the ring closed, the visitor spot is outside it
        posts.append(p)
    allp = [polar(BARRIER_R, 360 * i / n) for i in range(n)]
    for i, p in enumerate(allp):
        cylinder(f"Post{i}", 0.03, 0.9, (p.x, p.y, 0.45), M["dark"], verts=12)
        sphere(f"PostCap{i}", 0.04, (p.x, p.y, 0.92), M["lav"])
        q = allp[(i + 1) % n]
        mid = (p + q) / 2
        pts = [p + Vector((0, 0, 0.82)), mid + Vector((0, 0, 0.7)), q + Vector((0, 0, 0.82))]
        cu = bpy.data.curves.new(f"Rope{i}", "CURVE"); cu.dimensions = "3D"
        sp = cu.splines.new("BEZIER"); sp.bezier_points.add(2)
        for k, pt in enumerate(pts):
            sp.bezier_points[k].co = pt
            sp.bezier_points[k].handle_left_type = sp.bezier_points[k].handle_right_type = "AUTO"
        cu.bevel_depth = 0.012; cu.bevel_resolution = 2; cu.resolution_u = 6
        ob = bpy.data.objects.new(f"Rope{i}", cu); link(ob); active(ob)
        bpy.ops.object.convert(target="MESH")
        assign(bpy.context.active_object, M["rope"])
    anchor(f"BARRIER_r{int(BARRIER_R)}", (0, 0, 0), 0)


def sign(M):
    p = polar(BARRIER_R + 1.6, 100)
    root = anchor("SiteSign", (p.x, p.y, 0), 100 + 90)
    for sx in (-1, 1):
        cylinder(f"SignLeg{sx}", 0.04, 1.0, (sx * 0.55, 0, 0.5), M["dark"], verts=12, parent=root)
    board = box("SignBoard", (1.3, 0.06, 0.7), (0, 0, 1.25), pbr("MR_SignBoard", (0.16, 0.15, 0.22), 0.4), bev=0.02, parent=root)
    board.rotation_euler = (math.radians(-12), 0, 0)
    box("SignStripe", (1.31, 0.065, 0.08), (0, 0, 0.27), M["lav"], parent=board)
    anchor("ANCHOR_exhibit_sign", (p.x, p.y, 2.2), 0)
    v = polar(BARRIER_R + 2.2, 90)
    anchor("ANCHOR_visitor", (v.x, v.y, 0), -90)   # faces the lander
    anchor("ANCHOR_site_center", (0, 0, 0), 0)


def build():
    reset()
    M = mats()
    eagle, pads = descent_stage(M)
    flag(M)
    retroreflector(M)
    seismometer(M)
    solar_wind(M)
    memorial(M, pads[0][1])
    tv_camera(M)
    footprints(M, pads)
    barrier(M)
    sign(M)


def preview(out_dir):
    sun = bpy.data.objects.new("Sun", bpy.data.lights.new("Sun", "SUN"))
    sun.data.energy = 5; sun.data.angle = math.radians(0.6)
    sun.rotation_euler = (math.radians(72), 0, math.radians(-100))     # low sun from the east, as on 20 July 1969
    link(sun)
    box("PreviewGround", (120, 120, 0.1), (0, 0, -0.05), pbr("MR_Regolith", (1, 1, 1), 0.95, tex="moon_01", tiling=(0.35, 0.35), tint=(0.62, 0.6, 0.58)))
    os.makedirs(out_dir, exist_ok=True)
    render(os.path.join(out_dir, "site_overview.png"), (9.0, 21.0, 6.5), (0, 0, 1.4), lens=30, world=(0, 0, 0), samples=32, res=(1200, 700))
    render(os.path.join(out_dir, "site_ladder.png"), (1.6, 6.8, 1.8), (0, 3.0, 1.5), lens=30, world=(0, 0, 0), samples=32, res=(900, 700))


if __name__ == "__main__":
    build()
    export("ApolloSite")
    if "--render" in sys.argv:
        preview(sys.argv[sys.argv.index("--render") + 1])
