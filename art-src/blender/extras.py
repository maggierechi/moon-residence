"""Rocks (Poly Haven moon rock scans, simplified for phones) and the sky and globe textures from NASA.

  Rocks.fbx         Rock0..Rock6, each about 1 m across; Unity scales and scatters them
  Generated/stars_4k.jpg   NASA SVS Deep Star Maps 2020 (public domain), tone-mapped for a skybox
  Generated/moon_color_4k.jpg   NASA LRO LROC colour mosaic (CGI Moon Kit, public domain)
  Generated/earth_2k.jpg        NASA Blue Marble (public domain)
  Generated/earth_4k.jpg        NASA Blue Marble with clouds, SVS 3615 (public domain)
"""
import sys, os, math
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from common import *
import numpy as np
from PIL import Image

NASA = os.path.join(SOURCES, "nasa")


def rocks():
    reset()
    objs = []
    for i in range(7):
        o = import_ph(f"moon_rock_0{i + 1}", f"Rock{i}")
        dims = max(o.dimensions)
        o.data.transform(Matrix.Scale(1.0 / dims, 4))
        tris = sum(len(p.vertices) - 2 for p in o.data.polygons)
        if tris > 1400:
            decimate(o, 1400 / tris)
        o.location = (i * 1.5, 0, 0)
        objs.append(o)
    export("Rocks", objs)


def sky():
    path = os.path.join(NASA, "starmap_2020_4k.exr")
    if not os.path.exists(path):
        print("skip stars")
        return
    img = bpy.data.images.load(path)
    w, h = img.size
    px = np.array(img.pixels[:], dtype=np.float32).reshape(h, w, 4)[::-1, :, :3]
    px = px * 2.2
    px = px / (1 + px)                       # soft tone map: keeps faint stars, no blown cores
    px = np.clip(px, 0, 1) ** (1 / 2.2)
    Image.fromarray((px * 255).astype(np.uint8)).save(os.path.join(GENERATED, "stars_4k.jpg"), quality=90)
    print("stars written")


def globe_maps():
    src = os.path.join(NASA, "lroc_color_poles_4k.tif")
    if os.path.exists(src):
        Image.open(src).convert("RGB").save(os.path.join(GENERATED, "moon_color_4k.jpg"), quality=90)
    src = os.path.join(NASA, "bluemarble-2048.png")
    if os.path.exists(src):
        Image.open(src).convert("RGB").save(os.path.join(GENERATED, "earth_2k.jpg"), quality=90)
    src = os.path.join(NASA, "earth_clouds_8k.jpg")
    if os.path.exists(src):                  # the Orbit scene sees Earth up close
        Image.open(src).convert("RGB").resize((4096, 2048), Image.LANCZOS).save(os.path.join(GENERATED, "earth_4k.jpg"), quality=88)
    print("globe maps written")


if __name__ == "__main__":
    os.makedirs(GENERATED, exist_ok=True)
    rocks()
    sky()
    globe_maps()
