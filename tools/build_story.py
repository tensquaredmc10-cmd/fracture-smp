"""Writes the story JSON into src/main/resources/data/fracture/story/. Run: python3 tools/build_story.py"""
import json, os, sys
sys.path.insert(0, os.path.dirname(__file__))
import story_s1, story_s2, story_s3, story_chapters, war_campaigns, quests, story_dims

OUT = os.path.join(os.path.dirname(__file__), "..", "src", "main", "resources", "data", "fracture", "story")
arcs = [story_s1.arc1(), story_s1.arc2(), story_s1.arc3(), story_s1.arc4(), story_s1.arc5(),
        story_s2.arc6(), story_s2.arc7(), story_s2.arc8(), story_s2.arc9(), story_s2.arc10(),
        story_s3.arc11(), story_s3.arc12(), story_s3.arc13()]

story_chapters.apply(arcs)
war_campaigns.apply(arcs)
story_dims.apply(arcs)
os.makedirs(os.path.join(OUT, "arcs"), exist_ok=True)
problems = []
for i, a in enumerate(arcs, 1):
    labels = {s["name"] for s in a["steps"] if s["type"] == "label"}
    places = set()
    for s in a["steps"]:
        if s["type"] == "build":
            places |= {s["name"], s["name"] + ".top", s["name"] + ".chest"}
        for key in ("then", "else", "label"):
            if s["type"] in ("if", "goto") and s.get(key) and s[key] not in labels:
                problems.append(f"arc {i}: missing label {s[key]}")
        for c in s.get("choices", []):
            if c.get("goto") and c["goto"] not in labels:
                problems.append(f"arc {i}: missing choice label {c['goto']}")
    json.dump(a, open(os.path.join(OUT, "arcs", f"arc{i:02d}.json"), "w"), indent=1)
    fights = sum(1 for s in a["steps"] if s["type"] == "fight")
    dialogues = sum(1 for s in a["steps"] if s["type"] == "dialogue")
    print(f"arc {i:2d} {a['title']:<22} steps={len(a['steps']):3d} fights={fights} dialogues={dialogues}")

json.dump(story_s3.ENDINGS, open(os.path.join(OUT, "endings.json"), "w"), indent=1)
import recaps
json.dump({"recaps": recaps.data()}, open(os.path.join(OUT, "recaps.json"), "w"), indent=1)
chars = json.load(open(os.path.join(OUT, "characters.json")))
chars.setdefault("unknown", {"name": "???", "skin": "steve", "color": "dark_gray"})
chars.update(quests.characters())
chars.update(story_chapters.CHARACTERS)
chars.update(story_dims.CHARACTERS)
chars.setdefault("marlo", {"name": "Marlo the Merchant", "color": "green"})
chars.setdefault("juno", {"name": "Juno of the Notice Board", "skin": "fracture:citizen_b", "color": "aqua"})
chars.setdefault("rook", {"name": "Rook the Arms Dealer", "skin": "fracture:outlaw", "color": "dark_red"})
import skins as _skins
for cid in chars:
    if cid in _skins.CHARACTERS:
        chars[cid]["skin"] = "fracture:" + cid
for cid in ("riven", "you"):
    if cid in chars:
        chars[cid]["skin"] = "hero"   # Riven wears YOUR skin; your portrait is your skin
q = quests.data()
json.dump(q, open(os.path.join(OUT, "quests.json"), "w"), indent=1)
ids = {x["id"] for x in q["quests"]}
for x in q["quests"]:
    if x.get("after") and x["after"] not in ids: problems.append(f"quest {x['id']} needs missing {x['after']}")
    for o in x["objectives"]:
        if o["type"] == "talk" and o["giver"] not in q["givers"]: problems.append(f"quest {x['id']} talks to unknown giver")
        for e in o.get("enemies", []):
            if e["char"] not in chars: problems.append(f"quest {x['id']} unknown enemy {e['char']}")
from collections import Counter
print("side quests:", len(q["quests"]), dict(Counter(x["id"].split("_")[0] for x in q["quests"])))
json.dump(chars, open(os.path.join(OUT, "characters.json"), "w"), indent=2)

# every character referenced must exist
used = set()
for a in arcs:
    for s in a["steps"]:
        for k in ("speaker", "char"):
            if s.get(k): used.add(s[k])
        for e in s.get("enemies", []) + s.get("allies", []) + s.get("targets", []):
            used.add(e["char"])
missing = used - set(chars)
if missing: problems.append(f"undefined characters: {missing}")
print("problems:", problems or "none")
