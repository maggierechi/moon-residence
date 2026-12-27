"""Download the free source assets the Blender scripts build from.

  Poly Haven (CC0, polyhaven.com): furniture, plants and moon-rock scans as glTF 1k; PBR textures.
  NASA Scientific Visualization Studio (public domain): CGI Moon Kit colour map and elevation,
  Deep Star Maps 2020, Blue Marble Earth.

Usage:  python3 art-src/fetch_assets.py art-src/downloads
then:   MR_SOURCES=art-src/downloads blender -b --factory-startup -P art-src/blender/pod.py   (etc., see art-src/README.md)

The downloads are not committed: only the exported models and the textures Unity uses are.
"""
import json, os, sys, urllib.request

UA = {"User-Agent": "asset-fetch/1.0"}        # Poly Haven refuses the default Python user agent


def op(u):
    return urllib.request.urlopen(urllib.request.Request(u, headers=UA))


OUT = sys.argv[1] if len(sys.argv) > 1 else os.path.join(os.path.dirname(os.path.abspath(__file__)), "downloads")
PH = os.path.join(OUT, "ph")

MODELS = ["sofa_02", "throw_pillows_01", "modern_coffee_table_01", "mid_century_lounge_chair", "side_table_01",
          "modern_ceiling_lamp_01", "potted_plant_04", "calathea_orbifolia_01", "anthurium_botany_01", "ceramic_vase_01",
          "standing_picture_frame_01", "hanging_picture_frame_01", "wall_clock", "metal_stool_02", "alarm_clock_01",
          "wooden_display_shelves_01", "moon_rock_01", "moon_rock_02", "moon_rock_03", "moon_rock_04", "moon_rock_05",
          "moon_rock_06", "moon_rock_07"]
TEXTURES = {"moon_01": "2k", "moon_dusted_02": "2k", "moon_footprints_01": "1k", "moon_track_01": "1k",
            "moon_flat_macro_01": "1k", "herringbone_parquet": "1k", "wool_boucle": "1k", "rough_linen": "1k",
            "knitted_fleece": "1k", "waffle_pique_cotton": "1k", "leather_white": "1k", "metal_plate": "1k",
            "terrazzo_tiles": "1k", "marble_01": "1k", "ash_veneer": "1k", "beige_wall_001": "1k"}
ALPHA = ["calathea_orbifolia_01", "anthurium_botany_01"]     # leaf cut-outs are a separate map

SVS = "https://assets.science.nasa.gov/content/dam/science/cds/svs/a000000/"
NASA = {
    "lroc_color_poles_4k.tif": SVS + "a004700/a004720/lroc_color_poles_4k.tif",   # CGI Moon Kit (SVS 4720)
    "ldem_4_uint.tif": SVS + "a004700/a004720/ldem_4_uint.tif",
    "starmap_2020_4k.exr": SVS + "a004800/a004851/starmap_2020_4k.exr",            # Deep Star Maps 2020 (SVS 4851)
    "bluemarble-2048.png": SVS + "a002900/a002915/bluemarble-2048.png",            # Blue Marble (SVS 2915)
    "earth_clouds_8k.jpg": SVS + "a003600/a003615/flat_earth_Largest_still.0330.jpg",  # Blue Marble with clouds (SVS 3615), seen from the ISS
}


def get(url, path):
    if os.path.exists(path) and os.path.getsize(path) > 0:
        return
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with op(url) as r, open(path + ".part", "wb") as f:
        f.write(r.read())
    os.replace(path + ".part", path)


def files(aid):
    return json.load(op(f"https://api.polyhaven.com/files/{aid}"))


def main():
    for m in MODELS:
        info = files(m)
        g = info["gltf"]["1k"]["gltf"]
        base = os.path.join(PH, "models", m)
        get(g["url"], os.path.join(base, os.path.basename(g["url"])))
        for rel, inc in g["include"].items():
            get(inc["url"], os.path.join(base, rel))
        if m in ALPHA:
            for key in ("alpha", "Alpha"):
                if key in info and "1k" in info[key]:
                    fmts = info[key]["1k"]
                    fmt = "png" if "png" in fmts else next(iter(fmts))
                    get(fmts[fmt]["url"], os.path.join(base, "textures", f"{m}_alpha_1k.{fmt}"))
        print("model", m, flush=True)
    for t, res in TEXTURES.items():
        f = files(t)
        for key, name in [("Diffuse", "diff"), ("nor_gl", "nor_gl"), ("Rough", "rough"), ("AO", "ao"), ("arm", "arm")]:
            if key in f and res in f[key]:
                fmt = "jpg" if "jpg" in f[key][res] else ("png" if "png" in f[key][res] else None)
                if fmt:
                    get(f[key][res][fmt]["url"], os.path.join(PH, "textures", t, f"{t}_{name}_{res}.{fmt}"))
        print("texture", t, flush=True)
    for name, url in NASA.items():
        get(url, os.path.join(OUT, "nasa", name))
        print("nasa", name, flush=True)


if __name__ == "__main__":
    main()
