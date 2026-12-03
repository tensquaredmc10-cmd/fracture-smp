"""Paints the Untraceable SMP title-screen panorama with procedural 16x16 block textures.
Outputs:
  - assets/minecraft/textures/gui/title/background/panorama_0..5.png  (1024x1024 cube faces)
  - tools/untraceable_title.png  (1920x1080 thumbnail with the user's logo)
  - tools/panorama_equirect.png  (the 360 painting, for checking)
Run: python3 tools/panorama.py"""
import math
import os
import random

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.join(os.path.dirname(__file__), "..")
PANO = os.path.join(ROOT, "src", "main", "resources", "assets", "minecraft", "textures", "gui", "title", "background")
W, H = 4096, 2048          # equirect canvas: 360 x 180 degrees
HZ = 1024                  # horizon row
GROUND = HZ + 18           # where the middle-distance scenery stands
R = random.Random(1337)
NR = np.random.default_rng(1337)


# ------------------------------------------------------------------ textures
def tex(base, noise=18, seed=None):
    rng = np.random.default_rng(seed if seed is not None else R.randint(0, 1 << 30))
    t = np.zeros((16, 16, 3), dtype=np.int32)
    t[:] = base
    t += rng.integers(-noise, noise + 1, (16, 16, 1))
    return t


def finish(t):
    return Image.fromarray(np.clip(t, 0, 255).astype(np.uint8), "RGB").convert("RGBA")


def stone_bricks():
    t = tex((118, 118, 120), 12)
    for y in (3, 7, 11, 15):
        t[y, :] = (72, 72, 76)
    for row, off in ((0, 0), (4, 4), (8, 0), (12, 4)):
        for x in (off + 7, off + 15):
            t[row:row + 3, x % 16] = (80, 80, 84)
    t[0, :] += 14
    return finish(t)


def deepslate_bricks():
    t = tex((62, 62, 70), 10)
    for y in (3, 7, 11, 15):
        t[y, :] = (34, 34, 40)
    for row, off in ((0, 2), (4, 6), (8, 2), (12, 6)):
        for x in (off + 7, off + 15):
            t[row:row + 3, x % 16] = (38, 38, 44)
    return finish(t)


def cobble():
    t = tex((112, 112, 112), 22)
    rng = np.random.default_rng(5)
    for _ in range(14):
        x, y = rng.integers(0, 16, 2)
        t[y, max(0, x - 2):x + 2] = (70, 70, 72)
    return finish(t)


def planks(col):
    t = tex(col, 10)
    dark = tuple(int(c * 0.62) for c in col)
    for y in (3, 7, 11, 15):
        t[y, :] = dark
    for row, x in ((0, 5), (4, 12), (8, 3), (12, 9)):
        t[row:row + 3, x] = dark
    return finish(t)


def log_side(col):
    t = tex(col, 8)
    for x in range(0, 16, 3):
        t[:, x] = [int(c * 0.7) for c in col]
    return finish(t)


def grass_top():
    t = tex((72, 112, 48), 20)
    return finish(t)


def grass_side():
    t = tex((122, 86, 58), 16)
    t[:4] = tex((72, 112, 48), 18)[:4]
    for x in range(16):
        if R.random() < 0.5:
            t[4, x] = (72, 112, 48)
    return finish(t)


def leaves(col=(46, 86, 40)):
    t = tex(col, 26)
    rng = np.random.default_rng(9)
    holes = rng.random((16, 16)) < 0.12
    t[holes] = [int(c * 0.45) for c in col]
    return finish(t)


def netherrack():
    t = tex((110, 42, 42), 24)
    return finish(t)


def blackstone():
    t = tex((40, 34, 42), 12)
    return finish(t)


def lava():
    t = tex((230, 110, 20), 30)
    rng = np.random.default_rng(3)
    hot = rng.random((16, 16)) < 0.25
    t[hot] = (255, 200, 60)
    return finish(t)


def window(lit=True):
    t = tex((50, 40, 30), 4)
    if lit:
        t[2:14, 2:14] = tex((255, 170, 70), 25)[2:14, 2:14]
        t[7:9, 2:14] = (60, 40, 25)
        t[2:14, 7:9] = (60, 40, 25)
    else:
        t[2:14, 2:14] = (30, 30, 46)
    return finish(t)


def purple_wool():
    return finish(tex((122, 42, 170), 10))


def glow():
    return finish(tex((250, 210, 120), 25))


def wheat():
    t = tex((150, 140, 60), 20)
    rng = np.random.default_rng(21)
    for x in range(0, 16, 2):
        t[:, x] = (190, 170, 70)
        t[0:4, x] = (214, 196, 96)
    t[12:, :] = (96, 70, 44)
    return finish(t)


def hay():
    t = tex((196, 160, 50), 16)
    for y in (3, 12):
        t[y, :] = (120, 60, 30)
    return finish(t)


def farmland():
    t = tex((92, 62, 40), 10)
    for y in (2, 6, 10, 14):
        t[y, :] = (70, 46, 30)
    return finish(t)


TEX = {
    "stone_bricks": stone_bricks(), "deepslate": deepslate_bricks(), "cobble": cobble(),
    "oak": planks((160, 128, 78)), "dark_oak": planks((66, 44, 22)), "spruce": planks((110, 80, 48)),
    "log": log_side((96, 70, 42)), "spruce_log": log_side((58, 40, 24)),
    "grass_top": grass_top(), "grass_side": grass_side(), "dirt": finish(tex((122, 86, 58), 18)),
    "leaves": leaves(), "spruce_leaves": leaves((36, 62, 44)), "netherrack": netherrack(),
    "blackstone": blackstone(), "lava": lava(), "win": window(True), "win_dark": window(False),
    "wool": purple_wool(), "glow": glow(), "wheat": wheat(), "hay": hay(), "farmland": farmland(),
}
_cache = {}


def block_img(name, size, shade=1.0, fog=0.0, fogc=(40, 48, 58), tint=None):
    key = (name, size, round(shade, 2), round(fog, 2), fogc, tint)
    if key in _cache:
        return _cache[key]
    im = TEX[name].resize((size, size), Image.NEAREST)
    a = np.asarray(im).astype(np.float32)
    rgb = a[..., :3] * shade
    if tint:
        rgb = rgb * (1 - tint[1]) + np.array(tint[0]) * tint[1]
    rgb = rgb * (1 - fog) + np.array(fogc) * fog
    a[..., :3] = rgb
    out = Image.fromarray(np.clip(a, 0, 255).astype(np.uint8), "RGBA")
    _cache[key] = out
    return out


# ------------------------------------------------------------------ canvas helpers
canvas = Image.new("RGBA", (W, H))


def put(name, x, y, s, **kw):
    """Draw a block; x wraps around the 360 seam."""
    im = block_img(name, s, **kw)
    canvas.alpha_composite(im, (int(x) % W, int(y)))
    if int(x) % W + s > W:
        canvas.alpha_composite(im, (int(x) % W - W, int(y)))


def lon_x(deg):
    return int((deg + 180) / 360 * W) % W


def sky_color(y):
    t = max(0.0, min(1.0, y / HZ))
    top, mid, low = np.array((5, 7, 14)), np.array((18, 24, 38)), np.array((62, 72, 82))
    if t < 0.6:
        c = top + (mid - top) * (t / 0.6)
    else:
        c = mid + (low - mid) * ((t - 0.6) / 0.4) ** 1.3
    return tuple(int(v) for v in c)


# ------------------------------------------------------------------ sky
sky = np.zeros((H, W, 4), dtype=np.uint8)
for y in range(H):
    sky[y, :, :3] = sky_color(min(y, HZ))
    sky[y, :, 3] = 255
canvas = Image.fromarray(sky, "RGBA")
d = ImageDraw.Draw(canvas)
for _ in range(2600):  # stars, denser high up
    x = R.randrange(W)
    y = int(abs(R.gauss(0, 0.45)) * HZ * 0.8)
    if y < HZ - 150:
        b = R.randint(120, 255)
        s = 2 if R.random() < 0.85 else 3
        d.rectangle([x, y, x + s - 1, y + s - 1], fill=(b, b, min(255, b + 30), 255))
# blocky moon (left side)
mx, my, ms = lon_x(-95), 380, 144
halo = Image.new("RGBA", (W, H), (0, 0, 0, 0))
ImageDraw.Draw(halo).ellipse([mx - 160, my - 160, mx + ms + 160, my + ms + 160], fill=(200, 180, 255, 70))
canvas.alpha_composite(halo.filter(ImageFilter.GaussianBlur(60)))
for i in range(8):
    for j in range(8):
        c = 225 + R.randint(-20, 15)
        if (i, j) in ((2, 2), (5, 3), (3, 5), (6, 6)):
            c -= 45
        d.rectangle([mx + i * 18, my + j * 18, mx + i * 18 + 17, my + j * 18 + 17], fill=(c, c, c + 12, 255))
# the fracture in the sky (front-right, above the city)
pts, x, y = [], lon_x(24), 150
while y < HZ - 260:
    pts.append((x, y))
    y += R.uniform(26, 52)
    x += R.uniform(-34, 30)
g = Image.new("RGBA", (W, H), (0, 0, 0, 0))
gd = ImageDraw.Draw(g)
gd.line(pts, fill=(150, 90, 210, 120), width=40)
for i in range(1, len(pts) - 1, 3):  # branches
    bx, by = pts[i]
    gd.line([(bx, by), (bx + R.choice((-1, 1)) * R.uniform(60, 140), by + R.uniform(30, 90))], fill=(150, 90, 210, 90), width=16)
canvas.alpha_composite(g.filter(ImageFilter.GaussianBlur(45)))
d = ImageDraw.Draw(canvas)
d.line(pts, fill=(215, 205, 235, 200), width=4)
for i in range(1, len(pts) - 1, 3):
    bx, by = pts[i]
d.line(pts, fill=(240, 240, 250, 230), width=2)
# a cold, faint glow low on the horizon (moonlit mist), nothing burning
gl = Image.new("RGBA", (W, H), (0, 0, 0, 0))
ImageDraw.Draw(gl).rectangle([0, HZ - 160, W, HZ + 60], fill=(150, 170, 185, 40))
canvas.alpha_composite(gl.filter(ImageFilter.GaussianBlur(70)))


# ------------------------------------------------------------------ far mountains (wrap-safe periodic noise)
def periodic(x, seed, amp, freqs):
    rr = random.Random(seed)
    v = 0
    for f in freqs:
        v += math.sin(2 * math.pi * f * x / W + rr.uniform(0, 6.28)) * amp / f ** 0.7
    return v


for layer, (bs, base, amp, shade, fog, name, seed) in enumerate((
        (12, HZ - 70, 110, 0.55, 0.62, "deepslate", 1),
        (16, HZ - 30, 80, 0.6, 0.45, "cobble", 2))):
    for x in range(0, W, bs):
        top = int(base - abs(periodic(x, seed, amp, (2, 3, 5, 9, 17))))
        top -= top % bs
        for y in range(top, GROUND + 40, bs):
            put(name, x, y, bs, shade=shade, fog=fog, fogc=sky_color(HZ - 40))


# ------------------------------------------------------------------ foreground ground (blocks grow toward the viewer)
y = HZ + 8
row = 0
while y < H:
    s = max(10, int(10 + (y - HZ) * 0.17))
    for x in range(0, W + s, s):
        lon = (x / W) * 360 - 180
        ashen = 125 < abs(lon) or abs(lon) > 235
        name = "netherrack" if (ashen and R.random() < 0.7) else ("blackstone" if ashen else "grass_top")
        if not ashen and R.random() < 0.025:
            name = "dirt"
        if not ashen and 0 < (lon % 360) < 0 + 1:
            name = "dirt"
        put(name, x, y, s, shade=max(0.22, 0.5 - (y - HZ) / 2600), fog=max(0.0, 0.35 - (y - HZ) / 1200))
    # the road out of the city gate
    rs = s
    for k in range(-1, 1):
        put("cobble", lon_x(0) + k * rs, y, rs, shade=max(0.25, 0.5 - (y - HZ) / 2600), fog=max(0.0, 0.3 - (y - HZ) / 1200))
    y += s
    row += 1


# ------------------------------------------------------------------ helpers for structures
def column(x, y_top, y_bot, s, name, **kw):
    for y in range(y_top, y_bot, s):
        put(name, x, y, s, **kw)


def house(x, w, h, s, wall="oak", roof="dark_oak", shade=0.6, fog=0.15, lit=0.45):
    base = GROUND
    for i in range(w):
        for j in range(h):
            name = wall
            if i in (0, w - 1):
                name = "log"
            elif j % 3 == 1 and i % 2 == 1:
                name = "win" if R.random() < lit else "win_dark"
            put(name, x + i * s, base - (j + 1) * s, s, shade=shade if not name.startswith("win") else 1.0, fog=fog)
    for k in range((w + 1) // 2 + 1):  # stepped roof
        for i in range(k, w - k):
            put(roof, x + i * s, base - (h + k + 1) * s, s, shade=shade * 0.9, fog=fog)


def fire(x, y, s, smoke=True):
    return  # the city is silent now: no fires anywhere
    if smoke:
        sm = Image.new("RGBA", (W, H), (0, 0, 0, 0))
        sd = ImageDraw.Draw(sm)
        f = s / 20
        for k in range(12):
            r = int((30 + k * 12) * f)
            cx = x + int(k * 10 * f) + R.randint(-10, 10)
            cy = y - int(k * 46 * f)
            sd.ellipse([cx - r, cy - r, cx + r, cy + r], fill=(26, 20, 30, 120))
        canvas.alpha_composite(sm.filter(ImageFilter.GaussianBlur(16)))
    gl = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    f = s / 20
    ImageDraw.Draw(gl).ellipse([x - 90 * f, y - 110 * f, x + 90 * f + s, y + 50 * f], fill=(255, 120, 30, 150))
    canvas.alpha_composite(gl.filter(ImageFilter.GaussianBlur(40)))
    for i in range(-1, 2):
        put("lava", x + i * s // 2, y - s, s, shade=1.0)
    put("glow", x, y - 2 * s, s // 2 + 2)
    dd = ImageDraw.Draw(canvas)
    for _ in range(5):  # embers
        ex, ey = x + int(R.randint(-60, 80) * s / 20), y - int(R.randint(40, 300) * s / 20)
        dd.rectangle([ex, ey, ex + 3, ey + 3], fill=(255, R.randint(140, 220), 60, 255))


def banner(x, y, s):
    put("log", x, y - 5 * s, s // 2 + 2, shade=0.6)
    for j in range(3):
        put("wool", x + s // 2, y - (5 - j) * s, s, shade=0.85)


def tree(x, s, kind="oak", shade=0.5, fog=0.25):
    trunk = "log" if kind == "oak" else "spruce_log"
    leaf = "leaves" if kind == "oak" else "spruce_leaves"
    h = R.randint(4, 6)
    column(x, GROUND - h * s, GROUND, s, trunk, shade=shade * 0.9, fog=fog)
    if kind == "oak":
        for i in range(-2, 3):
            for j in range(2):
                put(leaf, x + i * s, GROUND - (h + j) * s - s, s, shade=shade, fog=fog)
        for i in range(-1, 2):
            put(leaf, x + i * s, GROUND - (h + 2) * s - s, s, shade=shade, fog=fog)
    else:
        for j, wdt in enumerate((2, 2, 1, 1, 0, 0)):
            for i in range(-wdt, wdt + 1):
                put(leaf, x + i * s, GROUND - (h - 3 + j) * s - s, s, shade=shade, fog=fog)


# ------------------------------------------------------------------ RIGHT: forest on rolling hills
for k in range(60):
    lon = R.uniform(58, 118)
    tree(lon_x(lon), R.choice((18, 20, 22)), R.choice(("oak", "spruce", "spruce")), shade=R.uniform(0.35, 0.5), fog=R.uniform(0.25, 0.4))

# ------------------------------------------------------------------ BACK: the ashlands (netherrack, blackstone spires, lava falls)
for k in range(26):
    lon = R.uniform(122, 238)
    x = lon_x(lon if lon <= 180 else lon - 360)
    s = 20
    h = R.randint(3, 14)
    w = R.randint(1, 3)
    for i in range(w):
        column(x + i * s, GROUND - h * s, GROUND, s, R.choice(("blackstone", "blackstone", "netherrack")), shade=0.5, fog=0.2)
    if R.random() < 0.35:
        column(x + w * s, GROUND - (h - 1) * s, GROUND, s, "blackstone", shade=0.4)
for k in range(5):
    lon = R.uniform(130, 230)
    fire(lon_x(lon if lon <= 180 else lon - 360), GROUND, 20, smoke=True)

# ------------------------------------------------------------------ LEFT: hill with a ruined tower and the lone player
hx = lon_x(-80)
for i in range(-14, 15):
    hgt = int(9 - abs(i) * 0.6)
    for j in range(hgt):
        put("grass_side" if j == hgt - 1 else "dirt", hx + i * 22, GROUND - (j + 1) * 22, 22, shade=0.42, fog=0.2)
hill_top = GROUND - 9 * 22
tx = hx - 8 * 22
for j in range(11):
    for i in range(3):
        if not (j > 7 and i == 2) and not (j > 9 and i == 0):
            put("stone_bricks" if R.random() > 0.25 else "cobble", tx + i * 22, hill_top + 3 * 22 - (j + 1) * 22, 22, shade=0.45, fog=0.15)
# the player silhouette on the hill top, sword raised
px, py = hx + 2 * 22, hill_top
u = 3
dk = (12, 9, 16, 255)
d = ImageDraw.Draw(canvas)
d.rectangle([px - 4 * u, py - 12 * u, px + 4 * u, py], fill=dk)
d.rectangle([px - 4 * u, py - 24 * u, px + 4 * u, py - 12 * u], fill=dk)
d.rectangle([px - 8 * u, py - 24 * u, px - 4 * u, py - 12 * u], fill=dk)
d.rectangle([px + 4 * u, py - 26 * u, px + 8 * u, py - 22 * u], fill=dk)
d.rectangle([px + 6 * u, py - 32 * u, px + 9 * u, py - 26 * u], fill=dk)
d.rectangle([px - 4 * u, py - 32 * u, px + 4 * u, py - 24 * u], fill=dk)
sg = Image.new("RGBA", (W, H), (0, 0, 0, 0))
ImageDraw.Draw(sg).line([(px + 8 * u, py - 32 * u), (px + 9 * u, py - 50 * u)], fill=(190, 80, 255, 255), width=12)
canvas.alpha_composite(sg.filter(ImageFilter.GaussianBlur(14)))
d = ImageDraw.Draw(canvas)
d.line([(px + 8 * u, py - 32 * u), (px + 9 * u, py - 50 * u)], fill=(200, 245, 250, 255), width=4)

# ------------------------------------------------------------------ FRONT: the burning walled city, far away
S = 12
CG = HZ + 6  # the city's ground line (far away = close to the horizon)
GROUND_SAVE = GROUND
GROUND = CG - 2 * S
x = lon_x(-36)
while x < lon_x(36):
    w = R.randint(3, 6)
    h = R.randint(6, 14)
    house(x, w, h, 10, wall=R.choice(("oak", "spruce", "stone_bricks")), roof=R.choice(("dark_oak", "deepslate", "spruce")),
          shade=0.5, fog=0.3, lit=0.03)
    if R.random() < 0.25:
        fire(x + w * 5, GROUND - (h + 3) * 10, 10)
    x += w * 10 + R.choice((0, 10, 20))
GROUND = CG
# the keep
kx = lon_x(4) - 4 * S
for i in range(9):
    for j in range(28):
        name = "deepslate" if i in (0, 8) else "stone_bricks"
        if j % 5 == 2 and i in (2, 6):
            name = "win" if (j == 22 and i == 6) else "win_dark"   # one window still lit, high in the keep
        put(name, kx + i * S, GROUND - (j + 1) * S, S, shade=0.45 if name != "win" else 1.0, fog=0.15)
for i in range(0, 9, 2):
    put("deepslate", kx + i * S, GROUND - 29 * S, S, shade=0.5, fog=0.15)
for k in range(5):
    for i in range(k, 9 - k):
        put("dark_oak", kx + i * S, GROUND - (30 + k) * S, S, shade=0.45, fog=0.15)
banner(kx + 4 * S, GROUND - 35 * S, S)
fire(kx + 7 * S, GROUND - 28 * S, S)
fire(kx + 1 * S, GROUND - 18 * S, S)
# wall, towers, gate
wl, wr = lon_x(-38), lon_x(38)
for x in range(wl, wr, S):
    gate = abs(x - lon_x(0)) < 2 * S
    for j in range(7):
        if gate and j < 4:
            continue
        put("stone_bricks" if (j + x // S) % 7 else "cobble", x, GROUND - (j + 1) * S, S, shade=0.4, fog=0.12)
    if (x // S) % 2 == 0:
        put("stone_bricks", x, GROUND - 8 * S, S, shade=0.4, fog=0.12)
for tx_lon in (-37, -22, -8, 8, 22, 37):
    tx = lon_x(tx_lon) - 2 * S
    for i in range(5):
        for j in range(12):
            name = "deepslate" if j < 2 else "stone_bricks"
            if j == 9 and i == 2:
                name = "win_dark"
            put(name, tx + i * S, GROUND - (j + 1) * S, S, shade=0.42 if name != "win" else 1.0, fog=0.1)
    for k in range(3):
        for i in range(k, 5 - k):
            put("dark_oak", tx + i * S, GROUND - (13 + k) * S, S, shade=0.45, fog=0.1)
    banner(tx + 2 * S, GROUND - 15 * S, S)
d = ImageDraw.Draw(canvas)
# no torches, no camp: the gate stands open and someone is standing in it
gx, gy = lon_x(0), GROUND
u = 1.5
k = (4, 4, 6, 255)
d.rectangle([gx - 2 * u, gy - 15 * u, gx + 2 * u, gy], fill=k)
d.rectangle([gx - 2 * u, gy - 27 * u, gx + 2 * u, gy - 15 * u], fill=k)
d.rectangle([gx - 4 * u, gy - 27 * u, gx - 2 * u, gy - 12 * u], fill=k)
d.rectangle([gx + 2 * u, gy - 27 * u, gx + 4 * u, gy - 12 * u], fill=k)
d.rectangle([gx - 3 * u, gy - 33 * u, gx + 3 * u, gy - 27 * u], fill=k)
d.rectangle([gx - 2 * u, gy - 31 * u, gx - 1 * u, gy - 30 * u], fill=(240, 240, 240, 255))
d.rectangle([gx + 1 * u, gy - 31 * u, gx + 2 * u, gy - 30 * u], fill=(240, 240, 240, 255))
GROUND = GROUND_SAVE

# ------------------------------------------------------------------ the fields and the road in front of the city
def ground_s(y):
    return max(10, int(10 + (y - HZ) * 0.17))


def lamp(x, y, s, lit=False):
    if not lit:
        for j in range(3):
            put("log", x, y - (j + 1) * s, s, shade=0.4)
        put("blackstone", x - s // 4, y - 4 * s - s // 4, s + s // 2, shade=0.7)
        return
    gl = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    ImageDraw.Draw(gl).ellipse([x - 3 * s, y - 5 * s, x + 4 * s, y + s], fill=(255, 170, 70, 110))
    canvas.alpha_composite(gl.filter(ImageFilter.GaussianBlur(s)))
    for j in range(3):
        put("log", x, y - (j + 1) * s, s, shade=0.45)
    put("glow", x - s // 4, y - 4 * s - s // 4, s + s // 2)


# wheat fields on both sides of the road, rows getting bigger toward the viewer
y = HZ + 40
while y < HZ + 330:
    gs = ground_s(y)
    for side in (-1, 1):
        for k in range(2, 9):
            xx = lon_x(0) + side * (k * gs + gs) - (gs if side < 0 else 0)
            if abs(xx - lon_x(0)) > 34 * 11.4:
                continue
            put("wheat" if (y // gs) % 3 else "farmland", xx, y - gs // 2, gs, shade=0.36, fog=max(0, 0.3 - (y - HZ) / 900))
    y += gs
# lanterns along the road
for k, yy in enumerate((HZ + 70, HZ + 120, HZ + 190, HZ + 290)):
    gs = ground_s(yy)
    for side in (-1, 1):
        lamp(lon_x(0) + side * int(gs * 1.7) - (gs if side < 0 else 0), yy, max(6, gs // 2), lit=(k == 1 and side == 1))
# hay bales and a well by the road
for hx_, hy_ in ((lon_x(9), HZ + 150), (lon_x(11), HZ + 160), (lon_x(-12), HZ + 210)):
    gs = ground_s(hy_)
    put("hay", hx_, hy_ - gs, gs, shade=0.6)
    put("hay", hx_ + gs // 2, hy_ - 2 * gs, gs, shade=0.65)
wx_, wy_ = lon_x(17), HZ + 120
gs = ground_s(wy_)
for i in range(3):
    put("cobble", wx_ + i * gs, wy_ - gs, gs, shade=0.55)
for i in (0, 2):
    put("log", wx_ + i * gs, wy_ - 2 * gs, gs, shade=0.5)
    put("log", wx_ + i * gs, wy_ - 3 * gs, gs, shade=0.5)
for i in range(3):
    put("dark_oak", wx_ + i * gs, wy_ - 4 * gs, gs, shade=0.45)

# ------------------------------------------------------------------ close-up foreground: big trees and a campfire
GROUND = HZ + 150
for lon, kind in ((-47, "oak"), (-62, "spruce"), (50, "spruce"), (64, "oak")):
    tree(lon_x(lon), 46, kind, shade=0.32, fog=0.0)
fire(lon_x(-20), HZ + 120, 28, smoke=True)
for i in range(-1, 2):
    put("log", lon_x(-20) + i * 28, HZ + 120, 28, shade=0.4)
GROUND = HZ + 18

# ground mist that hugs the horizon all the way around
mist = Image.new("RGBA", (W, H), (0, 0, 0, 0))
md_ = ImageDraw.Draw(mist)
for y in range(HZ - 120, HZ + 260):
    a = int(55 * math.exp(-((y - HZ - 40) / 95) ** 2))
    md_.line([(0, y), (W, y)], fill=(150, 165, 175, a))
for _ in range(90):  # drifting patches
    mx_, my_ = R.randrange(W), HZ + R.randint(-40, 200)
    md_.ellipse([mx_ - 200, my_ - 30, mx_ + 200, my_ + 30], fill=(160, 175, 185, 22))
canvas.alpha_composite(mist.filter(ImageFilter.GaussianBlur(25)))

# a soft night vignette near the zenith so the top of the cube stays dark
canvas.save(os.path.join(os.path.dirname(__file__), "panorama_equirect.png"))


# ------------------------------------------------------------------ cube faces + thumbnail
eq = np.asarray(canvas.convert("RGB")).astype(np.float32)


def sample(dirs, nearest=False):
    x, y, z = dirs[..., 0], dirs[..., 1], dirs[..., 2]
    lon = np.arctan2(x, z)
    lat = np.arctan2(y, np.sqrt(x * x + z * z))
    u = ((lon / (2 * np.pi)) + 0.5) * W
    v = (0.5 - lat / np.pi) * H
    u0 = np.floor(u).astype(int) % W
    v0 = np.clip(np.floor(v).astype(int), 0, H - 1)
    u1 = (u0 + 1) % W
    v1 = np.clip(v0 + 1, 0, H - 1)
    if nearest:
        return eq[np.clip(np.round(v).astype(int), 0, H - 1), np.round(u).astype(int) % W].astype(np.uint8)
    fu = (u - np.floor(u))[..., None]
    fv = (v - np.floor(v))[..., None]
    c = (eq[v0, u0] * (1 - fu) * (1 - fv) + eq[v0, u1] * fu * (1 - fv) + eq[v1, u0] * (1 - fu) * fv + eq[v1, u1] * fu * fv)
    return np.clip(c, 0, 255).astype(np.uint8)


def face(n, size=1024):
    a = (np.arange(size) + 0.5) / size * 2 - 1
    u, v = np.meshgrid(a, a)
    one = np.ones_like(u)
    dirs = {
        0: (u, -v, one),        # front
        1: (one, -v, -u),       # right
        2: (-u, -v, -one),      # back
        3: (-one, -v, u),       # left
        4: (u, one, v),         # up
        5: (u, -one, -v),       # down
    }[n]
    return Image.fromarray(sample(np.stack(dirs, -1)), "RGB")


if __name__ == "__main__":
    os.makedirs(PANO, exist_ok=True)
    for n in range(6):
        face(n).save(os.path.join(PANO, f"panorama_{n}.png"))
    # thumbnail: a wide perspective view of the city with the user's logo
    TW, TH = 1920, 1080
    fov = math.radians(100)
    xs = (np.arange(TW) + 0.5) / TW * 2 - 1
    ys = (np.arange(TH) + 0.5) / TH * 2 - 1
    gx, gy = np.meshgrid(xs, ys)
    tanf = math.tan(fov / 2)
    pitch = math.radians(16)
    dx = gx * tanf
    dy = -gy * tanf * TH / TW
    dz = np.ones_like(gx)
    # pitch up
    cy, sy = math.cos(pitch), math.sin(pitch)
    y2 = dy * cy + dz * sy
    z2 = -dy * sy + dz * cy
    thumb = Image.fromarray(sample(np.stack((dx, y2, z2), -1), nearest=True), "RGB").convert("RGBA")
    # a crisp pixel moon in the open sky (top left), with a cold halo
    TMX, TMY, TMS = 110, 70, 192
    hal = Image.new("RGBA", thumb.size, (0, 0, 0, 0))
    ImageDraw.Draw(hal).ellipse([TMX - 150, TMY - 150, TMX + TMS + 150, TMY + TMS + 150], fill=(210, 200, 255, 80))
    thumb.alpha_composite(hal.filter(ImageFilter.GaussianBlur(55)))
    mrng = random.Random(77)
    md = ImageDraw.Draw(thumb)
    cell = TMS // 8
    for i in range(8):
        for j in range(8):
            c = 228 + mrng.randint(-14, 12)
            if (i, j) in ((2, 2), (5, 3), (3, 5), (6, 6), (1, 6), (5, 1)):
                c -= 40
            md.rectangle([TMX + i * cell, TMY + j * cell, TMX + (i + 1) * cell - 1, TMY + (j + 1) * cell - 1], fill=(c, c, c + 10, 255))
    logo_path = os.path.join(os.path.dirname(__file__), "user_logo.png")
    if os.path.exists(logo_path):
        lg = Image.open(logo_path).convert("RGBA")
        lw = int(TW * 0.62)
        lg = lg.resize((lw, int(lw * lg.height / lg.width)), Image.LANCZOS)
        sh = Image.new("RGBA", thumb.size, (0, 0, 0, 0))
        sh.alpha_composite(Image.new("RGBA", lg.size, (0, 0, 0, 200)), ((TW - lw) // 2 + 10, 70 + 14))
        mask = Image.new("RGBA", thumb.size, (0, 0, 0, 0))
        mask.paste(lg.split()[3].point(lambda a: 170 if a > 20 else 0).convert("L").convert("RGBA"), ((TW - lw) // 2 + 10, 84))
        shadow = Image.new("RGBA", thumb.size, (0, 0, 0, 0))
        shadow.putalpha(mask.split()[0])
        thumb.alpha_composite(shadow.filter(ImageFilter.GaussianBlur(10)))
        thumb.alpha_composite(lg, ((TW - lw) // 2, 70))
    # a light film-grain pass: cold tint, faint colour fringing, grain, vignette. Unsettling, not full VHS.
    a = np.asarray(thumb.convert("RGB")).astype(np.float32)
    lum = a.mean(axis=2, keepdims=True)
    a = a * 0.8 + lum * 0.2
    a *= np.array((0.95, 1.0, 1.04))
    a[..., 0] = np.roll(a[..., 0], 1, axis=1)
    a[..., 2] = np.roll(a[..., 2], -1, axis=1)
    a += np.random.default_rng(5).normal(0, 7, (TH, TW, 1))
    yy, xx = np.mgrid[0:TH, 0:TW]
    v = 1 - 0.4 * (((xx - TW / 2) / (TW / 2)) ** 2 + ((yy - TH / 2) / (TH / 2)) ** 2) ** 1.3
    a *= np.clip(v, 0.3, 1)[..., None]
    Image.fromarray(np.clip(a, 0, 255).astype(np.uint8), "RGB").save(os.path.join(os.path.dirname(__file__), "untraceable_title.png"))
    print("panorama + thumbnail done")
