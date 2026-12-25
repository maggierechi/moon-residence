"""Shared helpers for the Moon Residence asset scripts (Blender 4.x, run headless).

Every asset script builds its model in code, records the materials it uses in a
manifest, and exports an FBX into the Unity project. The Unity editor script
(MoonSetup.cs) reads the manifest and builds matching URP materials, so the
look in Unity follows what is defined here.

Blender is Z-up, metres. Unity code never depends on axis conventions: it reads
the positions of empty objects named ANCHOR_* that the scripts place.
"""
import bpy, bmesh, math, os, json, glob, shutil
from mathutils import Vector, Matrix, Euler

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.abspath(os.path.join(HERE, "..", ".."))
UNITY_ART = os.path.join(REPO, "MoonResidenceUnity", "Assets", "MoonResidence", "Art")
MODELS_OUT = os.path.join(UNITY_ART, "Models")
GENERATED = os.path.join(UNITY_ART, "Textures", "Generated")
# Raw downloads (Poly Haven CC0 assets) live outside the repo; fetch_assets.py fills it.
SOURCES = os.environ.get("MR_SOURCES", os.path.join(REPO, "art-src", "downloads"))
PH_MODELS = os.path.join(SOURCES, "ph", "models")
PH_TEX = os.path.join(SOURCES, "ph", "textures")

# name -> material spec written to <asset>.materials.json
MATS = {}


def reset():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    MATS.clear()


# ---------------------------------------------------------------- materials

def _bsdf(m):
    m.use_nodes = True
    nt = m.node_tree
    return nt, nt.nodes.get("Principled BSDF")


def _img_node(nt, path, non_color=False, scale=(1, 1)):
    img = bpy.data.images.load(path, check_existing=True)
    if non_color:
        img.colorspace_settings.name = "Non-Color"
    n = nt.nodes.new("ShaderNodeTexImage")
    n.image = img
    if scale != (1, 1):
        tc = nt.nodes.new("ShaderNodeTexCoord")
        mp = nt.nodes.new("ShaderNodeMapping")
        mp.inputs["Scale"].default_value = (scale[0], scale[1], 1)
        nt.links.new(tc.outputs["UV"], mp.inputs["Vector"])
        nt.links.new(mp.outputs["Vector"], n.inputs["Vector"])
    return n


def ph_tex(tid, kind):
    """Path of a downloaded Poly Haven texture map (kind: diff, nor_gl, rough, ao, disp)."""
    hits = glob.glob(os.path.join(PH_TEX, tid, f"{tid}_{kind}_*.*"))
    return hits[0] if hits else None


def pbr(name, color=(0.8, 0.8, 0.8), rough=0.5, metal=0.0, emission=None, emit=0.0,
        tex=None, tiling=(1, 1), alpha=1.0, clip=False, double=False, normal_strength=1.0,
        tint=None, transmission=0.0, diff=True, rough_mul=1.0, image=None, normal_image=None):
    """Create (or reuse) a material and record it for Unity.

    tex: a Poly Haven texture id; its diff/nor_gl/rough maps are used.
    tint: multiply the texture colour (e.g. to grey out sand into regolith)."""
    if name in bpy.data.materials:
        return bpy.data.materials[name]
    m = bpy.data.materials.new(name)
    nt, b = _bsdf(m)
    spec = {"baseColor": list(color) + [alpha], "roughness": rough, "metallic": metal,
            "tiling": list(tiling), "doubleSided": double, "alphaClip": clip,
            "transparent": alpha < 1.0, "normalStrength": normal_strength}
    b.inputs["Base Color"].default_value = (*color, 1)
    b.inputs["Roughness"].default_value = rough
    b.inputs["Metallic"].default_value = metal
    if transmission > 0:
        b.inputs["Transmission Weight"].default_value = transmission
    if emission is not None:
        b.inputs["Emission Color"].default_value = (*emission, 1)
        b.inputs["Emission Strength"].default_value = emit
        spec["emission"] = list(emission)
        spec["emissionStrength"] = emit
    if alpha < 1.0:
        b.inputs["Alpha"].default_value = alpha
        m.blend_method = "BLEND"
    if image or normal_image:
        spec["source"] = {}
        if image:
            spec["source"]["diff"] = image
            spec["baseColor"] = [1, 1, 1, alpha]
            n = _img_node(nt, image, scale=tiling)
            nt.links.new(n.outputs["Color"], b.inputs["Base Color"])
        if normal_image:
            spec["source"]["nor"] = normal_image
            n = _img_node(nt, normal_image, True, tiling)
            nm = nt.nodes.new("ShaderNodeNormalMap")
            nm.inputs["Strength"].default_value = normal_strength
            nt.links.new(n.outputs["Color"], nm.inputs["Color"])
            nt.links.new(nm.outputs["Normal"], b.inputs["Normal"])
    if tex:
        d, nrm, r = ph_tex(tex, "diff") if diff else None, ph_tex(tex, "nor_gl"), ph_tex(tex, "rough")
        spec["source"] = {k: v for k, v in {"diff": d, "nor": nrm, "rough": r}.items() if v}
        spec["roughMul"] = rough_mul
        if d:
            n = _img_node(nt, d, scale=tiling)
            if tint:
                mix = nt.nodes.new("ShaderNodeMix")
                mix.data_type = "RGBA"
                mix.blend_type = "MULTIPLY"
                mix.inputs["Factor"].default_value = 1.0
                nt.links.new(n.outputs["Color"], mix.inputs[6])
                mix.inputs[7].default_value = (*tint, 1)
                nt.links.new(mix.outputs[2], b.inputs["Base Color"])
                spec["baseColor"] = list(tint) + [alpha]
            else:
                nt.links.new(n.outputs["Color"], b.inputs["Base Color"])
                spec["baseColor"] = [1, 1, 1, alpha]
        if nrm:
            n = _img_node(nt, nrm, True, tiling)
            nm = nt.nodes.new("ShaderNodeNormalMap")
            nm.inputs["Strength"].default_value = normal_strength
            nt.links.new(n.outputs["Color"], nm.inputs["Color"])
            nt.links.new(nm.outputs["Normal"], b.inputs["Normal"])
        if r:
            n = _img_node(nt, r, True, tiling)
            if rough_mul != 1.0:
                mth = nt.nodes.new("ShaderNodeMath")
                mth.operation = "MULTIPLY"
                mth.use_clamp = True
                mth.inputs[1].default_value = rough_mul
                nt.links.new(n.outputs["Color"], mth.inputs[0])
                nt.links.new(mth.outputs[0], b.inputs["Roughness"])
            else:
                nt.links.new(n.outputs["Color"], b.inputs["Roughness"])
    MATS[name] = spec
    return m


def assign(obj, mat):
    obj.data.materials.clear()
    obj.data.materials.append(mat)
    return obj


# ---------------------------------------------------------------- objects

def link(obj, coll=None):
    (coll or bpy.context.scene.collection).objects.link(obj)
    return obj


def mesh_obj(name, bm, mat=None, smooth=True, parent=None):
    me = bpy.data.meshes.new(name)
    bm.to_mesh(me)
    bm.free()
    o = bpy.data.objects.new(name, me)
    link(o)
    if smooth:
        for p in me.polygons:
            p.use_smooth = True
    if mat:
        assign(o, mat)
    if parent:
        o.parent = parent
    return o


def active(o):
    for s in bpy.context.selected_objects:
        s.select_set(False)
    bpy.context.view_layer.objects.active = o
    o.select_set(True)
    return o


def apply_mods(o):
    active(o)
    for m in list(o.modifiers):
        bpy.ops.object.modifier_apply(modifier=m.name)
    return o


def bevel(o, width=0.01, segments=3, angle=40):
    m = o.modifiers.new("Bevel", "BEVEL")
    m.width = width
    m.segments = segments
    m.limit_method = "ANGLE"
    m.angle_limit = math.radians(angle)
    m.harden_normals = False
    return o


def subsurf(o, levels=2):
    m = o.modifiers.new("Subsurf", "SUBSURF")
    m.levels = levels
    m.render_levels = levels
    return o


def weighted_normals(o):
    if hasattr(o.data, "use_auto_smooth"):      # Blender < 4.1
        o.data.use_auto_smooth = True
        o.data.auto_smooth_angle = math.radians(40)
    m = o.modifiers.new("WN", "WEIGHTED_NORMAL")
    m.keep_sharp = True
    return o


def box(name, size, loc=(0, 0, 0), mat=None, bev=0.0, rot=(0, 0, 0), parent=None, segments=3):
    bm = bmesh.new()
    bmesh.ops.create_cube(bm, size=1.0)
    bmesh.ops.scale(bm, vec=Vector(size), verts=bm.verts)
    o = mesh_obj(name, bm, mat, smooth=False, parent=parent)
    o.location = loc
    o.rotation_euler = rot
    if bev > 0:
        bevel(o, bev, segments)
        weighted_normals(o)
        apply_mods(o)
    uv_cube(o)
    return o


def cylinder(name, r, depth, loc=(0, 0, 0), mat=None, verts=32, rot=(0, 0, 0), bev=0.0, parent=None, r2=None):
    bm = bmesh.new()
    bmesh.ops.create_cone(bm, cap_ends=True, segments=verts, radius1=r, radius2=r if r2 is None else r2, depth=depth)
    o = mesh_obj(name, bm, mat, smooth=True, parent=parent)
    o.location = loc
    o.rotation_euler = rot
    if bev > 0:
        bevel(o, bev, 3, 30)
        weighted_normals(o)
        apply_mods(o)
    uv_cube(o)
    return o


def sphere(name, r, loc=(0, 0, 0), mat=None, seg=32, rings=16, scale=(1, 1, 1), parent=None):
    bm = bmesh.new()
    bmesh.ops.create_uvsphere(bm, u_segments=seg, v_segments=rings, radius=r)
    bmesh.ops.scale(bm, vec=Vector(scale), verts=bm.verts)
    o = mesh_obj(name, bm, mat, smooth=True, parent=parent)
    o.location = loc
    uv_cube(o)
    return o


def torus(name, R, r, loc=(0, 0, 0), mat=None, major=48, minor=12, rot=(0, 0, 0), parent=None):
    bpy.ops.mesh.primitive_torus_add(major_radius=R, minor_radius=r, major_segments=major, minor_segments=minor,
                                     location=loc, rotation=rot)
    o = bpy.context.active_object
    o.name = name
    for p in o.data.polygons:
        p.use_smooth = True
    if mat:
        assign(o, mat)
    if parent:
        o.parent = parent
    return o


def uv_cube(o, size=1.0):
    """Box-project UVs in world-ish metres so tiling textures keep their scale."""
    me = o.data
    if not me.uv_layers:
        me.uv_layers.new(name="UVMap")
    bm = bmesh.new()
    bm.from_mesh(me)
    uv = bm.loops.layers.uv.active
    for f in bm.faces:
        n = f.normal
        ax = max(range(3), key=lambda i: abs(n[i]))
        for l in f.loops:
            co = l.vert.co
            if ax == 0:
                l[uv].uv = (co.y / size, co.z / size)
            elif ax == 1:
                l[uv].uv = (co.x / size, co.z / size)
            else:
                l[uv].uv = (co.x / size, co.y / size)
    bm.to_mesh(me)
    bm.free()


def anchor(name, loc, rot_z_deg=0.0, parent=None):
    """An empty that Unity code looks up by name (position + facing)."""
    e = bpy.data.objects.new(name, None)
    e.empty_display_type = "ARROWS"
    e.empty_display_size = 0.3
    e.location = loc
    e.rotation_euler = (0, 0, math.radians(rot_z_deg))
    link(e)
    if parent:
        e.parent = parent
    return e


def polar(r, deg, z=0.0):
    a = math.radians(deg)
    return Vector((r * math.cos(a), r * math.sin(a), z))


def face_center(o, deg):
    """Rotate an object (whose front faces -Y) so it faces the room centre from angle deg."""
    o.rotation_euler = (0, 0, math.radians(deg - 90))
    return o


# ---------------------------------------------------------------- Poly Haven models

def import_ph(aid, name=None, keep=None, max_tris=None):
    """Import a Poly Haven glTF; join it into one object; record its materials.

    keep: optional predicate on object names to keep only part of a collection."""
    path = glob.glob(os.path.join(PH_MODELS, aid, "*.gltf"))[0]
    before = set(bpy.data.objects)
    bpy.ops.import_scene.gltf(filepath=path)
    new = [o for o in bpy.data.objects if o not in before]
    meshes = [o for o in new if o.type == "MESH" and (keep is None or keep(o.name))]
    # bake parenting into the kept meshes, then drop everything else
    for o in meshes:
        mw = o.matrix_world.copy()
        o.parent = None
        o.matrix_world = mw
    for o in [o for o in new if o not in meshes]:
        bpy.data.objects.remove(o, do_unlink=True)
    active(meshes[0])
    for o in meshes:
        o.select_set(True)
    if len(meshes) > 1:
        bpy.ops.object.join()
    o = bpy.context.active_object
    bpy.ops.object.transform_apply(location=False, rotation=True, scale=True)
    o.name = name or aid
    # put the origin at the bottom centre, so placing it on a floor is easy
    bb = [o.matrix_world @ Vector(v) for v in o.bound_box]
    cx = sum(v.x for v in bb) / 8
    cy = sum(v.y for v in bb) / 8
    mz = min(v.z for v in bb)
    o.data.transform(Matrix.Translation((-cx + o.location.x, -cy + o.location.y, -mz + o.location.z)))
    o.location = (0, 0, 0)
    _record_ph_materials(aid, path, o)
    if max_tris:
        tris = sum(len(p.vertices) - 2 for p in o.data.polygons)
        if tris > max_tris:
            decimate(o, max_tris / tris)
    return o


def _record_ph_materials(aid, gltf_path, o):
    d = json.load(open(gltf_path))
    tex_dir = os.path.dirname(gltf_path)
    alpha_png = glob.glob(os.path.join(tex_dir, "textures", "*_alpha_*.png"))

    def uri(t):
        return os.path.join(tex_dir, d["images"][d["textures"][t["index"]]["source"]]["uri"])

    by_name = {m["name"]: m for m in d["materials"]}
    for slot in o.material_slots:
        bm = slot.material
        if bm is None:
            continue
        src = by_name.get(bm.name.split(".")[0])
        new_name = "PH_" + bm.name.replace(".", "_")
        bm.name = new_name
        if src is None or new_name in MATS:
            continue
        p = src.get("pbrMetallicRoughness", {})
        spec = {"baseColor": p.get("baseColorFactor", [1, 1, 1, 1]), "roughness": 1.0,
                "metallic": p.get("metallicFactor", 1.0), "tiling": [1, 1],
                "doubleSided": bool(src.get("doubleSided")), "alphaClip": src.get("alphaMode") == "MASK",
                "transparent": src.get("alphaMode") == "BLEND", "normalStrength": 1.0, "source": {}}
        if "baseColorTexture" in p:
            spec["source"]["diff"] = uri(p["baseColorTexture"])
        if "metallicRoughnessTexture" in p:
            spec["source"]["arm"] = uri(p["metallicRoughnessTexture"])
        if "normalTexture" in src:
            spec["source"]["nor"] = uri(src["normalTexture"])
        if spec["alphaClip"] and alpha_png:
            spec["source"]["alpha"] = alpha_png[0]
        if spec["transparent"]:
            spec["baseColor"] = [1, 1, 1, 0.15]
            spec["roughness"] = 0.05
        MATS[new_name] = spec
    # glTF importer wires alpha from diffuse jpg (none); give plants their alpha in Blender too
    if alpha_png:
        for slot in o.material_slots:
            nt = slot.material.node_tree
            b = nt.nodes.get("Principled BSDF")
            n = _img_node(nt, alpha_png[0], True)
            nt.links.new(n.outputs["Color"], b.inputs["Alpha"])
            slot.material.blend_method = "CLIP"


def place(o, loc, rot_deg=0.0, scale=1.0):
    o.location = loc
    o.rotation_euler = (0, 0, math.radians(rot_deg))
    o.scale = (scale, scale, scale)
    return o


def duplicate(o, name):
    c = o.copy()
    c.data = o.data
    c.name = name
    link(c)
    return c


def decimate(o, ratio):
    m = o.modifiers.new("Decimate", "DECIMATE")
    m.ratio = ratio
    apply_mods(o)
    return o


# ---------------------------------------------------------------- export

def _portable(spec):
    """Source paths as '$SOURCES/...' or '$REPO/...', so the manifests work on any machine."""
    out = dict(spec)
    src = {}
    for k, v in spec.get("source", {}).items():
        if isinstance(v, str):
            if v.startswith(SOURCES):
                v = "$SOURCES" + v[len(SOURCES):]
            elif v.startswith(REPO):
                v = "$REPO" + v[len(REPO):]
        src[k] = v
    out["source"] = src
    return out


def export(asset, objects=None, armature_anim=False):
    """Export to Assets/MoonResidence/Art/Models/<asset>.fbx and write its material manifest."""
    os.makedirs(MODELS_OUT, exist_ok=True)
    fbx = os.path.join(MODELS_OUT, asset + ".fbx")
    for s in bpy.context.selected_objects:
        s.select_set(False)
    objs = objects or [o for o in bpy.context.scene.objects if o.type in ("MESH", "EMPTY", "ARMATURE")]
    for o in objs:
        o.select_set(True)
    bpy.ops.export_scene.fbx(
        filepath=fbx, use_selection=True, apply_scale_options="FBX_SCALE_ALL",
        axis_forward="-Z", axis_up="Y", bake_space_transform=False,
        object_types={"MESH", "EMPTY", "ARMATURE"}, use_mesh_modifiers=True,
        mesh_smooth_type="FACE", use_tspace=True, add_leaf_bones=False,
        bake_anim=armature_anim, bake_anim_use_all_actions=armature_anim,
        bake_anim_use_nla_strips=False, bake_anim_force_startend_keying=True,
        bake_anim_simplify_factor=0.0, path_mode="STRIP", embed_textures=False)
    used = {s.material.name for o in objs if o.type == "MESH" for s in o.material_slots if s.material}
    manifest = {k: _portable(v) for k, v in MATS.items() if k in used}
    with open(os.path.join(MODELS_OUT, asset + ".materials.json"), "w") as f:
        json.dump(manifest, f, indent=1, sort_keys=True)
    tris = sum(sum(len(p.vertices) - 2 for p in o.evaluated_get(bpy.context.evaluated_depsgraph_get()).data.polygons)
               for o in objs if o.type == "MESH")
    print(f"EXPORT {asset}: {len(objs)} objects, {tris} triangles, {len(manifest)} materials")
    return fbx


# ---------------------------------------------------------------- preview renders

def render(path, cam_loc, look_at, lens=24, res=(1200, 800), samples=48, world=(0.0, 0.0, 0.0), world_strength=1.0,
           exposure=0.0):
    sc = bpy.context.scene
    cam = bpy.data.objects.get("PreviewCam")
    if cam is None:
        cam = bpy.data.objects.new("PreviewCam", bpy.data.cameras.new("PreviewCam"))
        link(cam)
    cam.location = cam_loc
    d = Vector(look_at) - Vector(cam_loc)
    cam.rotation_euler = d.to_track_quat("-Z", "Y").to_euler()
    cam.data.lens = lens
    cam.data.clip_end = 2000
    sc.camera = cam
    sc.render.engine = "CYCLES"
    sc.cycles.device = "CPU"
    sc.cycles.samples = samples
    sc.cycles.use_denoising = False      # Ubuntu's Blender has no OpenImageDenoise
    sc.cycles.use_adaptive_sampling = True
    sc.cycles.max_bounces = 6
    sc.cycles.sample_clamp_indirect = 4.0
    sc.render.film_transparent = False
    sc.render.resolution_x, sc.render.resolution_y = res
    sc.render.resolution_percentage = 100
    sc.view_settings.view_transform = "AgX" if "AgX" in [i.identifier for i in sc.view_settings.bl_rna.properties["view_transform"].enum_items] else "Filmic"
    sc.view_settings.exposure = exposure
    if sc.world is None:
        sc.world = bpy.data.worlds.new("World")
    sc.world.use_nodes = True
    bg = sc.world.node_tree.nodes.get("Background")
    bg.inputs["Color"].default_value = (*world, 1)
    bg.inputs["Strength"].default_value = world_strength
    sc.render.filepath = path
    bpy.ops.render.render(write_still=True)
    print("RENDER", path)


def hide_from_export(o):
    o["preview_only"] = True
    return o
