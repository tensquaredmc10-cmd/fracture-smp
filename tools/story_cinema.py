"""Season 1 remaster: cutscenes, world events and Codex biographies layered onto the existing arcs.
Inserted by build_story.py after every other story module (anchored on existing steps, so the story itself is unchanged)."""
from story_lib import *


def cutscene(*shots, dim=None):
    s = {"type": "cutscene", "shots": list(shots)}
    if dim:
        s["dim"] = dim
    return s


def shot(place, frm, to, look=(0, 2, 0), ticks=80, text=""):
    return {"place": place, "from": list(frm), "to": list(to), "look": list(look), "ticks": ticks, "text": text}


def flyover(place, r=22, h=14, texts=("", ""), ticks=90):
    """Two sweeping shots around a place: a high arc, then a lower push in."""
    return cutscene(shot(place, (-r, h, -r), (r, h, -r), ticks=ticks, text=texts[0]),
                    shot(place, (r, h // 2 + 2, r // 2), (r // 3, 4, r // 3), ticks=ticks, text=texts[1] if len(texts) > 1 else ""))


def orbit(place, r=9, h=4, ticks=70, text=""):
    return cutscene(shot(place, (-r, h, 0), (0, h, -r), ticks=ticks, text=text), shot(place, (0, h, -r), (r, h - 1, 0), ticks=ticks))


BIOS = {
    "kael": "Friendly face at spawn. The first person who talked to you like you belonged here.",
    "ivy": "Patches people up at the Crossroads. Sees more than she says.",
    "garrick": "Covenant tax collector. Sixteen iron, no exceptions.",
    "orrin": "Leads the Covenant that runs spawn. Measured, watchful, always counting.",
    "talon": "The arena's champion. Had never lost a duel.",
    "silas": "An inquisitor who swears someone pulls strings every reset. Nobody believes him.",
    "hexel": "Lives in a tower of pearls and secrets. Knows things he shouldn't.",
    "draxis": "Warlord of Ironvale. Takes whatever is left open.",
    "sola": "Queen of Sunreach. Pays better than Ironvale bleeds.",
    "mira": "The Syndicate's banker. Somebody has to count the money.",
    "mara": "Calls herself Nobody. Nobody ever finds her.",
    "pell": "A courier who carries more than letters.",
    "brine": "Captain of the only navy on the server.",
    "tess": "Runs the Forge. Builds what everyone else only draws.",
    "riven": "A fighter who learns from every duel. Not bad. Not yet.",
    "corr": "Marshal of the Mandate. Believes every king dies by the sword.",
    "odette": "A spymaster who admits what others hide.",
    "wick": "Calls the world a cage, and means it.",
    "quill": "Glitch's crew. Fast hands.",
    "bolt": "Glitch's crew. Faster feet.",
    "ember_a": "One of the Ember twins. Carries the shield.",
    "ember_b": "One of the Ember twins. Carries the bow.",
    "glitch": "Leader of a crew that shouldn't exist.",
    "ansel": "The name in the margins of every page.",
    "captain_aldric": "A soldier who still believes in orders.",
    "vex": "Runs the Arena Ladder. Everyone starts at the bottom.",
    "old_tomas": "Remembers more resets than he admits.",
    "brann": "Quartermaster. Counts every ingot twice.",
    "kora": "Sergeant. Shouts first, asks later.",
    "lin": "Treasurer. The ledgers never lie, she says.",
    "grell": "Bosun of Fleet Haven. Smells like the sea and bad decisions.",
    "nim": "Cartographer. Draws the world before it changes.",
    "hale": "A deputy who wants the law to mean something.",
    "ottar": "Smith. Good steel, bad jokes.",
    "edda": "Farmer. Feeds people who never thank her.",
    "sable": "A wanderer who walks the roads alone.",
    "marlo": "Merchant at the Crossroads market. Buys anything, sells most things.",
    "juno": "Keeps the notice board. Pays in iron for honest work.",
    "rook": "An arms dealer at the edge of the world. Everything is expensive.",
    "varn": "Warden of a keep in the Nether.",
    "forgekeeper": "Guardian of the forge beneath the forge.",
}


def _after(steps, pred, new, offset=1):
    for i, s in enumerate(steps):
        if pred(s):
            steps[i + offset:i + offset] = new if isinstance(new, list) else [new]
            return True
    return False


def _build(name):
    return lambda s: s.get("type") == "build" and s.get("name") == name


def _fight_has(who):
    return lambda s: s.get("type") == "fight" and any(e.get("char") == who for e in s.get("enemies", []))


def _do_has(text):
    return lambda s: s.get("type") == "do" and any(text in str(o) for o in s.get("do", []))


def apply(arcs):
    A = lambda n: arcs[n - 1]["steps"]
    # Arc 1: the opening shot of the world, the champion, the burned house
    _after(A(1), _build("spawn"), flyover("spawn", 34, 22, ("UNTRACEABLE SMP", "Reset #5. Nobody remembers the first four."), 110))
    _after(A(1), _fight_has("talon"), orbit("spawn", 7, 3, 70, "The arena champion. Undefeated."), offset=0)
    _after(A(1), _build("kael_burned"), [orbit("kael_burned", 8, 5, 80, "Smoke where a house stood."), do("weather:rain")])
    # Arc 2
    _after(A(2), _build("pearl_tower"), orbit("pearl_tower", 12, 10, 80, "A tower built out of other people's secrets."))
    _after(A(2), lambda s: s.get("type") == "title" and "Pearl Rain" in s.get("sub", ""), do("lightning:hero:5"))
    # Arc 3: the throne and the war
    _after(A(3), _build("throne"), flyover("throne", 26, 16, ("An empty throne.", "Everyone wants it.")))
    _after(A(3), _build("ashwar_1"), do("burn:ashwar_1:10"))
    _after(A(3), _build("ashwar_7"), [orbit("ashwar_7", 14, 8, 70, "The Ashen Keep."), do("quake:80")])
    # Arc 4
    _after(A(4), _build("undervault"), orbit("undervault", 6, 3, 70, "Under the world, the doors are older than the walls."))
    _after(A(4), _build("dark_hall"), orbit("dark_hall", 6, 2, 60, "Someone has been living down here."))
    # Arc 5: the burning of spawn
    _after(A(5), _build("summit"), flyover("summit", 30, 18, ("Every leader on the server, in one place.", "What could go wrong.")))
    _after(A(5), _do_has("bombard"), [do("quake:140", "burn:summit:24", "meteors:summit:6"),
                                      cutscene(shot("summit", (-26, 20, -26), (-10, 12, -10), ticks=100, text="Spawn is burning."))])
    # Arc 6
    _after(A(6), _build("maze"), orbit("maze", 14, 12, 70, "A maze built for one person: you."))
    _after(A(6), _build("observatory"), orbit("observatory", 10, 9, 70, "Someone has been watching from up here."))
    # Arc 7: the fleet
    _after(A(7), _build("flagship"), [flyover("flagship", 26, 12, ("The flagship.", "The only navy on the server.")), do("lightning:flagship:4")])
    # Arc 8: the forge
    _after(A(8), _build("forge"), flyover("forge", 28, 16, ("The Forge.", "Fire that never goes out.")))
    _after(A(8), _build("undergate"), orbit("undergate", 5, 2, 70, "Older than the first reset."))
    _after(A(8), _do_has("tp:underworld"), cutscene(shot("uw_hall", (-14, 8, -14), (-4, 3, -4), look=(0, 1, 0), ticks=110, text="The Underworld."),
                                                     shot("uw_hall", (4, 3, 4), (10, 5, 12), look=(0, 3, 17), ticks=90, text="No sky. No wind. Only heat."), dim="underworld"))
    _after(A(8), lambda s: s.get("type") == "build" and s.get("name") == "uw_forge", [], offset=1)
    _after(A(8), lambda s: s.get("type") == "reach" and s.get("place") == "uw_forge",
           cutscene(shot("uw_forge", (-24, 14, -24), (-10, 6, 0), look=(0, 4, 0), ticks=110, text="The First Forge."), dim="underworld"))
    # Arc 9: the edge
    _after(A(9), _build("edge_field"), [flyover("edge_field", 26, 18, ("The Edge.", "Where the world stops.")), do("lightning:edge_field:8", "quake:60")])
    # Arc 10
    _after(A(10), _build("hold"), orbit("hold", 12, 7, 70, "The Hold. Home, for now."))
    _after(A(10), lambda s: s.get("type") == "title" and "Burning Hold" in s.get("sub", ""), do("burn:hold:14"))
    # Arc 11
    _after(A(11), _build("courthouse"), orbit("courthouse", 12, 8, 70, "The Mandate's court. The law has a building now."))
    # Arc 12: holes in the world, the engine, the far shore
    _after(A(12), _build("hole1"), [do("quake:100", "eclipse:300"), orbit("hole1", 10, 10, 70, "The ground is being eaten.")])
    _after(A(12), _build("engine"), [flyover("engine", 30, 20, ("The Hollow Engine.", "It is hungry.")), do("meteors:engine:8", "quake:120")])
    _after(A(12), _do_has("tp:end"), cutscene(shot("far_shore", (-30, 18, 30), (-12, 6, 14), look=(0, 3, 0), ticks=120, text="The Far Shore."), dim="end"))
    # Arc 13: the core
    _after(A(13), _build("core"), orbit("core", 6, 3, 90, "The switch. Every reset began here."))
