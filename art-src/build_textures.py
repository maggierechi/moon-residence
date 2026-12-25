"""Turn the material manifests written by the Blender scripts into Unity-ready textures.

For every Art/Models/<asset>.materials.json this writes textures into Art/Textures/<asset or Shared>/
and a <asset>.unity.json manifest next to the FBX that MoonSetup.cs reads:

  baseMap    colour (+ alpha for cut-out leaves)          jpg / png
  normalMap  OpenGL normal map                             jpg / png
  maskMap    URP Lit "metallic" map: R metallic, G occlusion, A smoothness   png

Textures shared by several assets are written once (keyed by their source file).
Run after the Blender scripts:  python3 art-src/build_textures.py
"""
import os, json, glob, hashlib, shutil
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(HERE)
SOURCES = os.environ.get("MR_SOURCES", os.path.join(HERE, "downloads"))
ART = os.path.join(os.path.dirname(HERE), "MoonResidenceUnity", "Assets", "MoonResidence", "Art")
MODELS = os.path.join(ART, "Models")
TEX = os.path.join(ART, "Textures")
MAX = {"default": 1024, "MR_Regolith": 2048}

done = {}


def out_name(src, kind, size):
    stem = os.path.splitext(os.path.basename(src))[0]
    for suf in ("_1k", "_2k", "_4k", "_diff", "_nor_gl", "_rough", "_arm"):
        stem = stem.replace(suf, "")
    h = hashlib.md5((src + kind + str(size)).encode()).hexdigest()[:6]
    return f"{stem}_{kind}_{h}"


def load(path, size):
    im = Image.open(path)
    if max(im.size) > size:
        im = im.resize((size, size * im.size[1] // im.size[0]), Image.LANCZOS)
    return im


def save(im, folder, name, png):
    os.makedirs(os.path.join(TEX, folder), exist_ok=True)
    fn = name + (".png" if png else ".jpg")
    path = os.path.join(TEX, folder, fn)
    if png:
        im.save(path, optimize=True)
    else:
        im.convert("RGB").save(path, quality=88)
    return os.path.relpath(path, ART).replace(os.sep, "/")


def base_map(src, alpha_src, size, folder):
    key = ("base", src, alpha_src, size)
    if key in done:
        return done[key]
    if src.startswith(os.path.join(TEX, "Generated")):
        rel = os.path.relpath(src, ART).replace(os.sep, "/")       # already in the project
        done[key] = rel
        return rel
    im = load(src, size)
    if alpha_src:
        a = load(alpha_src, size).convert("L").resize(im.size)
        im = im.convert("RGB")
        im.putalpha(a)
        r = save(im, folder, out_name(src, "base", size), True)
    else:
        r = save(im, folder, out_name(src, "base", size), im.mode == "RGBA")
    done[key] = r
    return r


def normal_map(src, size, folder):
    key = ("nor", src, size)
    if key in done:
        return done[key]
    if src.startswith(os.path.join(TEX, "Generated")):
        rel = os.path.relpath(src, ART).replace(os.sep, "/")
        done[key] = rel
        return rel
    r = save(load(src, size).convert("RGB"), folder, out_name(src, "normal", size), False)
    done[key] = r
    return r


def mask_map(arm=None, rough=None, metallic=0.0, rough_mul=1.0, size=1024, folder="Shared"):
    key = ("mask", arm, rough, metallic, rough_mul, size)
    if key in done:
        return done[key]
    if arm:
        a = np.asarray(load(arm, size).convert("RGB")).astype(np.float32) / 255
        ao, rg, mt = a[..., 0], a[..., 1], a[..., 2] * metallic
    else:
        rg = np.asarray(load(rough, size).convert("L")).astype(np.float32) / 255
        ao = np.ones_like(rg)
        mt = np.full_like(rg, metallic)
    sm = 1.0 - np.clip(rg * rough_mul, 0, 1)
    out = np.dstack([mt, ao, np.zeros_like(mt), sm])
    im = Image.fromarray((out * 255).astype(np.uint8), "RGBA")
    r = save(im, folder, out_name(arm or rough, "mask", size), True)
    done[key] = r
    return r


def resolve(p):
    if not isinstance(p, str):
        return p
    p = p.replace("$SOURCES", SOURCES).replace("$REPO", REPO)
    if not os.path.exists(p):                     # an older manifest with absolute paths from another machine
        for marker, base in (("/ph/", SOURCES), ("/nasa/", SOURCES), ("/MoonResidenceUnity/", REPO)):
            if marker in p:
                p = base + p[p.index(marker):]
                break
    return p


def process(manifest_path):
    asset = os.path.basename(manifest_path).replace(".materials.json", "")
    specs = json.load(open(manifest_path))
    out = {}
    for name, s in specs.items():
        src = {k: resolve(v) for k, v in s.get("source", {}).items()}
        size = MAX.get(name, MAX["default"])
        folder = "Shared" if name.startswith("MR_") else asset
        e = {
            "baseColor": s["baseColor"], "metallic": s["metallic"], "smoothness": round(1 - s["roughness"], 3),
            "tiling": s["tiling"], "doubleSided": s["doubleSided"], "alphaClip": s["alphaClip"],
            "transparent": s["transparent"], "normalStrength": s.get("normalStrength", 1.0),
        }
        if "emission" in s:
            e["emission"] = [c * s.get("emissionStrength", 1.0) for c in s["emission"]]
        if src.get("diff"):
            e["baseMap"] = base_map(src["diff"], src.get("alpha"), size, folder)
        if src.get("nor"):
            e["normalMap"] = normal_map(src["nor"], size, folder)
        if src.get("arm") or src.get("rough"):
            e["maskMap"] = mask_map(src.get("arm"), src.get("rough"), s["metallic"], s.get("roughMul", 1.0), size, folder)
        e["name"] = name
        out[name] = e
    path = os.path.join(MODELS, asset + ".unity.json")
    with open(path, "w") as f:          # a list, so Unity's JsonUtility can read it
        json.dump({"materials": [out[k] for k in sorted(out)]}, f, indent=1, sort_keys=True)
    print(f"{asset}: {len(out)} materials")


def macro_noise(size=1024, seed=7):
    """Large-scale light and dark patches for the ground, used as a URP 'detail' map (x2 multiply)."""
    rng = np.random.default_rng(seed)
    acc = np.zeros((size, size), np.float32)
    for octave, amp in ((4, 1.0), (8, 0.6), (16, 0.35), (32, 0.2), (64, 0.1)):
        g = rng.standard_normal((octave, octave)).astype(np.float32)
        g = np.tile(g, (3, 3))                        # wrap so the texture tiles
        im = Image.fromarray(g).resize((size * 3, size * 3), Image.BICUBIC)
        acc += amp * np.asarray(im)[size:2 * size, size:2 * size]
    acc = acc / (acc.std() + 1e-6)
    v = np.clip(128 + acc * 22, 70, 190).astype(np.uint8)
    os.makedirs(os.path.join(TEX, "Terrain"), exist_ok=True)
    Image.fromarray(v, "L").convert("RGB").save(os.path.join(TEX, "Terrain", "regolith_macro.png"), optimize=True)


if __name__ == "__main__":
    macro_noise()
    for d in ("Shared",):
        shutil.rmtree(os.path.join(TEX, d), ignore_errors=True)
    for m in sorted(glob.glob(os.path.join(MODELS, "*.materials.json"))):
        process(m)
    total = sum(os.path.getsize(p) for p in glob.glob(os.path.join(TEX, "**", "*.*"), recursive=True))
    print(f"textures: {total / 1e6:.1f} MB")
