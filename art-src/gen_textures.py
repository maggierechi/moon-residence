"""Textures made in code (no downloads needed): run with python3 art-src/gen_textures.py.

Writes into MoonResidenceUnity/Assets/MoonResidence/Art/Textures/Generated/:
  poster_moonphases.png   the framed print above the sofa
  tire_weave_normal.png   woven wire-mesh normal map for the rover tyres
  flag_us.png             the Apollo 11 flag (50 stars, 13 stripes)
  plaque_apollo11.png     the plaque on the lander's ladder leg
  goldfoil_normal.png     crinkled foil normal map for the lander
  moon_normal_4k.png      normal map for the globe, from NASA's LOLA elevation map (if downloaded)
"""
import os, sys, math
import numpy as np
from PIL import Image, ImageDraw, ImageFont, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
REPO = os.path.dirname(HERE)
OUT = os.path.join(REPO, "MoonResidenceUnity", "Assets", "MoonResidence", "Art", "Textures", "Generated")
SOURCES = os.environ.get("MR_SOURCES", os.path.join(HERE, "downloads"))
os.makedirs(OUT, exist_ok=True)


def font(size, bold=False):
    for p in ["/usr/share/fonts/truetype/dejavu/DejaVuSans-Bold.ttf" if bold else "/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf",
              "/usr/share/fonts/truetype/liberation/LiberationSans-Regular.ttf"]:
        if os.path.exists(p):
            return ImageFont.truetype(p, size)
    return ImageFont.load_default()


def normal_from_height(h, strength):
    """h: float array 0..1 (tileable); returns an RGB normal map (OpenGL, +Y up)."""
    dx = (np.roll(h, -1, axis=1) - np.roll(h, 1, axis=1)) * strength
    dy = (np.roll(h, -1, axis=0) - np.roll(h, 1, axis=0)) * strength
    n = np.dstack([-dx, dy, np.ones_like(h)])
    n /= np.linalg.norm(n, axis=2, keepdims=True)
    return Image.fromarray(((n * 0.5 + 0.5) * 255).astype(np.uint8), "RGB")


def poster():
    W, H = 1024, 1400
    im = Image.new("RGB", (W, H), (22, 26, 48))
    d = ImageDraw.Draw(im)
    # eight phases in two rows, each a lit disc with a terminator
    r = 90
    for i in range(8):
        cx = 170 + (i % 4) * 228
        cy = 420 + (i // 4) * 300
        ph = i / 8.0
        disc = Image.new("L", (2 * r, 2 * r), 0)
        dd = ImageDraw.Draw(disc)
        dd.ellipse((0, 0, 2 * r - 1, 2 * r - 1), fill=255)
        yy, xx = np.mgrid[-r:r, -r:r] / r
        inside = xx ** 2 + yy ** 2 <= 1
        k = math.cos(2 * math.pi * ph)
        half = np.sqrt(np.clip(1 - yy ** 2, 0, 1))
        lit = (xx > k * half) if ph < 0.5 else (xx < -k * half)
        if i == 0:
            lit = np.zeros_like(inside)
        shade = np.where(inside & lit, 230, np.where(inside, 48, 0)).astype(np.uint8)
        tex = np.random.default_rng(i).normal(0, 10, shade.shape)
        shade = np.clip(shade + tex * (shade > 0), 0, 255).astype(np.uint8)
        moon = Image.fromarray(np.dstack([shade, shade, (shade * 0.95).astype(np.uint8)]), "RGB")
        im.paste(moon, (cx - r, cy - r), Image.fromarray((inside * 255).astype(np.uint8)))
    d.text((W / 2, 150), "PHASES OF THE MOON", font=font(58, True), fill=(235, 228, 210), anchor="mm")
    d.line((260, 210, W - 260, 210), fill=(160, 140, 210), width=4)
    names = ["NEW", "WAXING CRESCENT", "FIRST QUARTER", "WAXING GIBBOUS", "FULL", "WANING GIBBOUS", "LAST QUARTER", "WANING CRESCENT"]
    for i, n in enumerate(names):
        cx = 170 + (i % 4) * 228
        cy = 420 + (i // 4) * 300
        d.text((cx, cy + 125), n, font=font(19), fill=(200, 196, 220), anchor="mm")
    d.text((W / 2, H - 170), "29.5 days, new moon to new moon", font=font(30), fill=(200, 196, 220), anchor="mm")
    d.text((W / 2, H - 110), "SEA OF TRANQUILITY  ·  0.67° N  23.47° E", font=font(22), fill=(150, 146, 180), anchor="mm")
    im.save(os.path.join(OUT, "poster_moonphases.png"))


def tire_weave():
    n = 256
    y, x = np.mgrid[0:n, 0:n] / n
    k = 16
    a = np.sin(2 * math.pi * k * (x + y)) * 0.5 + 0.5
    b = np.sin(2 * math.pi * k * (x - y)) * 0.5 + 0.5
    h = np.maximum(a, b) ** 3
    normal_from_height(h, 2.5).save(os.path.join(OUT, "tire_weave_normal.png"))
    # matching base: dark gaps between bright wires
    c = (60 + 170 * h).astype(np.uint8)
    Image.fromarray(np.dstack([c, c, c]), "RGB").save(os.path.join(OUT, "tire_weave_albedo.png"))


def flag():
    W, H = 1520, 800          # 1.9 : 1, as specified for the US flag
    im = Image.new("RGB", (W, H), (255, 255, 255))
    d = ImageDraw.Draw(im)
    sh = H / 13
    for i in range(13):
        if i % 2 == 0:
            d.rectangle((0, round(i * sh), W, round((i + 1) * sh)), fill=(178, 34, 52))
    cw, ch = W * 0.4, sh * 7
    d.rectangle((0, 0, cw, ch), fill=(60, 59, 110))
    for row in range(9):
        cols = 6 if row % 2 == 0 else 5
        for c in range(cols):
            cx = cw / 12 * (2 * c + 1 + (row % 2))
            cy = ch / 10 * (row + 1)
            r = sh * 0.616 * 0.5 * 0.8
            pts = []
            for k in range(10):
                ang = -math.pi / 2 + k * math.pi / 5
                rr = r if k % 2 == 0 else r * 0.382
                pts.append((cx + rr * math.cos(ang), cy + rr * math.sin(ang)))
            d.polygon(pts, fill=(255, 255, 255))
    im.save(os.path.join(OUT, "flag_us.png"))


def plaque():
    W, H = 1024, 700
    im = Image.new("RGB", (W, H), (196, 198, 202))
    d = ImageDraw.Draw(im)
    rng = np.random.default_rng(3)
    arr = np.array(im).astype(float) + rng.normal(0, 4, (H, W, 1))
    im = Image.fromarray(np.clip(arr, 0, 255).astype(np.uint8))
    d = ImageDraw.Draw(im)
    # two hemispheres of Earth, as on the real plaque (simplified outlines)
    for cx in (330, 694):
        d.ellipse((cx - 150, 70, cx + 150, 370), outline=(40, 40, 44), width=4)
    lines = ["HERE MEN FROM THE PLANET EARTH", "FIRST SET FOOT UPON THE MOON", "JULY 1969, A. D.",
             "WE CAME IN PEACE FOR ALL MANKIND"]
    y = 410
    for ln in lines:
        d.text((W / 2, y), ln, font=font(34, True), fill=(30, 30, 34), anchor="mm")
        y += 48
    sig = ["NEIL A. ARMSTRONG", "MICHAEL COLLINS", "EDWIN E. ALDRIN, JR.", "RICHARD NIXON"]
    for i, s in enumerate(sig):
        d.text((140 + i * 250, 640), s, font=font(17), fill=(40, 40, 44), anchor="mm")
    im.save(os.path.join(OUT, "plaque_apollo11.png"))


def gold_foil():
    n = 512
    rng = np.random.default_rng(11)
    h = np.zeros((n, n))
    for octave, amp in ((8, 1.0), (16, 0.6), (32, 0.35), (64, 0.2)):
        g = rng.random((octave, octave))
        g = np.array(Image.fromarray((g * 255).astype(np.uint8)).resize((n, n), Image.BICUBIC)) / 255.0
        h += amp * np.abs(g - 0.5)
    h = (h - h.min()) / (h.max() - h.min())
    normal_from_height(h, 9.0).save(os.path.join(OUT, "goldfoil_normal.png"))


def bootprint():
    """Apollo boot print: a rounded sole outline with the ribbed tread, pressed into the dust."""
    W, H = 256, 512
    mask = Image.new("L", (W, H), 0)
    d = ImageDraw.Draw(mask)
    d.rounded_rectangle((28, 20, W - 28, H - 20), radius=100, fill=255)
    m = np.array(mask.filter(ImageFilter.GaussianBlur(6))) / 255.0
    y, x = np.mgrid[0:H, 0:W]
    ribs = (np.sin(y / H * 2 * math.pi * 14) * 0.5 + 0.5) ** 2
    height = 1.0 - m * (0.6 + 0.4 * ribs)            # pressed down inside, ridges between the ribs
    rim = np.array(mask.filter(ImageFilter.GaussianBlur(14))) / 255.0
    height += 0.25 * np.clip(rim - m, 0, 1) * 4       # dust pushed up around the edge
    normal_from_height(height, 6.0).save(os.path.join(OUT, "bootprint_normal.png"))
    shade = (150 - 45 * m * (0.6 + 0.4 * ribs)).astype(np.uint8)
    alpha = (np.clip(rim * 1.6, 0, 1) * 255).astype(np.uint8)
    Image.fromarray(np.dstack([shade, shade, (shade * 0.96).astype(np.uint8), alpha]), "RGBA").save(os.path.join(OUT, "bootprint_albedo.png"))


def moon_normal():
    src = os.path.join(SOURCES, "nasa", "ldem_4_uint.tif")
    if not os.path.exists(src):
        print("skip moon normal (no LOLA map)")
        return
    im = Image.open(src)
    h = np.array(im).astype(np.float64)
    h = (h - h.min()) / (h.max() - h.min())
    h = np.array(Image.fromarray((h * 65535).astype(np.uint16)).resize((2048, 1024), Image.BICUBIC)).astype(np.float64) / 65535
    normal_from_height(h, 60.0).save(os.path.join(OUT, "moon_normal_2k.png"))


if __name__ == "__main__":
    poster(); tire_weave(); flag(); plaque(); gold_foil(); bootprint(); moon_normal()
    print("textures written to", OUT)
