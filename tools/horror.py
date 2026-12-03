"""Analog-horror style 1920x1080 picture for Untraceable SMP, painted with 16x16 block textures,
then run through a VHS filter (grain, scanlines, colour fringing, tracking glitches, REC overlay).
Run: python3 tools/horror.py -> tools/untraceable_horror.png and tools/untraceable_horror_logo.png"""
import math
import os
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(__file__)
W, H = 1920, 1080
HZ = 610
R = random.Random(404)


# ---------------------------------------------------------------- 16x16 textures (more detail than before)
def noise_tex(base, amp, seed):
    rng = np.random.default_rng(seed)
    t = np.zeros((16, 16, 3), np.float32)
    t[:] = base
    t += rng.normal(0, amp, (16, 16, 1))
    return t


def img(t):
    return Image.fromarray(np.clip(t, 0, 255).astype(np.uint8), "RGB").convert("RGBA")


def t_grass_top(seed=1):
    t = noise_tex((70, 104, 52), 13, seed)
    rng = np.random.default_rng(seed + 7)
    for _ in range(26):
        x, y = rng.integers(0, 16, 2)
        t[y, x] += rng.choice((-26, 20))
    return img(t)


def t_grass_side(seed=2):
    t = noise_tex((118, 84, 58), 12, seed)
    g = noise_tex((70, 104, 52), 12, seed + 1)
    rng = np.random.default_rng(seed + 3)
    for x in range(16):
        d = 3 + rng.integers(0, 3)
        t[:d, x] = g[:d, x]
    for _ in range(10):
        x, y = rng.integers(0, 16), rng.integers(6, 16)
        t[y, x] = (150, 150, 150)
    return img(t)


def t_dirt(seed=3):
    t = noise_tex((118, 84, 58), 15, seed)
    rng = np.random.default_rng(seed)
    for _ in range(12):
        x, y = rng.integers(0, 16, 2)
        t[y, x] = (90, 62, 40)
    return img(t)


def t_path(seed=4):
    t = noise_tex((140, 112, 70), 12, seed)
    return img(t)


def t_stone_bricks(seed=5):
    t = noise_tex((120, 120, 122), 8, seed)
    for y in (3, 7, 11, 15):
        t[y, :] = (74, 74, 78)
    for row, off in ((0, 0), (4, 4), (8, 0), (12, 4)):
        for x in (off + 7, off + 15):
            t[row:row + 3, x % 16] = (80, 80, 84)
    t[0, :] += 12
    return img(t)


def t_deepslate(seed=6):
    return img(noise_tex((58, 58, 66), 9, seed))


def t_log(seed=7):
    t = noise_tex((58, 42, 28), 7, seed)
    for x in (2, 6, 9, 13):
        t[:, x] *= 0.7
    return img(t)


def t_leaves(seed=8, col=(36, 62, 44)):
    t = noise_tex(col, 18, seed)
    rng = np.random.default_rng(seed)
    holes = rng.random((16, 16)) < 0.18
    t[holes] *= 0.35
    return img(t)


def t_planks(seed=9):
    t = noise_tex((150, 120, 74), 7, seed)
    for y in (3, 7, 11, 15):
        t[y, :] *= 0.62
    for row, x in ((0, 5), (4, 12), (8, 3), (12, 9)):
        t[row:row + 3, x] *= 0.62
    return img(t)


def t_moon():
    t = np.zeros((16, 16, 3), np.float32)
    t[:] = (232, 232, 216)
    rng = np.random.default_rng(11)
    t += rng.normal(0, 7, (16, 16, 1))
    for cx, cy, r in ((4, 5, 1), (10, 4, 1), (11, 10, 2), (5, 11, 1)):
        for y in range(16):
            for x in range(16):
                if (x - cx) ** 2 + (y - cy) ** 2 <= r * r:
                    t[y, x] -= 30
    return img(t)


TEX = {"grass_top": [t_grass_top(i) for i in range(4)], "grass_side": [t_grass_side(i) for i in range(3)],
       "dirt": [t_dirt(i) for i in range(2)], "path": [t_path(i) for i in range(2)],
       "stone_bricks": [t_stone_bricks()], "deepslate": [t_deepslate()], "log": [t_log()],
       "leaves": [t_leaves(i) for i in range(3)], "planks": [t_planks()]}
_cache = {}


def block(name, s, shade=1.0, fog=0.0, fogc=(40, 46, 52), variant=None):
    v = variant if variant is not None else R.randrange(len(TEX[name]))
    key = (name, v, s, round(shade, 2), round(fog, 2), fogc)
    if key not in _cache:
        a = np.asarray(TEX[name][v].resize((s, s), Image.NEAREST)).astype(np.float32)
        a[..., :3] = a[..., :3] * shade * (1 - fog) + np.array(fogc) * fog
        _cache[key] = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8), "RGBA")
    return _cache[key]


canvas = Image.new("RGBA", (W, H))


def put(name, x, y, s, **kw):
    canvas.alpha_composite(block(name, s, **kw), (int(x), int(y)))


def fog_at(y):
    return (40, 46, 52)


# ---------------------------------------------------------------- sky
sky = np.zeros((H, W, 4), np.float32)
for y in range(H):
    t = min(1, y / HZ)
    top, low = np.array((6, 8, 14)), np.array((44, 52, 58))
    sky[y, :, :3] = top + (low - top) * t ** 1.6
sky[..., 3] = 255
canvas = Image.fromarray(sky.astype(np.uint8), "RGBA")
d = ImageDraw.Draw(canvas)
for _ in range(260):
    x, y = R.randrange(W), int(abs(R.gauss(0, 0.5)) * HZ * 0.7)
    b = R.randint(90, 200)
    d.rectangle([x, y, x + 1, y + 1], fill=(b, b, b, 255))

# moon, big and pixel-crisp, with a cold halo
MX, MY, MS = 1330, 120, 256
halo = Image.new("RGBA", (W, H), (0, 0, 0, 0))
ImageDraw.Draw(halo).ellipse([MX - 260, MY - 260, MX + MS + 260, MY + MS + 260], fill=(190, 205, 215, 60))
ImageDraw.Draw(halo).ellipse([MX - 90, MY - 90, MX + MS + 90, MY + MS + 90], fill=(220, 230, 235, 70))
canvas.alpha_composite(halo.filter(ImageFilter.GaussianBlur(70)))
canvas.alpha_composite(t_moon().resize((MS, MS), Image.NEAREST), (MX, MY))

# blocky clouds drifting over the moon
for layer, (yy, alpha, sz) in enumerate(((MY + 150, 200, 24), (MY + 40, 150, 20), (260, 120, 28), (90, 110, 22))):
    cl = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    cd = ImageDraw.Draw(cl)
    x = R.randint(-200, 0) + layer * 300
    while x < W:
        w = R.randint(6, 18) * sz
        h = R.randint(1, 3) * sz
        cd.rectangle([x, yy, x + w, yy + h], fill=(34, 40, 48, alpha // 2))
        cd.rectangle([x + sz * 2, yy - sz, x + w - sz * 3, yy], fill=(34, 40, 48, alpha // 2))
        x += w + R.randint(4, 30) * sz
    canvas.alpha_composite(cl)

# a faint crack in the sky, barely there
pts, x, y = [], 520, 40
while y < 380:
    pts.append((x, y))
    y += R.uniform(18, 34)
    x += R.uniform(-22, 18)
g = Image.new("RGBA", (W, H), (0, 0, 0, 0))
ImageDraw.Draw(g).line(pts, fill=(150, 90, 200, 90), width=24)
canvas.alpha_composite(g.filter(ImageFilter.GaussianBlur(18)))
ImageDraw.Draw(canvas).line(pts, fill=(200, 190, 220, 150), width=2)

# ---------------------------------------------------------------- far hills and the dead city
for bs, base, amp, shade, fog, seed in ((10, HZ - 60, 70, 0.5, 0.72, 1), (14, HZ - 24, 46, 0.45, 0.55, 2)):
    rr = random.Random(seed)
    ph = [rr.uniform(0, 6.3) for _ in range(5)]
    for x in range(0, W, bs):
        top = base - abs(sum(math.sin(x / W * math.pi * f + ph[i]) * amp / f ** 0.6 for i, f in enumerate((2, 3, 5, 9, 15))))
        top = int(top) - int(top) % bs
        for y in range(top, HZ + 30, bs):
            put("deepslate", x, y, bs, shade=shade, fog=fog)
# the city: dark silhouettes with only a few windows still lit
S = 8
cx0 = 330
glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
ImageDraw.Draw(glow).ellipse([cx0 - 80, HZ - 150, cx0 + 520, HZ + 60], fill=(140, 40, 30, 70))
canvas.alpha_composite(glow.filter(ImageFilter.GaussianBlur(60)))
x = cx0
while x < cx0 + 440:
    w, h = R.randint(3, 6), R.randint(5, 13)
    if cx0 + 190 < x < cx0 + 230:
        h = 30
    for i in range(w):
        for j in range(h):
            put("stone_bricks", x + i * S, HZ + 6 - (j + 1) * S, S, shade=0.35, fog=0.55)
    for k in range(R.randint(0, 2)):
        wx, wy = x + R.randint(1, w - 1) * S, HZ + 6 - R.randint(2, h) * S
        ImageDraw.Draw(canvas).rectangle([wx + 2, wy + 2, wx + S - 3, wy + S - 3], fill=(230, 160, 80, 255))
    x += w * S + R.choice((0, S))

# ---------------------------------------------------------------- ground: grass blocks receding to the horizon
y = HZ
while y < H:
    s = max(8, int(8 + (y - HZ) * 0.21))
    off = (R.randrange(s)) if s < 30 else 0
    for x in range(-off, W + s, s):
        dist = (y - HZ) / (H - HZ)
        sh = 0.42 + dist * 0.55
        fg = max(0.0, 0.5 - dist * 1.6)
        name = "grass_top"
        put(name, x, y, s, shade=sh, fog=fg)
    y += s

# the dirt path from the viewer toward the figure
def path_x(yy):
    t = (yy - HZ) / (H - HZ)
    return 1120 + (760 - 1120) * t ** 0.9


y = HZ + 20
while y < H:
    s = max(8, int(8 + (y - HZ) * 0.21))
    px = path_x(y)
    for k in range(-1, 1):
        dist = (y - HZ) / (H - HZ)
        put("path", px + k * s, y, s, shade=0.4 + dist * 0.5, fog=max(0, 0.5 - dist * 1.6))
    y += s

# ---------------------------------------------------------------- tree lines left and right
def tree(x, base, s, shade, fog):
    h = R.randint(5, 8)
    for j in range(h):
        put("log", x, base - (j + 1) * s, s, shade=shade, fog=fog)
    for j, wdt in enumerate((2, 2, 2, 1, 1, 0, 0)):
        for i in range(-wdt, wdt + 1):
            put("leaves", x + i * s, base - (h - 4 + j) * s - s, s, shade=shade * 1.1, fog=fog)


for k in range(26):  # far line
    x = R.choice((R.randint(-40, 360), R.randint(900, 1960)))
    tree(x, HZ + 10, R.choice((8, 9, 10)), 0.3, 0.55)
for k in range(9):  # nearer
    x = R.choice((R.randint(-60, 260), R.randint(1520, 1980)))
    tree(x, HZ + 70 + R.randint(0, 30), R.choice((14, 16)), 0.24, 0.3)

# fence posts receding from the left foreground
for i in range(11):
    t = i / 10
    yb = int(H + 40 - (H + 40 - (HZ + 40)) * t ** 0.75)
    s = max(6, int(56 * (1 - t) ** 1.3 + 6))
    x = int(120 + (700 - 120) * t ** 0.8)
    for j in range(3):
        put("planks", x, yb - (j + 1) * s, s, shade=0.6, fog=0.3 * t)
    if i < 10:
        t2 = (i + 1) / 10
        x2 = int(120 + (700 - 120) * t2 ** 0.8)
        yb2 = int(H + 40 - (H + 40 - (HZ + 40)) * t2 ** 0.75)
        s2 = max(6, int(56 * (1 - t2) ** 1.3 + 6))
        for frac in (2.2, 1.2):
            ImageDraw.Draw(canvas).line([(x + s // 2, yb - frac * s), (x2 + s2 // 2, yb2 - frac * s2)],
                                        fill=(96, 74, 46, 255), width=max(2, s // 5))

# ---------------------------------------------------------------- the figure in the field
FX, FY = 1112, HZ + 46
u = 4
k = (6, 6, 8, 255)
d = ImageDraw.Draw(canvas)
d.rectangle([FX - 2 * u, FY - 15 * u, FX + 2 * u, FY], fill=k)                 # legs, too long
d.rectangle([FX - 2 * u, FY - 28 * u, FX + 2 * u, FY - 15 * u], fill=k)        # body
d.rectangle([FX - 4 * u, FY - 28 * u, FX - 2 * u, FY - 11 * u], fill=k)        # arms hanging too low
d.rectangle([FX + 2 * u, FY - 28 * u, FX + 4 * u, FY - 11 * u], fill=k)
d.rectangle([FX - 3 * u, FY - 34 * u, FX + 3 * u, FY - 28 * u], fill=k)        # head
d.rectangle([FX - 2 * u, FY - 31 * u, FX - u, FY - 30 * u], fill=(235, 235, 235, 255))  # white eyes
d.rectangle([FX + u, FY - 31 * u, FX + 2 * u, FY - 30 * u], fill=(235, 235, 235, 255))

# close foreground: a raised grass ledge (bottom right) and a big oak, so the textures read up close
L = 84
for i in range(8):
    top = 2 if i < 5 else 1
    for j in range(top):
        name = "grass_side" if j == top - 1 else "dirt"
        put(name, W - 8 * L + i * L + 40, H - (j + 1) * L - 40, L, shade=0.8)
    put("grass_top", W - 8 * L + i * L + 40, H - (top + 1) * L + 30 + L - 14, L, shade=0.5) if False else None
TS = 34
tx, tb = W - 300, H - 2 * L - 40
for j in range(9):
    put("log", tx, tb - (j + 1) * TS, TS, shade=0.62)
for j, wdt in enumerate((4, 4, 4, 3, 3, 2, 1)):
    for i in range(-wdt, wdt + 1):
        if R.random() < 0.94:
            put("leaves", tx + i * TS, tb - (4 + j) * TS - TS, TS, shade=0.62)
# moonlight wash + depth fog band at the horizon
fogl = Image.new("RGBA", (W, H), (0, 0, 0, 0))
fd = ImageDraw.Draw(fogl)
for y in range(HZ - 60, HZ + 140):
    a = int(50 * math.exp(-((y - HZ - 30) / 60) ** 2))
    fd.line([(0, y), (W, y)], fill=(120, 130, 135, a))
canvas.alpha_composite(fogl)
base_img = canvas.convert("RGB")


# ---------------------------------------------------------------- VHS / analog horror filter
def vhs(im, seed=7, osd=True):
    rng = np.random.default_rng(seed)
    a = np.asarray(im).astype(np.float32)
    # desaturate and push toward a cold green-grey
    lum = a.mean(axis=2, keepdims=True)
    a = a * 0.45 + lum * 0.55
    a = a * np.array((0.93, 1.02, 0.98))
    a = np.clip((a - 6) * 1.22, 0, 255)  # lift mids, crush blacks
    # chromatic aberration
    r = np.roll(a[..., 0], 3, axis=1)
    b = np.roll(a[..., 2], -3, axis=1)
    a = np.stack((r, a[..., 1], b), -1)
    # tracking glitches: a few bands shifted sideways
    for _ in range(4):
        y0 = rng.integers(0, H - 30)
        hgt = rng.integers(3, 18)
        a[y0:y0 + hgt] = np.roll(a[y0:y0 + hgt], rng.integers(-40, 40), axis=1)
        a[y0:y0 + hgt] *= 1.15
    # bottom tracking noise bar
    a[H - 26:H - 8] = a[H - 26:H - 8] * 0.5 + rng.normal(110, 60, (18, W, 1))
    # grain + scanlines
    a += rng.normal(0, 13, (H, W, 1))
    a[::3] *= 0.8
    # vignette
    yy, xx = np.mgrid[0:H, 0:W]
    v = 1 - 0.45 * (((xx - W / 2) / (W / 2)) ** 2 + ((yy - H / 2) / (H / 2)) ** 2) ** 1.2
    a *= np.clip(v, 0.25, 1)[..., None]
    out = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8), "RGB").filter(ImageFilter.GaussianBlur(0.7))
    if osd:
        dd = ImageDraw.Draw(out)
        try:
            f = ImageFont.truetype("DejaVuSansMono-Bold.ttf", 46)
        except OSError:
            f = ImageFont.truetype("/usr/share/fonts/truetype/dejavu/DejaVuSansMono-Bold.ttf", 46)
        def txt(xy, s, col=(235, 235, 235)):
            dd.text((xy[0] + 3, xy[1] + 3), s, font=f, fill=(0, 0, 0))
            dd.text(xy, s, font=f, fill=col)
        txt((70, 60), "PLAY ▶")
        dd.ellipse([W - 300, 66, W - 262, 104], fill=(220, 30, 30))
        txt((W - 245, 60), "REC")
        txt((70, H - 120), "DEC 03 2026   03:14 AM")
        txt((W - 420, H - 120), "SP  0:00:13")
    return out


if __name__ == "__main__":
    plain = vhs(base_img)
    plain.save(os.path.join(HERE, "untraceable_horror.png"))
    logo_path = os.path.join(HERE, "user_logo.png")
    if os.path.exists(logo_path):
        lg = Image.open(logo_path).convert("RGBA")
        lw = int(W * 0.5)
        lg = lg.resize((lw, int(lw * lg.height / lg.width)), Image.LANCZOS)
        withlogo = base_img.convert("RGBA")
        sh = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        sh.paste((0, 0, 0, 200), ((W - lw) // 2 + 8, 160 + 10), lg.split()[3].point(lambda a: 200 if a > 20 else 0))
        withlogo.alpha_composite(sh.filter(ImageFilter.GaussianBlur(10)))
        withlogo.alpha_composite(lg, ((W - lw) // 2, 160))
        vhs(withlogo.convert("RGB"), seed=8).save(os.path.join(HERE, "untraceable_horror_logo.png"))
    print("done")
