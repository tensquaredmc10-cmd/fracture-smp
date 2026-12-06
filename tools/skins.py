"""Draws the original 64x64 skins for every Fracture SMP character (classic wide-arm layout).
Run: python3 tools/skins.py  -> src/main/resources/assets/fracture/textures/entity/skin/*.png + tools/skins_preview.png"""
import os
import random
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "assets", "fracture", "textures", "entity", "skin")


def hx(c):
    c = c.lstrip("#")
    return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4)) + (255,)


def shade(c, f):
    return tuple(max(0, min(255, int(v * f))) for v in c[:3]) + (c[3],)


class Skin:
    def __init__(self, seed):
        self.img = Image.new("RGBA", (64, 64), (0, 0, 0, 0))
        self.r = random.Random(seed)

    def px(self, x, y, c, noise=0.07):
        if c is None:
            return
        f = 1 + (self.r.random() * 2 - 1) * noise if c[3] == 255 else 1
        self.img.putpixel((x, y), shade(c, f))

    def rect(self, x0, y0, w, h, c, noise=0.07):
        for x in range(x0, x0 + w):
            for y in range(y0, y0 + h):
                self.px(x, y, c, noise)

    # cuboid face boxes: (u, v, w, h, d) -> faces
    @staticmethod
    def faces(u, v, w, h, d):
        return {"top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d), "right": (u, v + d, d, h),
                "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h), "back": (u + d + w + d, v + d, w, h)}

    def paint(self, box, fn, faces=("top", "bottom", "right", "front", "left", "back")):
        """fn(face, x, y, w, h) -> colour or None, for every pixel of the chosen faces."""
        f = self.faces(*box)
        for name in faces:
            fx, fy, w, h = f[name]
            for x in range(w):
                for y in range(h):
                    self.px(fx + x, fy + y, fn(name, x, y, w, h))


HEAD, HAT = (0, 0, 8, 8, 8), (32, 0, 8, 8, 8)
BODY, JACKET = (16, 16, 8, 12, 4), (16, 32, 8, 12, 4)
RARM, RSLEEVE = (40, 16, 4, 12, 4), (40, 32, 4, 12, 4)
LARM, LSLEEVE = (32, 48, 4, 12, 4), (48, 48, 4, 12, 4)
RLEG, RPANT = (0, 16, 4, 12, 4), (0, 32, 4, 12, 4)
LLEG, LPANT = (16, 48, 4, 12, 4), (0, 48, 4, 12, 4)

SKIN_TONES = {"pale": "#f1c9a5", "light": "#e0ac85", "tan": "#c68a5e", "brown": "#8d5a3b", "dark": "#5c3a26", "grey": "#9a9a9a"}


def draw(spec, seed):
    s = Skin(seed)
    skin = hx(SKIN_TONES.get(spec.get("tone", "light"), spec.get("tone", "#e0ac85")) if spec.get("tone", "light") in SKIN_TONES else spec["tone"])
    hair = hx(spec.get("hair", "#3b2a1a"))
    eyes = hx(spec.get("eyes", "#2f5fa8"))
    shirt = hx(spec.get("shirt", "#4a6fa5"))
    shirt2 = hx(spec.get("shirt2", spec.get("shirt", "#4a6fa5")))
    pants = hx(spec.get("pants", "#3a3a4a"))
    shoes = hx(spec.get("shoes", "#2a2018"))
    belt = hx(spec["belt"]) if "belt" in spec else None
    trim = hx(spec["trim"]) if "trim" in spec else None
    style = spec.get("hairstyle", "short")
    face = spec.get("face", [])

    # ---------------- head
    def head(face_, x, y, w, h):
        if face_ == "top":
            return hair if style != "bald" else skin
        if face_ == "bottom":
            return skin
        if face_ == "front":
            if style != "bald" and (y < 2 or (y == 2 and x in (0, 7)) or (style == "long" and x in (0, 7) and y < 7)):
                return hair
            if y == 3 and x in (1, 2, 5, 6) and "brows" not in spec.get("no", []):
                return shade(hair, 0.8)
            if y == 4:
                if x in (1, 6):
                    return hx("#ffffff")
                if x in (2, 5):
                    return eyes
            if y == 6 and x in (3, 4):
                return shade(skin, 0.72)
            if y == 5 and x in (3, 4):
                return shade(skin, 0.9)
            return skin
        if face_ == "back":
            if style == "bald":
                return skin
            return hair if (y < (8 if style == "long" else 6)) else skin
        # sides
        if style == "bald":
            return skin
        if y < 3 or (style == "long" and y < 8) or (x in ((0,) if face_ == "left" else (7,)) and y < 6):
            return hair
        return skin

    s.paint(HEAD, head)

    for f in face:
        kind = f[0]
        if kind == "beard":
            c = hx(f[1]) if len(f) > 1 else hair
            for x in range(8):
                for y in (6, 7):
                    if not (y == 6 and x in (3, 4)):
                        s.px(8 + x, 8 + y, c)
            s.px(8 + 3, 8 + 7, c)
            s.px(8 + 4, 8 + 7, c)
            for y in (5, 6, 7):
                s.px(0 + 0, 8 + y, c)
                s.px(16 + 7, 8 + y, c)
        elif kind == "scar":
            for i in range(4):
                s.px(8 + 4 + (i // 2), 8 + 2 + i, hx("#8a3030"), 0)
        elif kind == "eyepatch":
            s.px(8 + 1, 8 + 4, hx("#101010"), 0)
            s.px(8 + 2, 8 + 4, hx("#101010"), 0)
            s.px(8 + 1, 8 + 3, hx("#101010"), 0)
            s.px(8 + 2, 8 + 3, hx("#101010"), 0)
            for x in range(8):
                s.px(8 + x, 8 + 2, hx("#202020"), 0) if x > 2 else None
        elif kind == "glasses":
            c = hx(f[1]) if len(f) > 1 else hx("#202020")
            for x in (0, 3, 4, 7):
                s.px(8 + x, 8 + 4, c, 0)
            for x in (1, 2, 5, 6):
                s.px(8 + x, 8 + 3, c, 0)
        elif kind == "mask":
            c = hx(f[1])
            for x in range(8):
                for y in range(5, 8):
                    s.px(40 + x, 8 + y, c)
        elif kind == "fullmask":
            c, glow = hx(f[1]), hx(f[2])
            for x in range(8):
                for y in range(8):
                    s.px(8 + x, 8 + y, c, 0.04)
            for x in (1, 2, 5, 6):
                s.px(8 + x, 8 + 4, glow, 0)
        elif kind == "freckles":
            for x, y in ((1, 5), (2, 6), (5, 5), (6, 6)):
                s.px(8 + x, 8 + y, shade(skin, 0.82), 0)
        elif kind == "paint":
            c = hx(f[1])
            for y in range(2, 7):
                s.px(8 + 2, 8 + y, c, 0)
        elif kind == "redeyes":
            for x in (2, 5):
                s.px(8 + x, 8 + 4, hx(f[1]), 0)

    # ---------------- hat layer
    hat = spec.get("hat")
    if hat:
        kind, col = hat[0], hx(hat[1])
        if kind == "hood":
            def hood(face_, x, y, w, h):
                if face_ in ("top", "back", "left", "right"):
                    return col
                if face_ == "front":
                    return col if (y < 2 or x in (0, 7)) else None
                return None
            s.paint(HAT, hood)
        elif kind == "crown":
            def crown(face_, x, y, w, h):
                if face_ in ("front", "back", "left", "right") and y < 2:
                    return hx("#ff3b3b") if (face_ == "front" and y == 1 and x in (3, 4)) else (col if (y == 1 or x % 2 == 0) else None)
                return None
            s.paint(HAT, crown)
        elif kind == "cap":
            def cap(face_, x, y, w, h):
                if face_ == "top":
                    return col
                if face_ in ("front", "back", "left", "right") and y < 2:
                    return col if y == 0 or face_ != "front" else shade(col, 0.7)
                return None
            s.paint(HAT, cap)
        elif kind == "bandana":
            def ban(face_, x, y, w, h):
                if face_ == "top":
                    return col
                if face_ in ("front", "back", "left", "right") and y < 3:
                    return col if y < 2 else (col if face_ == "back" and x in (3, 4) else None)
                return None
            s.paint(HAT, ban)
        elif kind == "helmet":
            def helm(face_, x, y, w, h):
                if face_ == "top":
                    return col
                if face_ == "front":
                    if y < 3:
                        return col
                    return col if x in (0, 7) or (x in (3, 4) and y < 6) else None
                return col if face_ != "bottom" else None
            s.paint(HAT, helm)
        elif kind == "tricorn":
            def tri(face_, x, y, w, h):
                if face_ == "top":
                    return col
                if face_ in ("front", "back", "left", "right") and y < 3:
                    return hx("#d4af37") if (face_ == "front" and y == 1 and x in (3, 4)) else col
                return None
            s.paint(HAT, tri)
        elif kind == "halo":
            def halo(face_, x, y, w, h):
                return col if face_ == "top" and (x in (0, 7) or y in (0, 7)) else None
            s.paint(HAT, halo)

    # ---------------- body / jacket
    pattern = spec.get("pattern", "plain")

    def body(face_, x, y, w, h):
        if face_ in ("top", "bottom"):
            return shirt
        c = shirt
        if pattern == "stripes" and y % 2 == 0:
            c = shirt2
        elif pattern == "split" and x >= w // 2:
            c = shirt2
        elif pattern == "cross" and face_ == "front" and ((x in (3, 4) and 2 <= y <= 7) or (y in (4, 5) and 1 <= x <= 6)):
            c = shirt2
        elif pattern == "vest" and face_ == "front" and x in (0, 1, 6, 7):
            c = shirt2
        elif pattern == "plate" and face_ == "front" and (y in (0, 5) or x in (0, 7)):
            c = shirt2
        elif pattern == "robe":
            c = shirt if not (face_ == "front" and x in (3, 4)) else shirt2
        elif pattern == "sash" and face_ == "front" and (x + y) % 9 in (0, 1):
            c = shirt2
        elif pattern == "glitch" and (x * 3 + y * 5) % 7 == 0:
            c = shirt2
        if face_ == "front" and y == 0 and x in (3, 4) and "collar" in spec:
            c = hx(spec["collar"])
        if trim and face_ == "front" and x in (3, 4) and pattern in ("plain", "vest", "coat"):
            c = trim
        if belt and y == 9:
            c = hx("#d4af37") if (face_ == "front" and x in (3, 4)) else belt
        return c

    s.paint(BODY, body)
    if spec.get("coat"):
        coat = hx(spec["coat"])

        def jacket(face_, x, y, w, h):
            if face_ == "front":
                return coat if x in (0, 1, 6, 7) else None
            if face_ in ("back", "left", "right"):
                return coat
            return None
        s.paint(JACKET, jacket)

    # ---------------- arms
    sleeve = hx(spec.get("sleeve", spec.get("shirt", "#4a6fa5")))
    glove = hx(spec["glove"]) if "glove" in spec else skin
    sleeve_len = spec.get("sleeve_len", 12)

    def arm(face_, x, y, w, h):
        if face_ == "top":
            return sleeve
        if face_ == "bottom":
            return glove
        if y >= 10:
            return glove
        if y < sleeve_len:
            if pattern == "stripes" and y % 2 == 0:
                return hx(spec.get("shirt2"))
            return sleeve
        return skin
    s.paint(RARM, arm)
    s.paint(LARM, arm)
    if spec.get("coat"):
        coat = hx(spec["coat"])
        s.paint(RSLEEVE, lambda f_, x, y, w, h: coat if f_ not in ("bottom",) and y < 9 else None)
        s.paint(LSLEEVE, lambda f_, x, y, w, h: coat if f_ not in ("bottom",) and y < 9 else None)

    # ---------------- legs
    robe_legs = pattern == "robe" or spec.get("long_coat")

    def leg(face_, x, y, w, h):
        if face_ == "top":
            return pants
        if face_ == "bottom":
            return shoes
        if y >= 10:
            return shoes
        if robe_legs and y < 9:
            return hx(spec.get("coat", spec.get("shirt")))
        if spec.get("kneepads") and y in (5, 6):
            return hx(spec["kneepads"])
        return pants
    s.paint(RLEG, leg)
    s.paint(LLEG, leg)
    return s.img


CHARACTERS = {
    # ---- main cast
    # ---- season 2
    "wren": dict(tone="light", hair="#3a2a1a", eyes="#3a8aa5", shirt="#2a6a7a", shirt2="#e8e0c8", pattern="robe", coat="#1e4a55",
                 pants="#1e3a44", shoes="#111111", face=[("glasses", "#c8b070")]),
    "hollis": dict(tone="tan", hair="#2a2a2a", eyes="#555555", shirt="#6a6e74", shirt2="#2a6a7a", pattern="plate", pants="#3a3e44",
                   shoes="#1a1a1a", hat=("helmet", "#6a6e74"), face=[("scar",)]),
    "sallow": dict(tone="pale", hair="#d8d8c8", eyes="#2a7a7a", shirt="#1e3a3a", shirt2="#c8c8a8", pattern="robe", coat="#102a2a",
                   pants="#102a2a", shoes="#0a0a0a", long_coat=True),
    "neris": dict(tone="brown", hair="#e8e8f0", hairstyle="long", eyes="#2a5ac8", shirt="#1a2a6a", shirt2="#d4af37", pattern="vest",
                  trim="#d4af37", pants="#101a44", shoes="#0a0a1a", hat=("crown", "#d4af37")),
    "kesh": dict(tone="brown", hair="#1a0e08", hairstyle="bald", eyes="#e8a01a", shirt="#3a1a0a", shirt2="#e86a1a", pattern="plate",
                 pants="#2a1a10", shoes="#140a06", sleeve="#e86a1a", face=[("scar",), ("beard", "#1a0e08")]),
    "vey": dict(tone="pale", hair="#1a1a2a", eyes="#a01ad8", shirt="#2a0e3a", shirt2="#a01ad8", pattern="robe", coat="#1a0826",
                pants="#1a0826", shoes="#0a0a0a", long_coat=True, hat=("hood", "#2a0e3a")),
    "smith": dict(tone="tan", hair="#8a2a0a", eyes="#ff7a1a", shirt="#2a1a12", shirt2="#c8501a", pattern="plate", pants="#1a120e",
                  shoes="#0e0a08", glove="#3a3a3a", belt="#5a2a10", face=[("beard", "#6a2a0a"), ("scar",)]),
    "kael": dict(tone="light", hair="#c88a2a", eyes="#3a7a3a", shirt="#6b4a2a", shirt2="#d4a03a", pattern="vest", trim="#d4a03a",
                 pants="#4a3a2a", shoes="#2a1e12", belt="#3a2614", face=[("freckles",)]),
    "ivy": dict(tone="pale", hair="#6b3a1e", hairstyle="long", eyes="#2e8a4a", shirt="#f2f2f2", shirt2="#cc2b2b", pattern="cross",
                pants="#3d6b3d", shoes="#3a2a1a", sleeve="#3d8a4a", glove="#f2f2f2"),
    "orrin": dict(tone="pale", hair="#c9c9c9", eyes="#4a6aa5", shirt="#203a8a", shirt2="#d4af37", pattern="robe", coat="#152a66",
                  pants="#152a66", shoes="#111111", hat=("crown", "#d4af37"), face=[("beard", "#d8d8d8")], long_coat=True),
    "garrick": dict(tone="tan", hair="#2a2018", eyes="#3a3a3a", shirt="#2c4f9e", shirt2="#9aa4b0", pattern="plate", pants="#30333a",
                    shoes="#1c1c1c", belt="#3a2a1a", face=[("beard",)], hat=("helmet", "#9aa4b0")),
    "talon": dict(tone="light", hair="#1a1a1a", eyes="#1aa8c8", shirt="#b8c4cf", shirt2="#2aa8c8", pattern="plate", pants="#7d8994",
                  shoes="#3a3a3a", sleeve="#b8c4cf", glove="#7d8994", hat=("helmet", "#2aa8c8")),
    "hexel": dict(tone="light", hair="#e85fd8", eyes="#c04ad8", shirt="#3b1f4d", shirt2="#b34ad8", pattern="glitch", pants="#1f1f2a",
                  shoes="#e85fd8", hat=("hood", "#3b1f4d"), face=[("glasses", "#b34ad8")]),
    "draxis": dict(tone="brown", hair="#140e0a", hairstyle="bald", eyes="#c83a2a", shirt="#2a2a2a", shirt2="#8a1a1a", pattern="plate",
                   pants="#1e1e1e", shoes="#0e0e0e", sleeve="#8a1a1a", glove="#2a2a2a", belt="#4a1010", face=[("scar",), ("beard", "#140e0a")]),
    "sola": dict(tone="tan", hair="#f2d24a", hairstyle="long", eyes="#d4a020", shirt="#f8f1d8", shirt2="#d4af37", pattern="sash",
                 pants="#e8d9a8", shoes="#d4af37", hat=("crown", "#d4af37"), glove="#f8f1d8"),
    "mara": dict(tone="pale", hair="#101010", hairstyle="long", eyes="#8ad8e8", shirt="#141414", shirt2="#2a2a2a", pattern="plain",
                 pants="#101010", shoes="#0a0a0a", hat=("hood", "#1c1c1c"), face=[("mask", "#202020")], glove="#141414"),
    "brine": dict(tone="tan", hair="#5a3a1a", eyes="#2a6a8a", shirt="#f0f0f0", shirt2="#1f3a6a", pattern="stripes", coat="#3a2412",
                  pants="#2a2a3a", shoes="#1a1008", hat=("tricorn", "#1a1a1a"), face=[("eyepatch",), ("beard", "#5a3a1a")]),
    "tess": dict(tone="dark", hair="#2a1a10", hairstyle="long", eyes="#e8a030", shirt="#8a5a2a", shirt2="#e8a030", pattern="vest",
                 pants="#3a3a3a", shoes="#1a1a1a", glove="#5a3a20", belt="#2a1a10", face=[("glasses", "#e8a030")], kneepads="#5a3a20"),
    "corr": dict(tone="pale", hair="#3a3a3a", eyes="#5a5a6a", shirt="#e8e8e8", shirt2="#b8b8c8", pattern="plate", pants="#c8c8d0",
                 shoes="#2a2a2a", belt="#1a1a1a", collar="#d4af37", hat=("helmet", "#d8d8e0")),
    "wick": dict(tone="pale", hair="#d83a1a", eyes="#ffb020", shirt="#2a0a0a", shirt2="#d83a1a", pattern="sash", pants="#1a1a1a",
                 shoes="#3a0a0a", face=[("paint", "#d83a1a"), ("redeyes", "#ffb020")]),
    "silas": dict(tone="light", hair="#1a1a2a", eyes="#4a4ad8", shirt="#1a2050", shirt2="#f0f0f0", pattern="plain", collar="#f0f0f0",
                  trim="#d4af37", coat="#121838", pants="#121838", shoes="#0a0a0a", glove="#101010", long_coat=True, hat=("cap", "#121838")),
    "ansel": dict(tone="light", hair="#8a8a8a", eyes="#4a7a4a", shirt="#7a5a3a", shirt2="#5a4028", pattern="robe", pants="#5a4028",
                  shoes="#3a2a1a", face=[("beard", "#bdbdbd")], hat=("cap", "#c8a46a")),
    "quill": dict(tone="light", hair="#7a7a7a", eyes="#3a3a3a", shirt="#5a5a60", shirt2="#2a2a30", pattern="vest", pants="#2a2a30",
                  shoes="#101010", hat=("bandana", "#2a2a30")),
    "bolt": dict(tone="tan", hair="#d87a1a", eyes="#2a2a2a", shirt="#d87a1a", shirt2="#2a2a2a", pattern="stripes", pants="#3a3a3a",
                 shoes="#1a1a1a", face=[("glasses", "#2a2a2a")], glove="#3a2a1a"),
    "ember_a": dict(tone="pale", hair="#c82a1a", hairstyle="long", eyes="#c82a1a", shirt="#8a1a1a", shirt2="#2a2a2a", pattern="plate",
                    pants="#2a1a1a", shoes="#1a0a0a"),
    "ember_b": dict(tone="pale", hair="#c82a1a", eyes="#c82a1a", shirt="#2a2a2a", shirt2="#8a1a1a", pattern="sash", pants="#2a1a1a",
                    shoes="#1a0a0a", hat=("bandana", "#8a1a1a")),
    "glitch": dict(tone="grey", hair="#2a0a3a", eyes="#d84ae8", shirt="#1a0a2a", shirt2="#d84ae8", pattern="glitch", pants="#1a0a2a",
                   shoes="#d84ae8", face=[("fullmask", "#1a1a1a", "#d84ae8")]),
    "unknown": dict(tone="grey", hair="#101010", eyes="#101010", shirt="#101010", pants="#101010", shoes="#101010",
                    hat=("hood", "#0a0a0a"), face=[("fullmask", "#0a0a0a", "#e8e8e8")]),
    # ---- quest givers
    "captain_aldric": dict(tone="tan", hair="#3a2a1a", eyes="#3a5a8a", shirt="#2c4f9e", shirt2="#d4af37", pattern="plate", pants="#30333a",
                           shoes="#1c1c1c", face=[("beard",)], hat=("cap", "#2c4f9e")),
    "mira": dict(tone="light", hair="#8a2a5a", hairstyle="long", eyes="#8a4a2a", shirt="#d8a83a", shirt2="#8a2a5a", pattern="sash",
                 pants="#5a3a2a", shoes="#3a2a1a", hat=("bandana", "#8a2a5a")),
    "vex": dict(tone="brown", hair="#1a1a1a", hairstyle="bald", eyes="#c8a020", shirt="#8a1a1a", shirt2="#d4af37", pattern="vest",
                pants="#2a1a1a", shoes="#1a0a0a", face=[("beard", "#1a1a1a")]),
    "old_tomas": dict(tone="light", hair="#e0e0e0", eyes="#5a5a5a", shirt="#5a4a3a", shirt2="#3a2a1a", pattern="robe", pants="#3a2a1a",
                      shoes="#2a1a0a", face=[("beard", "#f0f0f0"), ("glasses", "#3a3a3a")]),
    "pell": dict(tone="light", hair="#a86a2a", eyes="#4a8a4a", shirt="#3aa8c8", shirt2="#6b4a2a", pattern="sash", pants="#5a4a3a",
                 shoes="#3a2a1a", hat=("cap", "#3aa8c8"), face=[("freckles",)]),
    "brann": dict(tone="brown", hair="#2a1a10", eyes="#3a3a3a", shirt="#3a3a3a", shirt2="#8a1a1a", pattern="vest", pants="#2a2a2a",
                  shoes="#1a1a1a", glove="#5a3a20", face=[("beard",)]),
    "kora": dict(tone="dark", hair="#1a1a1a", hairstyle="long", eyes="#c83a2a", shirt="#8a1a1a", shirt2="#2a2a2a", pattern="plate",
                 pants="#2a2a2a", shoes="#1a1a1a"),
    "lin": dict(tone="light", hair="#1a1a1a", hairstyle="long", eyes="#3a3a3a", shirt="#d4af37", shirt2="#f8f1d8", pattern="robe",
                pants="#f8f1d8", shoes="#d4af37"),
    "odette": dict(tone="pale", hair="#4a1a5a", hairstyle="long", eyes="#c04ad8", shirt="#2a1a3a", shirt2="#d4af37", pattern="sash",
                   pants="#1a1a2a", shoes="#0a0a1a", face=[("mask", "#2a1a3a")]),
    "grell": dict(tone="tan", hair="#3a2a1a", eyes="#2a5a7a", shirt="#f0f0f0", shirt2="#2a4a7a", pattern="stripes", pants="#2a2a3a",
                  shoes="#1a1008", hat=("bandana", "#c82a2a"), face=[("beard",)]),
    "nim": dict(tone="pale", hair="#d8c86a", eyes="#3a7aa8", shirt="#3a7a5a", shirt2="#d8c86a", pattern="vest", pants="#5a4a3a",
                shoes="#3a2a1a", face=[("glasses", "#3a2a1a")]),
    "hale": dict(tone="tan", hair="#5a3a1a", eyes="#3a3a3a", shirt="#d8d8d8", shirt2="#8a8a9a", pattern="plain", collar="#d4af37",
                 pants="#5a5a6a", shoes="#1a1a1a", hat=("cap", "#d8d8d8")),
    "ottar": dict(tone="light", hair="#d86a2a", eyes="#3a3a3a", shirt="#5a3a20", shirt2="#2a2a2a", pattern="vest", pants="#2a2a2a",
                  shoes="#1a1a1a", glove="#3a2a1a", face=[("beard", "#d86a2a")], hairstyle="bald"),
    "edda": dict(tone="tan", hair="#a85a2a", hairstyle="long", eyes="#3a7a3a", shirt="#7aa84a", shirt2="#f0e8c8", pattern="vest",
                 pants="#5a4a2a", shoes="#3a2a1a", hat=("bandana", "#f0e8c8")),
    "sable": dict(tone="grey", hair="#e8e8e8", hairstyle="long", eyes="#8a4ad8", shirt="#3a2a4a", shirt2="#8a4ad8", pattern="glitch",
                  pants="#2a1a3a", shoes="#1a0a2a", hat=("hood", "#2a1a3a")),
    # ---- crowds and armies
    "covenant_guard": dict(tone="light", hair="#3a2a1a", shirt="#2c4f9e", shirt2="#9aa4b0", pattern="plate", pants="#30333a", hat=("helmet", "#9aa4b0")),
    "loyalist": dict(tone="tan", hair="#2a2018", shirt="#2c4f9e", shirt2="#f0f0f0", pattern="sash", pants="#30333a", hat=("bandana", "#2c4f9e")),
    "ironvale": dict(tone="brown", hair="#140e0a", shirt="#2a2a2a", shirt2="#8a1a1a", pattern="plate", pants="#1e1e1e", hat=("helmet", "#3a3a3a")),
    "sunreach": dict(tone="tan", hair="#d8b84a", shirt="#f8f1d8", shirt2="#d4af37", pattern="sash", pants="#e8d9a8", hat=("helmet", "#d4af37")),
    "syndicate": dict(tone="pale", hair="#101010", shirt="#161616", pants="#101010", hat=("hood", "#121212"), face=[("mask", "#1a1a1a")]),
    "fleet": dict(tone="tan", hair="#3a2a1a", shirt="#f0f0f0", shirt2="#2a4a7a", pattern="stripes", pants="#2a2a3a", hat=("bandana", "#c82a2a")),
    "enforcer": dict(tone="light", hair="#3a3a3a", shirt="#e8e8e8", shirt2="#b8b8c8", pattern="plate", pants="#c8c8d0", hat=("helmet", "#d8d8e0")),
    "cultist": dict(tone="pale", hair="#3a0a0a", shirt="#4a0a0a", shirt2="#d83a1a", pattern="robe", pants="#2a0a0a", hat=("hood", "#3a0a0a"),
                    face=[("redeyes", "#ff4a1a")], long_coat=True, coat="#3a0808"),
    "raider": dict(tone="tan", hair="#3a2a1a", shirt="#6b4a2a", shirt2="#3a2a1a", pattern="vest", pants="#3a2a1a", face=[("beard",)]),
    "outlaw": dict(tone="brown", hair="#1a1a1a", shirt="#5a3a2a", shirt2="#2a2a2a", pattern="sash", pants="#2a2a2a", hat=("bandana", "#2a2a2a")),
    "hunter": dict(tone="light", hair="#5a3a1a", shirt="#3a4a2a", shirt2="#6b4a2a", pattern="vest", pants="#3a3a2a", hat=("hood", "#3a4a2a")),
    "puppet_agent": dict(tone="pale", hair="#2a1a3a", shirt="#2a2a2a", shirt2="#8a3ad8", pattern="sash", pants="#1a1a1a", face=[("mask", "#2a2a2a")]),
    "duelist": dict(tone="tan", hair="#2a1a10", shirt="#c8c8c8", shirt2="#8a1a1a", pattern="split", pants="#3a3a3a"),
    "bandit": dict(tone="tan", hair="#3a2a1a", shirt="#5a4a3a", pants="#3a2a1a", hat=("bandana", "#5a1a1a")),
    "covenant_bandit": dict(tone="light", hair="#2a1a10", shirt="#4a3a2a", shirt2="#2c4f9e", pattern="sash", pants="#2a2a2a", hat=("hood", "#3a2a1a")),
    "bo": dict(tone="tan", hair="#a86a2a", shirt="#7aa84a", shirt2="#5a4028", pattern="vest", pants="#5a4028", hat=("cap", "#d8c86a")),
    "guard_wren": dict(tone="pale", hair="#c88a2a", hairstyle="long", shirt="#2c4f9e", shirt2="#9aa4b0", pattern="plate", pants="#30333a"),
    "smith_dov": dict(tone="brown", hair="#1a1a1a", hairstyle="bald", shirt="#5a3a20", shirt2="#2a2a2a", pattern="vest", pants="#2a2a2a", face=[("beard",)]),
    "widow_ines": dict(tone="light", hair="#5a5a5a", hairstyle="long", shirt="#1a1a1a", pants="#1a1a1a", hat=("hood", "#1a1a1a")),
    "dockhand_rui": dict(tone="dark", hair="#1a1a1a", shirt="#f0f0f0", shirt2="#2a4a7a", pattern="stripes", pants="#3a3a2a"),
    "scout_yara": dict(tone="tan", hair="#5a2a1a", hairstyle="long", shirt="#3a5a3a", shirt2="#6b4a2a", pattern="vest", pants="#3a3a2a", hat=("hood", "#3a5a3a")),
    "scout_tib": dict(tone="light", hair="#d8c86a", shirt="#3a5a3a", shirt2="#6b4a2a", pattern="vest", pants="#3a3a2a", hat=("cap", "#3a5a3a")),
    "citizen_a": dict(tone="light", hair="#5a3a1a", shirt="#f0e8c8", shirt2="#c8a46a", pattern="vest", pants="#5a4a3a", hat=("cap", "#f0f0f0")),
    "citizen_b": dict(tone="tan", hair="#2a1a10", hairstyle="long", shirt="#6a8ac8", pants="#3a3a4a", face=[("glasses",)]),
    "citizen_c": dict(tone="brown", hair="#1a1a1a", shirt="#7a7a7a", shirt2="#d8a020", pattern="sash", pants="#3a3a3a", hat=("helmet", "#d8a020")),
    "cultist_seer": dict(tone="grey", hair="#e8e8e8", hairstyle="long", shirt="#4a0a0a", shirt2="#d83a1a", pattern="robe", pants="#2a0a0a",
                         face=[("redeyes", "#ff4a1a"), ("paint", "#d83a1a")], long_coat=True, coat="#3a0808"),
    "rescue_civ": dict(tone="light", hair="#a86a2a", hairstyle="long", shirt="#c8a46a", pants="#5a4a3a"),
    "marlo": dict(tone="tan", hair="#5a3a1a", eyes="#3a7a3a", shirt="#2e6b3a", shirt2="#d4af37", pattern="vest", trim="#d4af37",
                  coat="#6b4220", pants="#4a3a2a", shoes="#2a1e12", belt="#3a2614", hat=("cap", "#7a2a2a"), face=[("beard", "#5a3a1a")]),
    "narrator": dict(tone="grey", hair="#101010", shirt="#101010", pants="#101010", hat=("hood", "#0a0a0a"), face=[("fullmask", "#0a0a0a", "#c82a2a")]),
}


def preview(images):
    """Front views of every skin, for checking how they look."""
    scale = 6
    cols = 10
    w, h = 16 * scale + 12, 32 * scale + 24
    rows = (len(images) + cols - 1) // cols
    sheet = Image.new("RGBA", (cols * w, rows * h), (120, 160, 210, 255))
    for i, (name, img) in enumerate(images):
        x0, y0 = (i % cols) * w + 6, (i // cols) * h + 6
        def blit(src, dx, dy, layer=None):
            part = img.crop(src).resize(((src[2] - src[0]) * scale, (src[3] - src[1]) * scale), Image.NEAREST)
            sheet.alpha_composite(part, (x0 + dx * scale, y0 + dy * scale))
        blit((8, 8, 16, 16), 4, 0)      # head front
        blit((40, 8, 48, 16), 4, 0)     # hat front
        blit((20, 20, 28, 32), 4, 8)    # body front
        blit((20, 36, 28, 48), 4, 8)    # jacket front
        blit((44, 20, 48, 32), 0, 8)    # right arm front
        blit((44, 36, 48, 48), 0, 8)
        blit((36, 52, 40, 64), 12, 8)   # left arm front
        blit((52, 52, 56, 64), 12, 8)
        blit((4, 20, 8, 32), 4, 20)     # right leg
        blit((4, 36, 8, 48), 4, 20)
        blit((20, 52, 24, 64), 8, 20)   # left leg
        blit((4, 52, 8, 64), 8, 20)
    return sheet


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    imgs = []
    for i, (name, spec) in enumerate(CHARACTERS.items()):
        img = draw(spec, 1000 + i)
        img.save(os.path.join(OUT, f"{name}.png"))
        imgs.append((name, img))
    preview(imgs).save(os.path.join(os.path.dirname(__file__), "skins_preview.png"))
    print(len(imgs), "skins drawn")
