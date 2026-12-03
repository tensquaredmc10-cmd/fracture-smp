"""Draws the Untraceable SMP logo (Minecraft-style blocky letters, cracked stone, purple glow),
the mod icon, and a 1920x1080 title image.  Run: python3 tools/logo.py"""
import math
import os
import random
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.join(os.path.dirname(__file__), "..")
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "fracture")

G = {  # 6 wide x 7 tall pixel glyphs
    "F": ["######", "##....", "##....", "#####.", "##....", "##....", "##...."],
    "R": ["#####.", "##..##", "##..##", "#####.", "##.##.", "##..##", "##..##"],
    "A": [".####.", "##..##", "##..##", "######", "##..##", "##..##", "##..##"],
    "C": [".#####", "##....", "##....", "##....", "##....", "##....", ".#####"],
    "T": ["######", "..##..", "..##..", "..##..", "..##..", "..##..", "..##.."],
    "U": ["##..##", "##..##", "##..##", "##..##", "##..##", "##..##", ".####."],
    "E": ["######", "##....", "##....", "#####.", "##....", "##....", "######"],
    "S": [".#####", "##....", "##....", ".####.", "....##", "....##", "#####."],
    "M": ["##...##", "###.###", "#######", "##.#.##", "##...##", "##...##", "##...##"],
    "P": ["#####.", "##..##", "##..##", "#####.", "##....", "##....", "##...."],
    "N": ["##..##", "###.##", "######", "##.###", "##..##", "##..##", "##..##"],
    "B": ["#####.", "##..##", "##..##", "#####.", "##..##", "##..##", "#####."],
    "L": ["##....", "##....", "##....", "##....", "##....", "##....", "######"],
    " ": ["...", "...", "...", "...", "...", "...", "..."],
}


def mask(text, gap=1):
    w = sum(len(G[c][0]) + gap for c in text) - gap
    m = [[0] * w for _ in range(7)]
    x = 0
    for c in text:
        for y, row in enumerate(G[c]):
            for i, ch in enumerate(row):
                if ch == "#":
                    m[y][x + i] = 1
        x += len(G[c][0]) + gap
    return m, w


def crack_line(w, h, seed):
    """A jagged crack running diagonally across the whole logo (in logo pixel units)."""
    r = random.Random(seed)
    pts, x, y = [], w * 0.18, -1.0
    while y < h + 1:
        pts.append((x, y))
        y += r.uniform(0.6, 1.3)
        x += r.uniform(0.2, 1.4)
    return pts


def logo(scale=16, seed=7):
    big, bw = mask("UNTRACEABLE")
    small, sw = mask("SMP")
    cell = scale
    depth = 3  # extrusion in logo pixels
    W = (bw + depth + 4) * cell
    H = (7 + 2 + 7 + depth + 4) * cell // 1
    img = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    d = ImageDraw.Draw(img)
    r = random.Random(seed)
    ox, oy = 2 * cell, 1 * cell

    def stone(x, y, top):
        base = 150 + r.randint(-22, 22) if top else 70 + r.randint(-10, 10)
        tint = (base, base, base + 8)
        if top and r.random() < 0.08:
            tint = (base - 40, base - 40, base - 30)
        return tint + (255,)

    def draw_word(m, w, x0, y0, sc):
        # extrusion (dark side), then outline, then face
        for k in range(depth, 0, -1):
            for y in range(7):
                for x in range(w):
                    if m[y][x]:
                        px, py = x0 + (x + k * 0.35) * sc, y0 + (y + k * 0.5) * sc
                        c = 40 + k * 6
                        d.rectangle([px, py, px + sc - 1, py + sc - 1], fill=(c, c - 6, c + 14, 255))
        for y in range(7):
            for x in range(w):
                if m[y][x]:
                    px, py = x0 + x * sc, y0 + y * sc
                    # 4x4 sub-pixels of stone texture per logo pixel
                    sub = max(1, sc // 4)
                    for sx in range(0, sc, sub):
                        for sy in range(0, sc, sub):
                            d.rectangle([px + sx, py + sy, px + sx + sub - 1, py + sy + sub - 1], fill=stone(x, y, True))
                    # bevel: light top edge, dark bottom edge
                    if y == 0 or not m[y - 1][x]:
                        d.rectangle([px, py, px + sc - 1, py + sub - 1], fill=(215, 215, 225, 255))
                    if y == 6 or not m[y + 1][x]:
                        d.rectangle([px, py + sc - sub, px + sc - 1, py + sc - 1], fill=(95, 95, 105, 255))

    draw_word(big, bw, ox, oy, cell)
    sm_cell = int(cell * 0.62)
    sx0 = ox + (bw * cell - sw * sm_cell) // 2
    sy0 = oy + 9 * cell
    draw_word(small, sw, sx0, sy0, sm_cell)

    # the crack: cut through the letters and fill it with purple glow
    pts = [(ox + x * cell, oy + y * cell) for x, y in crack_line(bw, 7 + depth + 9, seed)]
    pts = [(x + bw * cell * 0.30, y - cell) for x, y in pts]
    pts.append((pts[-1][0], img.height + cell))
    left = Image.new("L", img.size, 0)
    ImageDraw.Draw(left).polygon([(0, -cell)] + pts + [(0, img.height + cell)], fill=255)
    lpart = Image.new("RGBA", img.size, (0, 0, 0, 0)); lpart.paste(img, (0, 0), left)
    rpart = Image.new("RGBA", img.size, (0, 0, 0, 0)); rpart.paste(img, (0, 0), left.point(lambda v: 255 - v))
    shift = (cell // 2, -cell // 2)
    pad = cell * 2
    big_img = Image.new("RGBA", (img.width + pad * 2, img.height + pad * 2), (0, 0, 0, 0))
    big_img.alpha_composite(lpart, (pad - cell // 4, pad + cell // 4))
    big_img.alpha_composite(rpart, (pad + shift[0], pad + shift[1]))
    img = big_img
    text_box = img.getbbox()
    pts = [(x + pad + cell // 8, y + pad) for x, y in pts]
    glow = Image.new("RGBA", img.size, (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    gd.line(pts, fill=(200, 80, 255, 255), width=cell * 2)
    glow = glow.filter(ImageFilter.GaussianBlur(cell * 1.2))
    g2 = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(g2).line(pts, fill=(170, 60, 255, 255), width=cell)
    glow.alpha_composite(g2.filter(ImageFilter.GaussianBlur(cell * 0.4)))
    core = Image.new("RGBA", img.size, (0, 0, 0, 0))
    ImageDraw.Draw(core).line(pts, fill=(250, 225, 255, 255), width=max(3, cell // 4))
    out = Image.new("RGBA", img.size, (0, 0, 0, 0))
    out.alpha_composite(glow)
    out.alpha_composite(img)
    out.alpha_composite(core)
    # small floating shards near the crack
    sd = ImageDraw.Draw(out)
    for i in range(10):
        p = pts[r.randrange(len(pts))]
        dx, dy = r.uniform(-3, 3) * cell, r.uniform(-1.5, 1.5) * cell
        s = r.randint(cell // 4, cell // 2)
        c = r.randint(120, 170)
        sd.rectangle([p[0] + dx, p[1] + dy, p[0] + dx + s, p[1] + dy + s], fill=(c, c, c + 10, 255))
    l, t, rr, b = text_box
    return out.crop((max(0, l - cell), max(0, t - cell), min(out.width, rr + cell), min(out.height, b + cell)))


def landscape(W, H, seed=3):
    """Blocky dusk landscape: purple-red sky with a crack, layered hills, a burning city silhouette."""
    r = random.Random(seed)
    img = Image.new("RGBA", (W, H))
    d = ImageDraw.Draw(img)
    for y in range(H):
        t = y / H
        c = (int(25 + 120 * t), int(10 + 25 * t), int(45 + 40 * (1 - t)))
        d.line([(0, y), (W, y)], fill=c + (255,))
    # sky crack
    glow = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    gd = ImageDraw.Draw(glow)
    x, y, pts = W * 0.72, 0, []
    while y < H * 0.55:
        pts.append((x, y))
        y += r.uniform(20, 45)
        x += r.uniform(-35, 25)
    gd.line(pts, fill=(200, 90, 255, 200), width=26)
    glow = glow.filter(ImageFilter.GaussianBlur(22))
    img.alpha_composite(glow)
    ImageDraw.Draw(img).line(pts, fill=(245, 215, 255, 255), width=5)
    # stars
    for _ in range(140):
        sx, sy = r.randrange(W), r.randrange(int(H * 0.45))
        d.rectangle([sx, sy, sx + 2, sy + 2], fill=(230, 220, 255, r.randint(90, 220)))
    B = 16  # block size in px

    def hills(base, amp, col, seed2, step=B):
        rr = random.Random(seed2)
        h = base
        for x in range(0, W, step):
            h += rr.choice((-1, 0, 0, 1)) * step
            h = max(base - amp, min(base + amp, h))
            d.rectangle([x, h, x + step, H], fill=col)
            d.rectangle([x, h, x + step, h + 3], fill=tuple(min(255, v + 18) for v in col[:3]) + (255,))
    hills(int(H * 0.62), 80, (40, 20, 50, 255), 11, B * 2)
    # city silhouette with fires
    cx = int(W * 0.12)
    for i in range(26):
        bw = r.choice((2, 3, 4)) * B
        bh = r.choice((3, 4, 5, 6, 8)) * B
        base = int(H * 0.66)
        d.rectangle([cx, base - bh, cx + bw, base + 40], fill=(22, 12, 28, 255))
        if r.random() < 0.5:  # windows
            for wy in range(base - bh + 8, base - 8, B):
                for wx in range(cx + 6, cx + bw - 6, B):
                    if r.random() < 0.35:
                        d.rectangle([wx, wy, wx + 5, wy + 6], fill=(255, 170, 60, 255))
        if r.random() < 0.18:  # fire + smoke
            fx = cx + bw // 2
            sm = Image.new("RGBA", (W, H), (0, 0, 0, 0))
            sdr = ImageDraw.Draw(sm)
            for k in range(8):
                sdr.ellipse([fx - 30 - k * 6, base - bh - 40 - k * 45, fx + 30 + k * 6, base - bh + 10 - k * 45], fill=(30, 25, 35, 120))
            sm = sm.filter(ImageFilter.GaussianBlur(12))
            img.alpha_composite(sm)
            d.rectangle([fx - 12, base - bh - 18, fx + 12, base - bh], fill=(255, 120, 30, 255))
            d.rectangle([fx - 6, base - bh - 28, fx + 6, base - bh - 18], fill=(255, 200, 60, 255))
        cx += bw + r.choice((0, B))
        if cx > W * 0.55:
            break
    hills(int(H * 0.78), 50, (28, 34, 30, 255), 21, B * 2)
    hills(int(H * 0.9), 30, (18, 22, 20, 255), 31, B * 2)
    # a lone player on the near hill, blocky Minecraft silhouette with a sword
    fx = int(W * 0.74)
    fy = int(H * 0.9)
    for y in range(int(H * 0.75), H):
        if img.getpixel((fx, y))[:3] == (18, 22, 20):
            fy = y
            break
    u = 8  # one "pixel" of the player model (Steve proportions)
    k = (10, 8, 14, 255)
    d.rectangle([fx - 4 * u, fy - 12 * u, fx + 4 * u - 1, fy - 1], fill=k)            # legs
    d.line([(fx, fy - 10 * u), (fx, fy - 1)], fill=(30, 26, 36, 255), width=2)
    d.rectangle([fx - 4 * u, fy - 24 * u, fx + 4 * u - 1, fy - 12 * u], fill=k)       # body
    d.rectangle([fx - 8 * u, fy - 24 * u, fx - 4 * u, fy - 12 * u], fill=k)          # left arm down
    d.rectangle([fx + 4 * u, fy - 24 * u, fx + 8 * u, fy - 20 * u], fill=k)          # right arm forward
    d.rectangle([fx + 8 * u, fy - 24 * u, fx + 13 * u, fy - 20 * u], fill=k)
    d.rectangle([fx - 4 * u, fy - 32 * u, fx + 4 * u - 1, fy - 24 * u], fill=k)      # head
    # sword with a purple edge glow
    sg = Image.new("RGBA", (W, H), (0, 0, 0, 0))
    sgd = ImageDraw.Draw(sg)
    for i in range(13):
        box = [fx + (13 + i) * u - u, fy - (23 + i) * u, fx + (13 + i) * u + u, fy - (22 + i) * u]
        sgd.rectangle(box, fill=(190, 90, 255, 255))
    img.alpha_composite(sg.filter(ImageFilter.GaussianBlur(10)))
    for i in range(13):
        d.rectangle([fx + (13 + i) * u - u, fy - (23 + i) * u, fx + (13 + i) * u, fy - (22 + i) * u], fill=(190, 240, 245, 255))
    d.rectangle([fx + 12 * u, fy - 25 * u, fx + 14 * u, fy - 19 * u], fill=(80, 55, 30, 255))
    return img


def vignette(img):
    W, H = img.size
    v = Image.new("L", (W, H), 0)
    vd = ImageDraw.Draw(v)
    for i in range(60):
        a = int(255 * (i / 60) ** 2)
        vd.rectangle([i * W // 240, i * H // 240, W - i * W // 240, H - i * H // 240], outline=255 - a)
    v = v.filter(ImageFilter.GaussianBlur(40))
    dark = Image.new("RGBA", (W, H), (0, 0, 0, 255))
    dark.putalpha(v.point(lambda p: int(p * 0.75)))
    img.alpha_composite(dark)
    return img


if __name__ == "__main__":
    os.makedirs(os.path.join(ASSETS, "textures", "gui"), exist_ok=True)
    # the user's own logo is the official one; logo() stays as a fallback
    user = os.path.join(os.path.dirname(__file__), "user_logo.png")
    lg = Image.open(user).convert("RGBA") if os.path.exists(user) else logo(16)
    lg.save(os.path.join(ASSETS, "textures", "gui", "logo.png"))
    print("logo", lg.size)

    # title image / thumbnail
    W, H = 1920, 1080
    bg = landscape(W, H)
    bg = vignette(bg)
    L = lg.resize((int(W * 0.78), int(W * 0.78 * lg.height / lg.width)), Image.NEAREST)
    bg.alpha_composite(L, ((W - L.width) // 2, int(H * 0.08)))
    d = ImageDraw.Draw(bg)
    bg.convert("RGB").save(os.path.join(ROOT, "tools", "untraceable_title.png"))

    # mod icon (128x128): cracked "F" on dark background
    ic = Image.new("RGBA", (128, 128), (24, 12, 34, 255))
    f = logo(16).crop((0, 0, 0, 0))
    m, w = mask("F")
    fl = Image.new("RGBA", (128, 128), (0, 0, 0, 0))
    one = logo_one = None
    big = logo(14)
    # take the first letter of the logo
    letter = lg.crop((0, 0, 103, 142))
    letter = letter.resize((int(96 * letter.width / letter.height), 96), Image.NEAREST)
    ic.alpha_composite(letter, ((128 - letter.width) // 2, 16))
    ic.save(os.path.join(ASSETS, "icon.png"))
    print("done")
