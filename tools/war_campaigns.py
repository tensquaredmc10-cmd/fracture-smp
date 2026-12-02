"""War campaigns: big outnumbered battles woven into the arcs.
Every battle is one player (plus maybe a few allies) against an army that keeps coming."""
import math
import random
from story_lib import *
import story_chapters as ch

R = random.Random(777)
S = soldier
A = ally

# keep battlefields away from cities and story places
BASE_AVOID = [(0, 0, 175), (300, 0, 60), (320, -260, 95), (-220, 300, 95), (0, -300, 70), (-380, -70, 75), (-360, 0, 30),
              (0, 360, 45), (0, 440, 60), (900, 0, 45), (-260, -260, 85), (300, 300, 45), (-160, 160, 25), (-100, 120, 15),
              (150, -150, 30), (-150, -120, 30), (-140, 160, 30), (160, 150, 30), (600, 30, 30), (-30, 210, 30), (200, -360, 30),
              (-300, 140, 30), (-150, 90, 22), (170, -90, 15), (130, 12, 12), (145, 60, 12), (-140, 40, 12), (125, -40, 12)]
USED = []


def site(near, dmin, dmax):
    avoid = BASE_AVOID + [(x, z, 30) for x, z in ch.CHAPTER_SPOTS] + [(x, z, 40) for x, z in USED]
    for _ in range(800):
        a = R.random() * math.tau
        d = dmin + R.random() * (dmax - dmin)
        x, z = int(near[0] + math.cos(a) * d), int(near[1] + math.sin(a) * d)
        if all((x - ax) ** 2 + (z - az) ** 2 > ar * ar for ax, az, ar in avoid):
            USED.append((x, z))
            ch.spot(x, z)
            return [x, z]
    raise RuntimeError(f"no battlefield near {near}")


SUPPLIES = [["give:minecraft:golden_apple*2", "give:minecraft:cooked_beef*16"],
            ["give:minecraft:arrow*32", "give:minecraft:golden_carrot*8"],
            ["give:minecraft:golden_carrot*12", "give:minecraft:golden_apple*3"],
            ["give:minecraft:ender_pearl*4", "give:minecraft:cooked_porkchop*16"],
            ["give:minecraft:totem_of_undying", "give:minecraft:golden_apple*2"]]


def war(tag, n, title, lines, speaker, where, mode, army, total=30, max_alive=8, seconds=120, radius=6, commander=None,
        allies=None, style="ash", supplies=None, if_=None, hint=None, size=16, structure="arena"):
    """One battle chapter: briefing, march to the field, the battle, then supplies."""
    name = f"{tag}_{n}"
    hint = hint or {
        "annihilate": "Destroy the whole army. They will keep coming.",
        "survive": f"Stay alive for {seconds} seconds against endless waves.",
        "hold": f"Stand on the point for {seconds} seconds. Leaving pauses the clock.",
        "capture": f"Clear the flag and stand on it until it is yours ({seconds} s).",
        "commander": "Cut through the army and kill their commander.",
    }[mode]
    steps = [chapter(title)]
    if if_:
        steps[0]["if"] = if_
    if speaker:
        d = dialogue(speaker, lines, if_=f"alive:{speaker}" if speaker not in ("you", "narrator") else None)
        steps.append(d)
        if speaker not in ("you", "narrator"):
            steps.append(dict(msg(lines[-1]), **{"if": f"dead:{speaker}"}))
    else:
        steps.append(msg(" ".join(lines)))
    if where == "hero":
        steps.append(battle(title.split(": ", 1)[-1], mode, army, total, max_alive, seconds, radius, commander, allies, hint,
                            win=supplies or SUPPLIES[n % len(SUPPLIES)], at="hero"))
    else:
        steps.append(build(structure, name, region=where, size=size, style=style))
        steps.append(reach(f"March to the battlefield: {title.split(': ', 1)[-1]}", place=name, radius=12))
        steps.append(battle(title.split(": ", 1)[-1], mode, army, total, max_alive, seconds, radius, commander, allies, hint,
                            win=supplies or SUPPLIES[n % len(SUPPLIES)], place=name))
    if if_:
        for s in steps[1:]:
            s["if"] = if_ if "if" not in s else f"{if_} && {s['if']}"
    return [s for s in steps if s is not None]


# ================================================================ Arc 3: the Ashlands War
def ashlands_war():
    foe = [S("sunreach", "grunt", "crossbow", 3, "flag:side_ironvale || flag:side_own"),
           S("sunreach", "elite", "sword_shield", 2, "flag:side_ironvale || flag:side_own"),
           S("ironvale", "grunt", "sword", 3, "flag:side_sunreach || flag:side_own"),
           S("ironvale", "elite", "mace", 2, "flag:side_sunreach || flag:side_own")]
    friends = [A("ironvale", "elite", "mace", if_="flag:side_ironvale"), A("sunreach", "elite", "crossbow", if_="flag:side_sunreach"),
               A("raider", "grunt", "sword", if_="flag:faction_founded")]
    ash = (300, 0)
    out = [msg("The Glass Bridge was only the beginning. The Ashlands War has started.")]
    out += war("ashwar", 1, "War 3.1: Scorched Ridge", ["They hold the ridge with twenty-four soldiers.", "We have you. That should be enough."],
               "draxis", site(ash, 70, 140), "annihilate", foe, total=24, max_alive=6, allies=friends)
    out += war("ashwar", 2, "War 3.2: The Railway Depot", ["The old depot controls every cart line in the Ashlands.", "Hold it until our engineers arrive."],
               "sola", site(ash, 70, 140), "hold", foe, seconds=100, max_alive=7)
    out += war("ashwar", 3, "War 3.3: Ember Fields", ["Their flag flies over the Ember Fields. Tear it down and raise ours."],
               "draxis", site(ash, 80, 150), "capture", foe, seconds=60, max_alive=7, radius=5)
    out += war("ashwar", 4, "War 3.4: The Night Raid", ["They're coming tonight. All of them.", "Survive until dawn."],
               None, "hero", "survive", foe, seconds=150, max_alive=8)
    out += war("ashwar", 5, "War 3.5: The Basalt Gate", ["Their field captain is behind the gate. Kill him and the army scatters."],
               "sola", site(ash, 80, 150), "commander", foe, total=36, max_alive=8,
               commander={"char": "raider", "tier": "champion", "kit": "axe_shield", "name": "Captain Ravik the Wall"})
    out += war("ashwar", 6, "War 3.6: The Burning Orchard", ["Thirty-six of them in the orchard. No retreat for anyone."],
               "draxis", site(ash, 90, 160), "annihilate", foe, total=36, max_alive=8, allies=friends)
    out += war("ashwar", 7, "War 3.7: The Ashen Keep", ["Take the old keep and the Ashlands are ours."],
               "sola", site(ash, 90, 160), "capture", foe, seconds=90, max_alive=9, radius=6, style="throne")
    out += war("ashwar", 8, "War 3.8: The Last Push", ["Forty-five soldiers. One last battle before anyone signs a treaty."],
               "draxis", site(ash, 90, 170), "annihilate", foe, total=45, max_alive=10, allies=friends,
               supplies=["give:minecraft:totem_of_undying", "give:minecraft:diamond*4", "renown:+10"])
    return out


# ================================================================ Arc 4: the Syndicate Purge
def syndicate_purge():
    foe = [S("syndicate", "grunt", "assassin", 2), S("syndicate", "elite", "sword", 3), S("syndicate", "elite", "potion", 2)]
    out = []
    out += war("purge", 1, "War 4.1: Smoke in the Market", ["The Syndicate is striking back. They're in the Crossroads market.", "Hold the square."],
               "ivy", "hero", "hold", foe, seconds=90, max_alive=7)
    out += war("purge", 2, "War 4.2: The Dark Fields", ["A hamlet went dark last night. Invisible killers in the wheat."],
               None, site((0, 0), 190, 300), "survive", foe, seconds=120, max_alive=8, style="dark")
    out += war("purge", 3, "War 4.3: The Lieutenant", ["Nobody's lieutenant leads the raids. Find him."],
               "ivy", site((0, -300), 90, 160), "commander", foe, total=32, max_alive=8,
               commander={"char": "syndicate", "tier": "champion", "kit": "assassin", "name": "Lieutenant Hush"})
    out += war("purge", 4, "War 4.4: Burn the Nest", ["Their last nest. Every one of them, or they'll be back."],
               "you", site((0, -300), 90, 170), "annihilate", foe, total=40, max_alive=9, style="deep")
    return out


# ================================================================ Arc 6: the Manhunt
def manhunt():
    hunters = [S("hunter", "elite", "sword", 3), S("hunter", "elite", "crossbow", 2), S("hunter", "elite", "pearl", 1), S("hunter", "grunt", "sword", 2)]
    out = [msg("Every empire wants your head. Wherever you stand, they will find you.")]
    out += war("hunt", 1, "Manhunt 6.1: Caught in the Open", ["Bounty hunters. A lot of them."], None, "hero", "survive", hunters, seconds=120, max_alive=8)
    out += war("hunt", 2, "Manhunt 6.2: The Toll Bridge", ["They've blocked every road. Break through."], None, site((0, 0), 200, 320), "annihilate", hunters, total=30, max_alive=8, style="spawn")
    out += war("hunt", 3, "Manhunt 6.3: The Hunt Master", ["The guild sent its best. Kill the hunt master and the rest lose their nerve."],
               None, "hero", "commander", hunters, total=30, max_alive=8,
               commander={"char": "hunter", "tier": "champion", "kit": "pearl", "name": "Hunt Master Vael"})
    out += war("hunt", 4, "Manhunt 6.4: Last Stand at the Mill", ["Cornered at an old mill. Hold until nightfall."], None, site((0, 0), 200, 340), "hold", hunters, seconds=120, max_alive=9, style="spawn")
    return out


# ================================================================ Arc 7: the Fleet War
def fleet_war():
    foe = [S("fleet", "grunt", "sword", 2, "!flag:fleet_joined"), S("fleet", "elite", "trident", 3, "!flag:fleet_joined"),
           S("sunreach", "elite", "crossbow", 3, "flag:fleet_joined"), S("sunreach", "grunt", "sword_shield", 2, "flag:fleet_joined")]
    fl = (-380, -70)
    out = [msg("Brine's fall started a war on every coast.")]
    out += war("fleet", 1, "War 7.1: Raid on the Docks", ["Ships are burning at the docks!", "Hold the pier."], "ivy", site(fl, 90, 160), "hold", foe, seconds=100, max_alive=8, style="spawn")
    out += war("fleet", 2, "War 7.2: Boarding Action", ["A warship is anchored off the coast. Take her."], None, site(fl, 100, 180), "capture", foe, seconds=70, max_alive=8, structure="ship")
    out += war("fleet", 3, "War 7.3: The Smuggler Coast", ["Forty raiders hide in the coves. Clear them out."], None, site(fl, 100, 200), "annihilate", foe, total=40, max_alive=9, style="spawn")
    out += war("fleet", 4, "War 7.4: The First Mate", ["Brine's first mate rallied what's left. End her."], None, site(fl, 110, 200), "commander", foe, total=36, max_alive=9,
               commander={"char": "fleet", "tier": "champion", "kit": "trident", "name": "First Mate Corra"})
    out += war("fleet", 5, "War 7.5: The Storm Beach", ["They're landing everything they have on the storm beach.", "Survive the landing."], None, site(fl, 110, 210), "survive", foe, seconds=160, max_alive=10, style="spawn")
    return out


# ================================================================ Arc 8: the Siege of the Forge
def forge_siege():
    foe = [S("raider", "grunt", "sword", 3), S("raider", "elite", "tnt", 1), S("ironvale", "elite", "mace", 2), S("sunreach", "elite", "crossbow", 2)]
    out = [msg("Word of the railgun spread. Every army on the server wants it.")]
    out += war("forge", 1, "Siege 8.1: The Outer Ring", ["They're at the outer ring. Hold the line."], "tess", site((0, 360), 60, 120), "hold", foe, seconds=110, max_alive=8, style="forge", size=14)
    out += war("forge", 2, "Siege 8.2: Sappers", ["Sappers with TNT are digging under the walls. Kill them all."], "tess", site((0, 360), 60, 120), "annihilate", foe, total=40, max_alive=9, style="forge", size=14)
    out += war("forge", 3, "Siege 8.3: The Long Night", ["They won't stop. Neither will we."], None, "hero", "survive", foe, seconds=180, max_alive=10)
    out += war("forge", 4, "Siege 8.4: The Siege General", ["Their general is on the hill. Railgun range."], "tess", site((0, 360), 80, 140), "commander", foe, total=40, max_alive=10,
               commander={"char": "ironvale", "tier": "champion", "kit": "mace", "name": "Siege General Hask"})
    return out


# ================================================================ Arc 9: the Race to the Edge
def edge_race():
    foe = [S("ironvale", "elite", "mace", 3), S("sunreach", "elite", "crossbow", 3), S("ironvale", "grunt", "sword", 2), S("sunreach", "grunt", "potion", 1)]
    out = []
    for n, (x, title, mode, extra) in enumerate([(380, "Race 9.1: Waystation East", "hold", {"seconds": 100}),
                                                  (480, "Race 9.2: The Broken Viaduct", "annihilate", {"total": 40}),
                                                  (690, "Race 9.3: Two Armies", "survive", {"seconds": 160}),
                                                  (760, "Race 9.4: The Vanguard", "commander", {"total": 40, "commander": {"char": "ironvale", "tier": "champion", "kit": "mace", "name": "Vanguard Ulla"}}),
                                                  (830, "Race 9.5: The Glitch Line", "capture", {"seconds": 80})], 1):
        out += war("race", n, title, ["Both empires are racing for the cannons. Get there first."], None, site((x, 0), 50, 110), mode, foe,
                   max_alive=10, style="edge" if x > 700 else "ash", **extra)
    return out


# ================================================================ Arc 11: the Law War
def law_war():
    vs_outlaws = [S("outlaw", "grunt", "sword", 3, "flag:lawman"), S("outlaw", "elite", "crossbow", 2, "flag:lawman"), S("outlaw", "elite", "tnt", 1, "flag:lawman")]
    vs_law = [S("enforcer", "elite", "sword_shield", 3, "flag:outlaw"), S("enforcer", "grunt", "axe_shield", 2, "flag:outlaw"), S("enforcer", "elite", "crossbow", 2, "flag:outlaw")]
    foe = vs_outlaws + vs_law
    m = (-260, -260)
    out = [msg("The Mandate's war spreads to every road and hamlet.")]
    plans = [("Law War 11.1: Roadblock", "annihilate", {"total": 36}), ("Law War 11.2: The Hamlet Uprising", "hold", {"seconds": 110}),
             ("Law War 11.3: The Armory", "capture", {"seconds": 80}), ("Law War 11.4: The Iron Column", "annihilate", {"total": 48}),
             ("Law War 11.5: Night of Warrants", "survive", {"seconds": 170}), ("Law War 11.6: The Warden", "commander", {"total": 44, "commander": {"char": "enforcer", "tier": "champion", "kit": "sword_shield", "name": "Warden Kesh"}}),
             ("Law War 11.7: The Bridge of Writs", "hold", {"seconds": 130}), ("Law War 11.8: The Last Courthouse", "annihilate", {"total": 60})]
    for n, (title, mode, extra) in enumerate(plans, 1):
        out += war("law", n, title, ["The law, or the outlaws. Tonight you decide with steel."], None, site(m, 100, 220), mode, foe,
                   max_alive=10, style="law", **extra)
    return out


# ================================================================ Arc 12: the Siege of the Hollow Engine
def engine_siege():
    foe = [S("cultist", "grunt", "tnt", 2), S("cultist", "elite", "sword", 3), S("cultist", "elite", "potion", 2), S("cultist", "elite", "crossbow", 1)]
    coal = [A("draxis", "champion", "mace", if_="flag:coal_draxis"), A("sola", "champion", "crossbow", if_="flag:coal_sola"),
            A("corr", "champion", "sword_shield", if_="flag:coal_corr"), A("silas", "champion", "potion", if_="flag:silas_believed")]
    e = (300, 300)
    out = [msg("The coalition marches on the Hollow Waste. The Engine's cult is waiting.")]
    plans = [("Siege 12.1: The Outer Pylons", "capture", {"seconds": 80}), ("Siege 12.2: The Ash Wall", "annihilate", {"total": 50}),
             ("Siege 12.3: Supply Line", "hold", {"seconds": 140}), ("Siege 12.4: The Cult General", "commander", {"total": 50, "commander": {"char": "cultist", "tier": "champion", "kit": "tnt", "name": "General Cinder"}}),
             ("Siege 12.5: The Black Night", "survive", {"seconds": 200}), ("Siege 12.6: The Inner Pylons", "capture", {"seconds": 100}),
             ("Siege 12.7: The Fanatics", "annihilate", {"total": 64})]
    for n, (title, mode, extra) in enumerate(plans, 1):
        out += war("engine", n, title, ["The coalition is behind you. The whole cult is in front of you."], None, site(e, 110, 200), mode, foe,
                   max_alive=11, style="engine", allies=coal if n in (2, 4, 7) else None, **extra)
    return out


# ================================================================ Arc 13: the Final War
def final_war():
    foe = [S("loyalist", "elite", "sword_shield", 2), S("ironvale", "elite", "mace", 2), S("sunreach", "elite", "crossbow", 2),
           S("enforcer", "elite", "axe_shield", 2), S("puppet_agent", "elite", "pearl", 1), S("cultist", "elite", "tnt", 1)]
    out = [msg("Every army left on the server marches on the Crossroads. Whoever holds spawn holds the switch beneath it.")]
    plans = [("Final War 13.1: The Gates", "hold", [0, 0, 100 - 8], {"seconds": 150}),
             ("Final War 13.2: The Plaza", "annihilate", [0, 0, 18], {"total": 60}),
             ("Final War 13.3: The Keep", "capture", [0, 0, -57], {"seconds": 100}),
             ("Final War 13.4: The Long Night", "survive", [0, 0, 30], {"seconds": 240}),
             ("Final War 13.5: The Last General", "commander", [0, 0, 50], {"total": 70, "commander": {"char": "raider", "tier": "champion", "kit": "copy", "name": "The Last General"}})]
    for n, (title, mode, at, extra) in enumerate(plans, 1):
        steps = [chapter(title), msg("The battle for spawn continues."),
                 reach(f"Hurry to {title.split(': ')[1].lower()}", region=[0, 0], at=at, radius=12),
                 battle(title.split(": ")[1], mode, foe, max_alive=12, region=[0, 0], at=at,
                        hint="The Final War. Use everything you have.", win=SUPPLIES[n % len(SUPPLIES)], **{k: v for k, v in extra.items()})]
        out += steps
    return out


# ================================================================ Arc 2: the Covenant Crackdown
def crackdown():
    foe = [S("covenant_guard", "grunt", "sword_shield", 3), S("covenant_guard", "elite", "axe_shield", 1), S("covenant_guard", "grunt", "crossbow", 2)]
    out = [msg("Orrin declares martial law. Covenant patrols arrest anyone who looks at them wrong.")]
    out += war("crack", 1, "Crackdown 2.1: The Checkpoint", ["A Covenant checkpoint blocks the east road. Twenty guards.", "Kael would have found a way around. Kael is gone."],
               "ivy", site((0, 0), 190, 280), "annihilate", foe, total=20, max_alive=6, style="spawn")
    out += war("crack", 2, "Crackdown 2.2: The Tax Barn", ["They're seizing the hamlets' harvest. Hold the barn until the farmers get away."],
               None, site((0, 0), 190, 300), "hold", foe, seconds=90, max_alive=6, style="spawn")
    out += war("crack", 3, "Crackdown 2.3: The Patrol Captain", ["The captain who ordered the seizures rides with his patrol. Unhorse him."],
               None, "hero", "commander", foe, total=24, max_alive=7,
               commander={"char": "covenant_guard", "tier": "champion", "kit": "sword_shield", "name": "Patrol Captain Bryce"})
    return out


# ================================================================ Arc 5: the Fugitive War
def fugitive_war():
    foe = [S("loyalist", "grunt", "sword", 3), S("loyalist", "elite", "sword_shield", 2), S("covenant_guard", "elite", "crossbow", 2), S("hunter", "elite", "pearl", 1)]
    out = [msg("Framed for the Burning, you are the most hunted player on the server.")]
    out += war("fugitive", 1, "Fugitive 5.1: The Ditch Road", ["They found the safehouse. Run, or fight your way out."], None, "hero", "survive", foe, seconds=140, max_alive=9)
    out += war("fugitive", 2, "Fugitive 5.2: The Burned Chapel", ["A burned chapel on the hill. One way in. Make them pay for every step."],
               None, site((0, 0), 220, 320), "hold", foe, seconds=120, max_alive=9, style="ash")
    out += war("fugitive", 3, "Fugitive 5.3: Breaking the Cordon", ["Forty soldiers surround the valley. Break the cordon."],
               None, site((0, 0), 230, 340), "annihilate", foe, total=40, max_alive=9, style="spawn")
    out += war("fugitive", 4, "Fugitive 5.4: The Witch-Finder", ["The man leading the hunt calls himself the Witch-Finder.", "He is the last thing between you and the truth."],
               None, "hero", "commander", foe, total=36, max_alive=9,
               commander={"char": "loyalist", "tier": "champion", "kit": "potion", "name": "The Witch-Finder"})
    return out


# ================================================================ Arc 10: the Night of Knives
def night_of_knives():
    foe = [S("raider", "elite", "sword", 3), S("puppet_agent", "elite", "pearl", 1), S("raider", "elite", "crossbow", 2), S("raider", "grunt", "tnt", 1)]
    out = [msg("The betrayers had paid friends. Every one of them is coming for you tonight.")]
    out += war("knives", 1, "Knives 10.1: The Burning Hold", ["Your hold is burning. Get out alive."], None, "hero", "survive", foe, seconds=160, max_alive=10)
    out += war("knives", 2, "Knives 10.2: The Bridge at Dawn", ["They're waiting at the bridge. All of them."], None, site((0, 0), 200, 320), "annihilate", foe, total=48, max_alive=10, style="ash")
    out += war("knives", 3, "Knives 10.3: Paymaster", ["Someone paid for all of this. The paymaster rides with them."], None, "hero", "commander", foe, total=40, max_alive=10,
               commander={"char": "puppet_agent", "tier": "champion", "kit": "assassin", "name": "The Paymaster"})
    return out


_CACHE = {}


def _memo(f):
    def g():
        if f.__name__ not in _CACHE:
            _CACHE[f.__name__] = f()
        import copy
        return copy.deepcopy(_CACHE[f.__name__])
    g.__name__ = f.__name__
    return g


ashlands_war, syndicate_purge, manhunt, fleet_war, forge_siege, edge_race, law_war, engine_siege, final_war, crackdown, fugitive_war, night_of_knives = map(
    _memo, (ashlands_war, syndicate_purge, manhunt, fleet_war, forge_siege, edge_race, law_war, engine_siege, final_war, crackdown, fugitive_war, night_of_knives))


def apply(arcs):
    """Weaves the campaigns into the arcs (call after story_chapters.apply)."""
    def insert_after(arc, pred, steps):
        k = next(i for i, s in enumerate(arc["steps"]) if pred(s))
        arc["steps"][k + 1:k + 1] = steps

    def insert_before(arc, pred, steps):
        k = next(i for i, s in enumerate(arc["steps"]) if pred(s))
        arc["steps"][k:k] = steps

    a = {i + 1: arcs[i] for i in range(len(arcs))}
    insert_after(a[3], lambda s: s["type"] == "fight" and "Glass Bridge battle" in s.get("hint", ""), ashlands_war())
    a[4]["steps"].extend(syndicate_purge())
    insert_after(a[6], lambda s: s["type"] == "chat" and "posted a bounty" in s.get("text", ""), manhunt())
    a[7]["steps"].extend(fleet_war())
    a[8]["steps"].extend(forge_siege())
    insert_before(a[9], lambda s: s.get("type") == "build" and s.get("name") == "edge_field", edge_race())
    a[11]["steps"].extend(law_war())
    insert_before(a[12], lambda s: s.get("type") == "build" and s.get("name") == "engine", engine_siege())
    insert_before(a[13], lambda s: s.get("type") == "build" and s.get("name") == "core", final_war())
    insert_before(a[2], lambda s: s["type"] == "chat" and "Kael was blown up" in s.get("text", ""), crackdown())
    insert_after(a[5], lambda s: s.get("type") == "build" and s.get("name") == "safehouse", fugitive_war())
    insert_after(a[10], lambda s: s["type"] == "fight" and "night it all falls" in s.get("hint", ""), night_of_knives())


def all_spots():
    """Generates every campaign once so the side quest generator can avoid the battlefields."""
    for f in (ashlands_war, syndicate_purge, manhunt, fleet_war, forge_siege, edge_race, law_war, engine_siege, final_war, crackdown, fugitive_war, night_of_knives):
        f()
