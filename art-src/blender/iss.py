"""The International Space Station, simplified but true to its real layout and size (metres).

Axes: +Y is the direction of flight (forward), +Z points away from Earth (zenith), +X is starboard.
Unity finds parts by name:
  SolarPivot_P6/P4/S4/S6   the four solar array pairs; rotate around the truss (X) to face the sun
  ANCHOR_front              a point ahead of the station (direction of flight)
  ANCHOR_zenith             a point above it (away from Earth)
  ANCHOR_girl               where the resident floats on her spacewalk, beside the Cupola
  ANCHOR_cupola             the Cupola window, looking down at Earth
  ANCHOR_view               a good first camera position

Built from public NASA reference drawings; no NASA artwork is used.
"""
import sys, os, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *
import numpy as np

TRUSS_Z = 4.2          # the truss sits on top of the US lab
TRUSS_HALF = 54.5      # 109 m end to end


def solar_texture():
    """Solar cell blanket: copper-gold cells in a grid with thin bright seams (one 4 x 4 m patch)."""
    path = os.path.join(GENERATED, "iss_solar_cells.png")
    n = 512
    y, x = np.mgrid[0:n, 0:n]
    cell = 32                               # 16 x 16 cells per patch
    seam = ((x % cell) < 2) | ((y % cell) < 2)
    big = ((x % (cell * 8)) < 4) | ((y % (cell * 4)) < 3)
    rng = np.random.default_rng(7)
    jitter = rng.normal(0, 0.035, (n // cell, n // cell))
    j = np.kron(jitter, np.ones((cell, cell)))
    base = np.stack([0.42 + j, 0.27 + j * 0.8, 0.10 + j * 0.4], -1)
    base[seam] = (0.72, 0.62, 0.46)
    base[big] = (0.80, 0.78, 0.72)
    rgba = np.concatenate([np.clip(base, 0, 1), np.ones((n, n, 1))], -1).astype(np.float32)
    img = bpy.data.images.new("iss_solar_cells", n, n, alpha=False)
    img.pixels.foreach_set(rgba[::-1].ravel())
    img.filepath_raw = path
    img.file_format = "PNG"
    img.save()
    return path


def struts(name, segments, mat, parent=None):
    """Many thin boxes in one mesh. segments: list of (start, end, thickness)."""
    bm = bmesh.new()
    for a, b, t in segments:
        a, b = Vector(a), Vector(b)
        d = b - a
        length = d.length
        if length < 1e-4:
            continue
        geom = bmesh.ops.create_cube(bm, size=1.0)
        vs = geom["verts"]
        bmesh.ops.scale(bm, vec=(t, t, length), verts=vs)
        rot = d.normalized().to_track_quat("Z", "Y").to_matrix().to_4x4()
        bmesh.ops.transform(bm, matrix=Matrix.Translation((a + b) / 2) @ rot, verts=vs)
    o = mesh_obj(name, bm, mat, smooth=False, parent=parent)
    uv_cube(o)
    return o


def truss(m_truss, m_dark):
    """The integrated truss: a square lattice, 109 m long, with a solid core box down the middle."""
    w = 2.4                       # cross-section
    segs = []
    bay = 3.0
    xs = np.arange(-TRUSS_HALF, TRUSS_HALF + 0.01, bay)
    corners = [(-w / 2, -w / 2), (w / 2, -w / 2), (w / 2, w / 2), (-w / 2, w / 2)]
    for cy, cz in corners:        # four longerons
        segs.append(((-TRUSS_HALF, cy, TRUSS_Z + cz), (TRUSS_HALF, cy, TRUSS_Z + cz), 0.16))
    for i, x in enumerate(xs):
        for k in range(4):        # a square frame every bay
            (y0, z0), (y1, z1) = corners[k], corners[(k + 1) % 4]
            segs.append(((x, y0, TRUSS_Z + z0), (x, y1, TRUSS_Z + z1), 0.12))
        if i + 1 < len(xs):       # diagonal bracing on every face
            x1 = xs[i + 1]
            for k in range(4):
                (y0, z0), (y1, z1) = corners[k], corners[(k + 1) % 4]
                if i % 2: segs.append(((x, y0, TRUSS_Z + z0), (x1, y1, TRUSS_Z + z1), 0.08))
                else: segs.append(((x, y1, TRUSS_Z + z1), (x1, y0, TRUSS_Z + z0), 0.08))
    struts("Truss", segs, m_truss)
    box("TrussCore", (TRUSS_HALF * 2 - 8, w * 0.55, w * 0.55), (0, 0, TRUSS_Z), m_dark)
    # the centre segment (S0) is a solid box with equipment
    box("TrussS0", (13.4, 3.0, 2.8), (0, 0, TRUSS_Z), m_truss, bev=0.05)
    # mobile base and robot arm (Canadarm2) resting on the truss, forward side
    box("MobileBase", (5.7, 4.5, 1.0), (6.0, 1.9, TRUSS_Z + 1.6), m_truss, bev=0.05)


def solar_pair(tag, x, m_blanket, m_mast, m_frame, m_box):
    """One photovoltaic module: two wings, each 35 m x 12 m, opposite each other across the truss.
    The blankets face +Y; turning the pivot around X (the truss) points them at the sun."""
    pivot = anchor("SolarPivot_" + tag, (x, 0, TRUSS_Z), 0)
    box(f"Gimbal_{tag}", (2.6, 2.8, 2.8), (0, 0, 0), m_box, bev=0.05, parent=pivot)
    for side, sgn in (("U", 1), ("D", -1)):
        base = sgn * 2.2
        # two blankets per wing either side of a central mast (the real wings are two blankets each)
        for k, off in enumerate((-3.4, 3.4)):
            box(f"Solar_{tag}_{side}{k}", (4.6, 0.06, 33.0), (off, 0, base + sgn * 17.6), m_blanket, parent=pivot)
        struts(f"SolarMast_{tag}_{side}", [((0, 0, base), (0, 0, base + sgn * 35.0), 0.35)], m_mast, parent=pivot)
        box(f"SolarBox_{tag}_{side}", (12.0, 0.6, 0.6), (0, 0, base + sgn * 0.6), m_box, parent=pivot)
        box(f"SolarTip_{tag}_{side}", (12.0, 0.35, 0.3), (0, 0, base + sgn * 35.1), m_frame, parent=pivot)
    # its radiator, sticking out forward-down at 45 degrees
    r = box(f"PvRadiator_{tag}", (0.12, 3.4, 13.0), (0, -4.0, -6.0), pbr("MR_IssRadiator"), parent=pivot)
    r.rotation_euler = (math.radians(35), 0, 0)
    return pivot


def module(name, r, length, loc, axis, m_skin, m_ring, rings=3, cap=True):
    """A pressurised module: a cylinder with a few rings and rounded end cones."""
    rot = {"X": (0, math.radians(90), 0), "Y": (math.radians(90), 0, 0), "Z": (0, 0, 0)}[axis]
    o = cylinder(name, r, length, loc, m_skin, verts=40, rot=rot, bev=0.08)
    for i in range(rings):
        t = (i + 1) / (rings + 1) - 0.5
        off = Vector({"X": (t * length, 0, 0), "Y": (0, t * length, 0), "Z": (0, 0, t * length)}[axis])
        cylinder(f"{name}_Ring{i}", r + 0.06, 0.25, Vector(loc) + off, m_ring, verts=40, rot=rot)
    if cap:
        for s in (-1, 1):
            off = Vector({"X": (s * (length / 2 + 0.35), 0, 0), "Y": (0, s * (length / 2 + 0.35), 0), "Z": (0, 0, s * (length / 2 + 0.35))}[axis])
            # end cone, wide side against the module
            r1, r2 = (r * 0.62, r * 0.95) if s > 0 else (r * 0.95, r * 0.62)
            cylinder(f"{name}_Cone{'A' if s > 0 else 'B'}", r1, 0.7, Vector(loc) + off, m_skin, verts=40, rot=rot, r2=r2)
    return o


def build():
    reset()
    m_skin = pbr("MR_IssModule", (0.86, 0.85, 0.82), 0.55)
    m_mli = pbr("MR_IssBlanket", (0.84, 0.79, 0.66), 0.75)
    m_ring = pbr("MR_IssRing", (0.62, 0.63, 0.66), 0.4, 0.6)
    m_truss = pbr("MR_IssTruss", (0.58, 0.59, 0.61), 0.4, 0.7)
    m_dark = pbr("MR_IssDark", (0.13, 0.13, 0.15), 0.6, 0.3)
    m_gold = pbr("MR_IssGold", (1.0, 0.74, 0.34), 0.28, 1.0)
    m_rad = pbr("MR_IssRadiator", (0.93, 0.93, 0.92), 0.35)
    m_glass = pbr("MR_IssGlass", (0.02, 0.04, 0.07), 0.05, 0.3)
    m_ru = pbr("MR_IssRussian", (0.80, 0.81, 0.78), 0.6)
    m_ru_solar = pbr("MR_IssSolarBlue", (0.07, 0.10, 0.22), 0.3, 0.5)
    m_light = pbr("MR_IssLight", (1, 1, 1), 0.3, emission=(1.0, 0.95, 0.85), emit=6.0)
    m_blanket = pbr("MR_IssSolar", (1, 1, 1), 0.32, 0.45, image=solar_texture(), tiling=(0.25, 0.25))

    truss(m_truss, m_dark)
    for tag, x in (("P6", -47.5), ("P4", -31.0), ("S4", 31.0), ("S6", 47.5)):
        solar_pair(tag, x, m_blanket, m_truss, m_rad, m_dark)

    # main radiators on S1 and P1: three panels each, hanging below the truss
    for sgn, tag in ((1, "S1"), (-1, "P1")):
        pivot = anchor(f"RadiatorPivot_{tag}", (sgn * 16.0, 0, TRUSS_Z - 1.4), 0)
        for k in range(3):
            p = box(f"Radiator_{tag}_{k}", (0.15, 3.1, 7.6), (0, -1.2, -(4.4 + k * 7.8)), m_rad, parent=pivot)
        struts(f"RadiatorArm_{tag}", [((0, -1.2, 0), (0, -1.2, -27.5), 0.18)], m_truss, parent=pivot)
        pivot.rotation_euler = (math.radians(-25), 0, 0)

    # US segment, front to back along Y (direction of flight)
    module("Harmony", 2.2, 7.2, (0, 9.5, 0), "Y", m_skin, m_ring)
    module("Destiny", 2.15, 8.5, (0, 0, 0), "Y", m_mli, m_ring, rings=4)
    module("Unity", 2.25, 5.5, (0, -8.6, 0), "Y", m_skin, m_ring, rings=2)
    module("Columbus", 2.2, 6.9, (6.4, 9.5, 0), "X", m_skin, m_ring)
    module("Kibo", 2.2, 11.2, (-8.8, 9.5, 0), "X", m_skin, m_ring, rings=4)
    module("KiboLogistics", 2.1, 4.2, (-8.8, 9.5, 4.4), "Z", m_skin, m_ring, rings=1)
    box("KiboExposedFacility", (5.6, 5.0, 3.8), (-17.4, 9.5, 0), m_truss, bev=0.05)
    box("KiboExposedTop", (5.2, 4.6, 0.3), (-17.4, 9.5, 2.0), m_dark)
    module("Tranquility", 2.2, 6.7, (-6.0, -8.6, 0), "X", m_skin, m_ring)
    module("Quest", 2.0, 5.5, (5.6, -8.6, 0), "X", m_mli, m_ring, rings=1)
    module("Leonardo", 2.2, 6.4, (0, -8.6, -5.6), "Z", m_skin, m_ring, rings=2)
    # the Cupola: seven windows looking down at Earth, under Tranquility
    cup = cylinder("Cupola", 1.5, 1.5, (-6.0, -8.6, -2.9), m_skin, verts=7, bev=0.05)
    cylinder("CupolaTop", 0.85, 0.12, (-6.0, -8.6, -3.7), m_glass, verts=40)
    for k in range(6):
        a = math.radians(360 / 7 * k + 360 / 14)
        win = box(f"CupolaWindow{k}", (0.9, 0.06, 0.9), (-6.0 + math.cos(a) * 1.36, -8.6 + math.sin(a) * 1.36, -2.9), m_glass)
        win.rotation_euler = (0, 0, a + math.pi / 2)
    anchor("ANCHOR_cupola", (-6.0, -8.6, -4.2), 0)

    # docking adapters and a visiting capsule at the front
    cylinder("PMA2", 1.0, 2.4, (0, 14.4, 0), m_mli, verts=32, rot=(math.radians(90), 0, 0), r2=1.4)
    cylinder("IDA2", 1.05, 0.6, (0, 15.9, 0), m_truss, verts=32, rot=(math.radians(90), 0, 0))
    cylinder("CapsuleTrunk", 1.85, 2.8, (0, 21.6, 0), m_skin, verts=40, rot=(math.radians(90), 0, 0))
    cylinder("CapsuleTrunkCells", 1.87, 1.8, (0, 21.9, 0), m_ru_solar, verts=40, rot=(math.radians(90), 0, 0))
    cylinder("Capsule", 0.9, 3.6, (0, 18.4, 0), m_skin, verts=40, rot=(math.radians(-90), 0, 0), r2=1.85)
    cylinder("CapsuleHatchRing", 0.95, 0.25, (0, 16.5, 0), m_dark, verts=32, rot=(math.radians(90), 0, 0))

    # Russian segment, behind Unity
    cylinder("PMA1", 1.2, 1.9, (0, -12.3, 0), m_mli, verts=32, rot=(math.radians(90), 0, 0))
    module("Zarya", 2.05, 12.6, (0, -19.6, 0), "Y", m_ru, m_ring, rings=3)
    module("Rassvet", 1.2, 6.0, (0, -17.0, -4.6), "Z", m_ru, m_ring, rings=1, cap=False)
    module("Zvezda", 2.1, 13.1, (0, -33.0, 0), "Y", m_ru, m_ring, rings=3)
    cylinder("ZvezdaAft", 2.1, 2.2, (0, -40.6, 0), m_gold, verts=40, rot=(math.radians(90), 0, 0))
    module("Poisk", 1.3, 4.0, (0, -29.2, 3.8), "Z", m_ru, m_ring, rings=1, cap=False)
    module("Nauka", 2.1, 13.0, (0, -29.2, -8.8), "Z", m_ru, m_ring, rings=3)
    sphere("Prichal", 1.6, (0, -29.2, -16.4), m_ru, seg=24, rings=12)
    for sgn in (1, -1):         # Zvezda's own two wings
        for k in range(3):
            box(f"ZvezdaSolar_{'S' if sgn > 0 else 'P'}{k}", (3.3, 3.1, 0.06), (sgn * (4.0 + k * 3.4), -36.5, 0), m_ru_solar)
        box(f"ZvezdaSolarArm_{'S' if sgn > 0 else 'P'}", (10.4, 0.18, 0.18), (sgn * 7.4, -36.5, 0), m_truss)
    # a Soyuz at Rassvet and a Progress at Zvezda's back
    for name, loc, rot in (("Soyuz", (0, -17.0, -10.4), (0, 0, 0)), ("Progress", (0, -44.6, 0), (math.radians(90), 0, 0))):
        module(name + "Body", 1.35, 4.6, loc, "Z" if rot == (0, 0, 0) else "Y", m_ru, m_ring, rings=1)
        ax = (1, 0, 0) if rot == (0, 0, 0) else (0, 0, 1)
        for sgn in (1, -1):
            box(f"{name}Wing{'A' if sgn > 0 else 'B'}", (4.0 if ax[0] else 0.06, 1.2 if ax[0] else 1.2, 0.06 if ax[0] else 4.0),
                (loc[0] + sgn * 3.6 * ax[0], loc[1], loc[2] + sgn * 3.6 * ax[2]), m_ru_solar)

    # navigation lights
    for i, p in enumerate([(TRUSS_HALF, 0, TRUSS_Z), (-TRUSS_HALF, 0, TRUSS_Z), (0, 24.0, 0), (0, -46.0, 0)]):
        sphere(f"NavLight{i}", 0.18, p, m_light, seg=12, rings=6)

    anchor("ANCHOR_front", (0, 40.0, 0), 0)
    anchor("ANCHOR_zenith", (0, 0, 40.0), 0)
    anchor("ANCHOR_girl", (-9.2, -6.0, -6.4), 0)
    anchor("ANCHOR_view", (-38.0, -60.0, -22.0), 0)


def preview(out_dir):
    sun = bpy.data.objects.new("Sun", bpy.data.lights.new("Sun", "SUN"))
    sun.data.energy = 5
    sun.rotation_euler = (math.radians(50), 0, math.radians(-30))
    link(sun)
    os.makedirs(out_dir, exist_ok=True)
    render(os.path.join(out_dir, "iss.png"), (-70, -95, 40), (0, -6, 0), lens=35, samples=32, res=(1200, 800))


if __name__ == "__main__":
    build()
    export("ISS")
    if "--render" in sys.argv:
        preview(sys.argv[sys.argv.index("--render") + 1])
