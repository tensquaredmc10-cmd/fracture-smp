"""Estimates playtime by walking the story the way a player would (following choices and branches).
The numbers are assumptions about an average survival player, written down so they can be argued with."""
import json, math, os, sys

sys.path.insert(0, os.path.dirname(__file__))
ROOT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "data", "fracture", "story")

WALK = 4.3 * 0.75          # blocks per second, with terrain, detours and a few stops
GEAR_MIN = {"iron": 45, "diamond2": 120, "diamond": 210, "netherite2": 420, "netherite": 540}  # cumulative minutes of survival progress
ITEM_MIN = {  # minutes to gather one unit (rough)
    "golden_carrot": 1.2, "bread": 0.25, "stone_bricks": 0.08, "lantern": 0.6, "blaze_rod": 4.0, "magma_cream": 4.0,
    "string": 0.3, "spruce_log": 0.2, "cobblestone": 0.03, "oak_planks": 0.05, "tnt": 1.0, "totem_of_undying": 25,
    "golden_apple": 2.5, "iron_ingot": 0.6, "white_banner": 3, "minecraft:iron_ingot": 0.6}
REGIONS = {"crossroads": (0, 0), "ironvale": (320, -260), "sunreach": (-220, 300), "ashlands": (300, 0), "undervault": (0, -300),
           "fleet_haven": (-380, -70), "forge": (0, 360), "edge": (900, 0), "mandate": (-260, -260), "engine_waste": (300, 300)}


class Walker:
    def __init__(self, pick_last):
        self.flags, self.dead, self.trust = set(), set(), {}
        self.score = {"fear": 0, "renown": 0, "crown": 0, "named_kills": 0, "pages": 0, "keys": 0}
        self.pick_last = pick_last
        self.pos = (0, 0)
        self.places = {}
        self.gear_done = 0

    def cond(self, c):
        if not c or c == "true":
            return True
        return any(all(self.atom(a.strip()) for a in part.split("&&")) for part in c.split("||"))

    def atom(self, a):
        if a.startswith("!"):
            return not self.atom(a[1:])
        if a.startswith("flag:"):
            return a[5:] in self.flags
        if a.startswith("alive:"):
            return a[6:] not in self.dead
        if a.startswith("dead:"):
            return a[5:] in self.dead
        for op in (">=", "<=", "==", "!=", ">", "<"):
            if op in a:
                k, v = a.split(op)
                k = k.strip()
                val = self.trust.get(k[6:], 0) if k.startswith("trust:") else self.score.get(k, 0)
                if k.startswith("alivecount:"):
                    val = sum(1 for w in k[11:].split(",") if w not in self.dead)
                return eval(f"{val}{op}{int(v)}")
        return False

    def run(self, ops):
        for o in ops:
            k, _, arg = o.partition(":")
            if k == "flag": self.flags.add(arg)
            elif k == "unflag": self.flags.discard(arg)
            elif k == "kill": self.dead.add(arg)
            elif k == "trust":
                who, d = arg.split(":")
                self.trust[who] = self.trust.get(who, 0) + int(d)
            elif k in ("fear", "renown", "crown"): self.score[k] += int(arg)
            elif k == "page": self.score["pages"] += 1

    def where(self, step):
        if step.get("place") in self.places:
            x, z = self.places[step["place"]]
        elif step.get("at") == "hero":
            return self.pos
        else:
            rx, rz = step.get("region", self.region)
            at = step.get("at", [0, 0, 0]) if isinstance(step.get("at"), list) else [0, 0, 0]
            x, z = rx + at[0], rz + at[2]
        off = step.get("offset", [0, 0, 0])
        return (x + off[0], z + off[2])

    def travel(self, target):
        d = math.dist(self.pos, target)
        self.pos = target
        return d / WALK / 60

    def arc(self, a):
        self.region = a["region"]
        steps = a["steps"]
        labels = {s["name"]: i for i, s in enumerate(steps) if s["type"] == "label"}
        mins = {"travel": 0.0, "fights": 0.0, "talk": 0.0, "gather": 0.0, "gear": 0.0}
        i, guard = 0, 0
        while i < len(steps) and guard < 5000:
            guard += 1
            s = steps[i]
            t = s["type"]
            i += 1
            if t != "if" and "if" in s and not self.cond(s["if"]):
                continue
            if t == "build":
                self.places[s["name"]] = self.where(s)
                self.places[s["name"] + ".top"] = self.places[s["name"]]
            elif t in ("title", "chat"):
                mins["talk"] += 0.2
            elif t == "do":
                self.run(s["do"])
                if s.get("do") and str(s["do"][0]).startswith("ending:"):
                    return mins, True
            elif t == "wait":
                mins["talk"] += s["ticks"] / 1200
            elif t == "goto":
                i = labels[s["label"]]
            elif t == "if":
                tgt = s.get("then") if self.cond(s["cond"]) else s.get("else")
                if tgt:
                    i = labels[tgt]
            elif t == "dialogue":
                mins["talk"] += 0.3 + 0.2 * len(s.get("lines", []))
                ch = [c for c in s.get("choices", []) if self.cond(c.get("if", "true"))]
                if ch:
                    c = ch[-1] if self.pick_last else ch[0]
                    self.run(c.get("do", []))
                    if any(str(o).startswith("ending:") for o in c.get("do", [])):
                        return mins, True
                    if c.get("goto"):
                        i = labels[c["goto"]]
                self.run(s.get("do", []))
            elif t == "reach":
                mins["travel"] += self.travel(self.where(s)) + 0.5
            elif t == "fight":
                self.pos = self.where(s) if s.get("at") != "hero" else self.pos
                n = 0.0
                for e in s["enemies"]:
                    if self.cond(e.get("if", "true")) and (e["char"] not in self.dead):
                        n += {"grunt": 0.6, "elite": 1.4, "champion": 3.5}[e["tier"]] * e.get("count", 1)
                        if not e.get("yield"):
                            self.dead.add(e["char"]) if e["char"] in ("silas",) else None
                mins["fights"] += n + 3.0   # + healing, eating, regearing between fights
                self.run(s.get("win", []))
            elif t == "battle":
                if s.get("at") != "hero":
                    self.pos = self.where(s)
                per = {}
                for e in s["army"]:
                    if self.cond(e.get("if", "true")):
                        per[e["tier"]] = per.get(e["tier"], 0) + e.get("weight", 1)
                wsum = sum(per.values()) or 1
                avg = sum({"grunt": 0.5, "elite": 1.0, "champion": 3.0}[k] * v for k, v in per.items()) / wsum
                mode = s["mode"]
                if mode == "annihilate":
                    m = s["total"] * avg
                elif mode == "commander":
                    m = s["total"] * 0.6 * avg + 3
                else:
                    m = s["seconds"] / 60 * 1.6 + s["maxAlive"] * avg * 0.5
                mins["fights"] += m + 5   # + gearing up, healing, a retreat or two
                self.run(s.get("win", []))
            elif t == "collect":
                item = s["item"].split(":")[1]
                mins["gather"] += ITEM_MIN.get(item, 0.5) * s["count"] + 3
            elif t == "gear":
                key = s["tier"] + ("2" if s.get("pieces", 4) == 2 else "")
                total = GEAR_MIN.get(key, 0)
                if total > self.gear_done:
                    mins["gear"] += total - self.gear_done
                    self.gear_done = total
            elif t == "clues":
                c = self.where(s)
                mins["travel"] += self.travel(c)
                mins["talk"] += 1.2 * len([n for n in s["npcs"] if self.cond(n.get("if", "true"))])
            elif t == "npc":
                pass
            elif t == "rescue":
                mins["fights"] += 1.5
            elif t == "destroy":
                mins["fights"] += 3
            elif t == "await_build":
                mins["talk"] += 1.0
            elif t == "ending":
                return mins, True
            elif t == "ending_select":
                return mins, True
        return mins, False


def side_quests():
    q = json.load(open(os.path.join(ROOT, "quests.json")))
    givers = q["givers"]
    total = 0.0
    by_kind = {}
    for x in q["quests"]:
        g = givers[x["giver"]]
        gx, gz = REGIONS.get(g["region"], (0, 0))
        pos = (gx + g["at"][0], gz + g["at"][1])
        start = pos
        m = 1.0
        for o in x["objectives"]:
            if o["type"] in ("reach", "fight", "loot", "talk"):
                rx, rz = REGIONS.get(o.get("region", "crossroads"), (0, 0))
                tgt = (rx + o["at"][0], rz + o["at"][1])
                m += math.dist(pos, tgt) / WALK / 60
                pos = tgt
            if o["type"] == "fight":
                m += sum({"grunt": 0.6, "elite": 1.4, "champion": 3.5}[e["tier"]] * e.get("count", 1) for e in o["enemies"]) + 2
            if o["type"] == "collect":
                m += ITEM_MIN.get(o["item"], 0.5) * o["count"] + 2
            if o["type"] == "loot":
                m += 1
        m += 0.5 * math.dist(pos, start) / WALK / 60  # many players chain quests, so count half the walk back
        total += m
        k = x["id"].split("_")[0]
        by_kind[k] = by_kind.get(k, 0) + m
    return total, by_kind


if __name__ == "__main__":
    arcs = [json.load(open(os.path.join(ROOT, "arcs", f"arc{i:02d}.json"))) for i in range(1, 14)]
    for label, last in (("first choices", False), ("last choices", True)):
        w = Walker(last)
        grand = {"travel": 0, "fights": 0, "talk": 0, "gather": 0, "gear": 0}
        print(f"\nMain story, always picking the {label}:")
        for n, a in enumerate(arcs, 1):
            m, ended = w.arc(a)
            for k in grand:
                grand[k] += m[k]
            print(f"  Arc {n:2d} {a['title']:<22} {sum(m.values()) / 60:5.1f} h   " + "  ".join(f"{k} {v / 60:.1f}" for k, v in m.items()))
            if ended:
                print(f"  (story ended in arc {n})")
                break
        print(f"  TOTAL {sum(grand.values()) / 60:.1f} h   " + "  ".join(f"{k} {v / 60:.1f}h" for k, v in grand.items()))
    t, kinds = side_quests()
    print(f"\nSide quests: {t / 60:.1f} h  " + "  ".join(f"{k} {v / 60:.1f}h" for k, v in kinds.items()))
