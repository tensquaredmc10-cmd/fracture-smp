"""Generates the side quests of Untraceable SMP (quests.json). Run via tools/build_story.py."""
import math
import random

R = random.Random(20261202)

# Region centres relative to spawn (must match world/Regions.java)
REGIONS = {
    "crossroads": (0, 0), "hamlets": (0, 0), "ironvale": (320, -260), "sunreach": (-220, 300), "ashlands": (300, 0),
    "undervault": (0, -300), "fleet_haven": (-380, -70), "forge": (0, 360), "edge": (900, 0), "mandate": (-260, -260),
    "engine_waste": (300, 300),
}
REGION_ARC = {"crossroads": 1, "hamlets": 1, "ironvale": 3, "sunreach": 3, "ashlands": 3, "undervault": 4, "fleet_haven": 7,
              "forge": 8, "edge": 9, "mandate": 11, "engine_waste": 12}

from story_chapters import CHAPTER_SPOTS, apply as _apply_unused  # noqa

# Places the wilderness generator must stay away from: (x, z, radius)
AVOID = [(0, 0, 175), (300, 0, 125), (320, -260, 95), (-220, 300, 95), (0, -300, 70), (-380, -70, 75), (-360, 0, 30),
         (0, 360, 45), (0, 440, 60), (60, 380, 12), (-50, 405, 12), (85, 430, 12), (900, 0, 100), (-260, -260, 85),
         (300, 300, 100), (-160, 160, 25), (-100, 120, 12), (-150, 90, 20),
         (150, -150, 30), (-150, -120, 30), (-140, 160, 30), (160, 150, 30), (600, 30, 30), (-30, 210, 30), (200, -360, 30), (-300, 140, 30),
         (115, -60, 12), (-120, -70, 14), (-58, 50, 10)]

GIVERS = {
    "captain_aldric": {"name": "Captain Aldric", "skin": "steve", "color": "blue", "region": "crossroads", "at": [4, 30],
                       "greeting": "Covenant Watch. Every bandit in the hills has a price on their head."},
    "mira": {"name": "Mira the Merchant", "skin": "alex", "color": "yellow", "region": "crossroads", "at": [-30, 5],
             "greeting": "Buying, selling, and paying well for anyone who can fill an order."},
    "vex": {"name": "Arena Master Vex", "skin": "efe", "color": "red", "region": "crossroads", "at": [52, 73],
            "greeting": "Thirty ranks. Thirty duelists. Only one name at the top of my board."},
    "old_tomas": {"name": "Old Tomas", "skin": "noor", "color": "gray", "region": "crossroads", "at": [34, -5],
                  "greeting": "I've lived through three resets. The ruins remember what the people forget."},
    "pell": {"name": "Courier Pell", "skin": "kai", "color": "aqua", "region": "crossroads", "at": [-4, -30],
             "greeting": "Letters, parcels, secrets. If it fits in a satchel, I need someone to run it."},
    "brann": {"name": "Quartermaster Brann", "skin": "makena", "color": "dark_red", "region": "ironvale", "at": [12, 2],
              "greeting": "Ironvale eats steel. Bring me metal and I'll pay in steel."},
    "kora": {"name": "Sergeant Kora", "skin": "ari", "color": "red", "region": "ironvale", "at": [-12, 2],
             "greeting": "Ironvale respects strength. Prove yours."},
    "lin": {"name": "Treasurer Lin", "skin": "sunny", "color": "gold", "region": "sunreach", "at": [8, 6],
            "greeting": "Sunreach runs on gold and good contracts."},
    "odette": {"name": "Spymaster Odette", "skin": "zuri", "color": "light_purple", "region": "sunreach", "at": [-8, 6],
               "greeting": "The Queen has many friends. I make sure they stay friends."},
    "grell": {"name": "Bosun Grell", "skin": "steve", "color": "dark_aqua", "region": "fleet_haven", "at": [6, 0],
              "greeting": "Har. A landlubber with a sword. The Fleet's got work."},
    "nim": {"name": "Cartographer Nim", "skin": "alex", "color": "aqua", "region": "fleet_haven", "at": [-6, 0],
            "greeting": "Half this world isn't on any map. Want to fix that?"},
    "hale": {"name": "Deputy Hale", "skin": "noor", "color": "white", "region": "mandate", "at": [24, 3],
             "greeting": "The Mandate keeps the peace. Help me keep it."},
    "ottar": {"name": "Smith Ottar", "skin": "makena", "color": "gold", "region": "forge", "at": [3, -40],
              "greeting": "The volcano gives heat. You give me materials. I give you edges."},
    "edda": {"name": "Farmer Edda", "skin": "sunny", "color": "green", "region": "hamlets", "at": [153, -146],
             "greeting": "Out here, nobody protects the hamlets but us. And now you."},
    "sable": {"name": "Wanderer Sable", "skin": "ari", "color": "dark_purple", "region": "edge", "at": [-36, 26],
              "greeting": "At the Edge, the world stops making sense. So do the fights."},
}

FIRST = ["Bram", "Corin", "Dessa", "Elko", "Fenn", "Garra", "Hask", "Isolde", "Jarek", "Kessa", "Lorn", "Mott", "Nadia", "Orik",
         "Pim", "Quenna", "Rusk", "Sela", "Toma", "Ulric", "Vesna", "Wade", "Xera", "Yorrin", "Zeke", "Ansa", "Barro", "Cinder",
         "Dov", "Ember", "Flint", "Gale", "Hollis", "Ivo", "Jun", "Kade", "Lira", "Marek", "Nox", "Odo", "Pike", "Rhea", "Soren",
         "Tarn", "Una", "Vale", "Wren", "Yara", "Zorn", "Ash", "Briar", "Crow", "Drake", "Echo", "Fable", "Grim", "Hex", "Ink"]
EPITHET = ["the Butcher", "Two-Totems", "the Quiet", "Pearlhand", "the Wolf", "Ironjaw", "the Snake", "Redaxe", "the Ghost",
           "Blackbow", "the Grinder", "Stonefist", "the Liar", "Crookblade", "the Hound", "Ashmouth", "the Gambler", "Coldiron",
           "the Viper", "Halfmace", "the Mole", "Brightspear", "the Rat", "Longshot", "the Smiler", "Kneecapper", "the Baron",
           "Gravedust", "the Tide", "Thornback", "the Vulture", "Sparkfuse", "the Crow", "Flatnose", "the Saint", "Shieldbreaker"]
KITS = ["sword", "sword_shield", "axe_shield", "mace", "crossbow", "potion", "pearl", "trident", "tnt", "assassin"]


def direction(x, z):
    dirs = ["east", "south-east", "south", "south-west", "west", "north-west", "north", "north-east"]
    a = (math.degrees(math.atan2(z, x)) + 360 + 22.5) % 360
    return dirs[int(a // 45)]


def wild_spot(near=(0, 0), dmin=150, dmax=500):
    if not getattr(wild_spot, "init", False):
        import story_chapters
        story_chapters.arc1_post(); story_chapters.arc2_post(); story_chapters.arc5_post(); story_chapters.arc6_mid()
        story_chapters.arc6_post(); story_chapters.arc7_pre(); story_chapters.arc12_pre()
        import war_campaigns
        war_campaigns.all_spots()
        AVOID.extend((x, z, 30) for x, z in story_chapters.CHAPTER_SPOTS)
        wild_spot.init = True
    for _ in range(500):
        a = R.random() * math.tau
        d = dmin + R.random() * (dmax - dmin)
        x, z = int(near[0] + math.cos(a) * d), int(near[1] + math.sin(a) * d)
        if all((x - ax) ** 2 + (z - az) ** 2 > ar * ar for ax, az, ar in AVOID):
            AVOID.append((x, z, 18))
            return x, z
    raise RuntimeError("no free spot")


def where(x, z):
    return f"{int(math.hypot(x, z))} blocks {direction(x, z)} of the Crossroads"


def obj_reach(x, z, hint, structure=None, items=None, radius=8, done=None):
    o = {"type": "reach", "region": "crossroads", "at": [x, z], "hint": hint, "radius": radius}
    if structure: o["structure"] = structure
    if items: o["items"] = items
    if done: o["done"] = done
    return o


def obj_fight(x, z, hint, enemies, intro="", region="crossroads"):
    return {"type": "fight", "region": region, "at": [x, z], "hint": hint, "enemies": enemies, "intro": intro}


def obj_talk(giver, hint):
    g = GIVERS[giver]
    return {"type": "talk", "giver": giver, "region": g["region"], "at": g["at"], "hint": hint}


def obj_collect(item, count, hint):
    return {"type": "collect", "item": item, "count": count, "hint": hint, "take": True}


def obj_loot(x, z, hint, structure, items):
    return {"type": "loot", "region": "crossroads", "at": [x, z], "hint": hint, "structure": structure, "items": items}


def enemy(char, tier, kit, count=1, name=None, yields=False):
    e = {"char": char, "tier": tier, "kit": kit, "count": count, "yield": yields}
    if name: e["name"] = name
    return e


def reward_text(rew):
    parts = []
    for r in rew:
        if r.startswith("give:"):
            spec = r[5:]
            n = spec.split("*")[1] if "*" in spec else "1"
            parts.append(f"{n} {spec.split('*')[0].split(':')[1].replace('_', ' ')}")
        elif r.startswith("trust:"):
            parts.append(f"{r.split(':')[1].title()}'s trust")
        elif r.startswith("renown"):
            parts.append("renown")
    return ", ".join(parts)


QUESTS = []


LOOT_R = random.Random(777)


def bonus_loot(difficulty):
    """Normal loot on top of every quest's reward: iron first (the weekly tax), food, and better things for hard quests."""
    d = max(1, min(5, difficulty))
    out = [f"give:minecraft:iron_ingot*{3 + 3 * d}", f"give:minecraft:cooked_beef*{4 + 2 * d}"]
    if d >= 2: out.append(f"give:minecraft:gold_ingot*{2 * d}")
    if d >= 2 and LOOT_R.random() < 0.5: out.append(f"give:minecraft:arrow*{8 * d}")
    if d >= 3: out.append("give:minecraft:golden_apple*1")
    if d >= 4: out.append(f"give:minecraft:diamond*{d - 2}")
    return out


def add(qid, giver, title, text, objectives, reward, min_arc=1, difficulty=1, after=None, cond=None):
    reward = list(reward) + [r for r in bonus_loot(difficulty) if r.split("*")[0] not in " ".join(reward)]
    q = {"id": qid, "giver": giver, "title": title, "text": text, "objectives": objectives, "reward": reward,
         "rewardText": reward_text(reward), "minArc": max(min_arc, REGION_ARC[GIVERS[giver]["region"]]), "difficulty": difficulty}
    if after: q["after"] = after
    if cond: q["if"] = cond
    QUESTS.append(q)


# ------------------------------------------------------------------ 1. the Arena Ladder (30 ranked duels)
used = set()
for rank in range(1, 31):
    while True:
        nm = f"{R.choice(FIRST)} {R.choice(EPITHET)}"
        if nm not in used:
            used.add(nm)
            break
    tier = "grunt" if rank <= 3 else "elite" if rank <= 20 else "champion"
    kit = KITS[(rank * 7) % len(KITS)] if rank > 1 else "sword"
    if kit in ("tnt",):
        kit = "axe_shield"
    min_arc = 1 if rank <= 10 else 4 if rank <= 20 else 8
    rew = [f"give:minecraft:emerald*{4 + rank * 2}", "renown:+2"]
    if rank % 5 == 0:
        rew += {5: ["give:minecraft:golden_apple*4"], 10: ["give:minecraft:diamond_sword", "give:minecraft:totem_of_undying"],
                15: ["give:minecraft:diamond*8", "give:minecraft:ender_pearl*16"], 20: ["give:minecraft:netherite_upgrade_smithing_template", "give:minecraft:netherite_ingot"],
                25: ["give:minecraft:totem_of_undying*2", "give:minecraft:mace"], 30: ["give:minecraft:netherite_ingot*3", "give:minecraft:enchanted_golden_apple*2", "give:minecraft:totem_of_undying*3"]}[rank]
    extra = [enemy("duelist", tier, kit, name=f"Rank {rank}: {nm}", yields=True)]
    if rank in (12, 24):
        extra.append(enemy("duelist", tier, "crossbow", name=f"{nm}'s second", yields=True))
    add(f"ladder_{rank:02d}", "vex", f"Arena Ladder: Rank {rank}",
        [f"Rank {rank}. Your opponent: {nm}.",
         "They fight with a " + kit.replace("_", " and ") + " kit." if kit != "sword" else "A classic swordfighter.",
         "Duels end when one side yields. Nobody dies in my arena. Usually."],
        [obj_fight(52, 46, f"Duel {nm} in the colosseum", extra, intro=f"The crowd roars. {nm} steps onto the sand.")],
        rew, min_arc=min_arc, difficulty=1 + rank // 7, after=f"ladder_{rank - 1:02d}" if rank > 1 else None)

# ------------------------------------------------------------------ 2. bounties
BOUNTY_GIVERS = [("captain_aldric", 15, (0, 0), "covenant_bandit"), ("kora", 10, (320, -260), "raider"),
                 ("hale", 10, (-260, -260), "outlaw"), ("grell", 8, (-380, -70), "fleet")]
BOUNTY_TEXT = [
    "{n} has been robbing travellers on the road {d}. Their camp is {w}.",
    "Three farms burned this week. Every trail leads to {n}'s camp, {w}.",
    "{n} killed a courier for one pouch of emeralds. End it. The camp is {w}.",
    "The hamlets are paying double for {n}. Last seen {w}.",
    "{n} is selling stolen totems out of a camp {w}. Bring back the stash.",
]
for giver, count, centre, char in BOUNTY_GIVERS:
    for i in range(count):
        nm = f"{R.choice(FIRST)} {R.choice(EPITHET)}"
        x, z = wild_spot(centre, 120, 420)
        diff = 1 + i * 4 // count
        min_arc = max(REGION_ARC[GIVERS[giver]['region']], 1 + i * 11 // count)
        leader_tier = "elite" if diff < 4 else "champion"
        crew = enemy(char, "grunt" if diff < 2 else "elite", R.choice(KITS[:7]), count=1 + diff // 2)
        leader = enemy(char, leader_tier, R.choice(KITS), name=nm)
        text = R.choice(BOUNTY_TEXT).format(n=nm, d=direction(x, z), w=where(x, z))
        rew = [f"give:minecraft:emerald*{10 + diff * 8}", "renown:+3"]
        rew.append(R.choice(["give:minecraft:golden_apple*2", "give:minecraft:ender_pearl*8", "give:minecraft:diamond*2",
                             "give:minecraft:totem_of_undying", "give:minecraft:experience_bottle*16", "give:minecraft:wind_charge*16"]))
        add(f"bounty_{giver}_{i:02d}", giver, f"Wanted: {nm}", [text, "Dead or yielded. Either way, I pay."],
            [obj_reach(x, z, f"Find {nm}'s camp", structure="camp", radius=20),
             obj_fight(x, z, f"Defeat {nm} and the crew", [leader, crew], intro=f"{nm}: You picked the wrong camp."),
             obj_talk(giver, f"Report to {GIVERS[giver]['name']}")],
            rew, min_arc=min_arc, difficulty=diff)

# ------------------------------------------------------------------ 3. couriers
COURIER_FROM = [("pell", 15), ("lin", 8), ("nim", 7)]
PARCELS = ["a sealed letter", "a crate of maps", "a bag of seeds", "a locked strongbox", "a love letter", "a contract with three wax seals",
           "a jar of something that ticks", "a stack of wanted posters", "a sword in a velvet case", "the payroll"]
for giver, count in COURIER_FROM:
    for i in range(count):
        dest = R.choice([g for g in GIVERS if g != giver and g not in ("vex",)])
        parcel = R.choice(PARCELS)
        objs = []
        diff = 1
        if i % 3 == 2:
            mx, mz = wild_spot((0, 0), 160, 380)
            objs.append(obj_fight(mx, mz, "Someone is waiting on the road", [enemy("raider", "elite", R.choice(KITS[:7]), count=2)],
                                  intro="Raiders: Drop the parcel and walk away."))
            diff = 2
        objs.append(obj_talk(dest, f"Deliver {parcel} to {GIVERS[dest]['name']}"))
        min_arc = max(REGION_ARC[GIVERS[dest]['region']], REGION_ARC[GIVERS[giver]['region']])
        add(f"courier_{giver}_{i:02d}", giver, f"Delivery: {parcel.capitalize()}",
            [f"Take {parcel} to {GIVERS[dest]['name']} in {GIVERS[dest]['region'].replace('_', ' ').title()}.",
             "Don't open it. Don't lose it." if i % 2 == 0 else "Fast is good. Alive is better."],
            objs, [f"give:minecraft:emerald*{8 + diff * 6}", "renown:+1"], min_arc=min_arc, difficulty=diff)

# ------------------------------------------------------------------ 4. gathering orders
ORDERS = {
    "mira": [("minecraft:wheat", 32), ("minecraft:leather", 16), ("minecraft:white_wool", 24), ("minecraft:sugar_cane", 32),
             ("minecraft:pumpkin", 12), ("minecraft:book", 6), ("minecraft:honey_bottle", 4), ("minecraft:string", 24),
             ("minecraft:cocoa_beans", 16), ("minecraft:sweet_berries", 24), ("minecraft:feather", 24), ("minecraft:ink_sac", 12)],
    "brann": [("minecraft:iron_ingot", 24), ("minecraft:coal", 48), ("minecraft:gold_ingot", 16), ("minecraft:diamond", 4),
              ("minecraft:obsidian", 10), ("minecraft:blaze_rod", 6), ("minecraft:iron_block", 4), ("minecraft:lapis_lazuli", 24),
              ("minecraft:shield", 3), ("minecraft:crossbow", 2)],
    "ottar": [("minecraft:copper_ingot", 32), ("minecraft:redstone", 32), ("minecraft:quartz", 24), ("minecraft:magma_cream", 6),
              ("minecraft:netherite_scrap", 2), ("minecraft:amethyst_shard", 12), ("minecraft:breeze_rod", 4), ("minecraft:heavy_core", 1),
              ("minecraft:ghast_tear", 2), ("minecraft:prismarine_shard", 16)],
    "edda": [("minecraft:carrot", 32), ("minecraft:potato", 32), ("minecraft:beef", 16), ("minecraft:egg", 16), ("minecraft:oak_sapling", 12),
             ("minecraft:bone_meal", 32), ("minecraft:hay_block", 8), ("minecraft:apple", 12), ("minecraft:bread", 24), ("minecraft:cod", 16)],
    "lin": [("minecraft:gold_block", 4), ("minecraft:glass", 32), ("minecraft:yellow_dye", 16), ("minecraft:emerald", 12),
            ("minecraft:glow_ink_sac", 6), ("minecraft:spyglass", 1)],
}
ORDER_TEXT = ["I need {n} {i}. Don't ask what for.", "An order came in: {n} {i}. You look like someone who can find {i}.",
              "Bring me {n} {i} and you'll leave richer than you came.", "Winter is coming. I need {n} {i} before it does."]
ORDER_REWARD = {
    "mira": ["give:minecraft:emerald*12", "give:minecraft:golden_carrot*16"],
    "brann": ["give:minecraft:emerald*16", "give:minecraft:diamond*2"],
    "ottar": ["give:minecraft:emerald*18", "give:minecraft:experience_bottle*24"],
    "edda": ["give:minecraft:emerald*8", "give:minecraft:golden_apple*2"],
    "lin": ["give:minecraft:emerald*24", "give:minecraft:ender_pearl*8"],
}
for giver, orders in ORDERS.items():
    for i, (item, n) in enumerate(orders):
        nice = item.split(":")[1].replace("_", " ")
        add(f"order_{giver}_{i:02d}", giver, f"Order: {n} {nice}", [R.choice(ORDER_TEXT).format(n=n, i=nice)],
            [obj_collect(item, n, f"Bring {n} {nice} to {GIVERS[giver]['name']}")],
            ORDER_REWARD[giver] + (["trust:draxis:+2"] if giver == "brann" else ["trust:sola:+2"] if giver == "lin" else []),
            min_arc=1 + i // 3, difficulty=1 + i // 4)

# ------------------------------------------------------------------ 5. exploration
LANDMARKS = ["the Weeping Shrine", "the Sunken Altar", "the Broken Watchtower", "the Old Signal Fire", "the Moonstone Ring",
             "the Hermit's Tower", "the Drowned Chapel", "the Lantern Circle", "the Mossy Obelisk", "the Pilgrim's Rest",
             "the Black Pillars", "the Fallen Gate", "the Singing Stones", "the Crooked Spire", "the Silent Well",
             "the Reset Marker", "the Hollow Oak", "the Bone Shrine", "the Glass Garden", "the First Wall", "the Iron Saint",
             "the Last Campfire", "the Watcher's Seat", "the Split Stone", "the Ember Ring", "the Low Tower", "the Ash Altar",
             "the Starfall Crater", "the Twin Spires", "the Quiet Grove", "the Rusted Bell", "the Pale Steps", "the Old Border Post",
             "the Cartographer's Grave", "the Edge Beacon"]
EXPLORERS = [("old_tomas", 15, (0, 0), 200, 650), ("nim", 12, (-380, -70), 150, 500), ("sable", 8, (900, 0), 120, 300)]
li = 0
for giver, count, centre, dmin, dmax in EXPLORERS:
    for i in range(count):
        name = LANDMARKS[li % len(LANDMARKS)]
        li += 1
        x, z = wild_spot(centre, dmin, dmax)
        structure = ["shrine", "tower", "ruin"][i % 3]
        loot = [R.choice(["minecraft:experience_bottle*12", "minecraft:diamond*2", "minecraft:golden_apple*2", "minecraft:ender_pearl*6",
                          "minecraft:name_tag", "minecraft:saddle", "minecraft:music_disc_otherside", "minecraft:trident",
                          "minecraft:enchanted_golden_apple", "minecraft:totem_of_undying"])]
        objs = [obj_reach(x, z, f"Find {name}", structure=structure, radius=12, done=f"You found {name}."),
                {"type": "loot", "region": "crossroads", "at": [x, z], "hint": f"Search {name}", "items": loot}]
        if giver == "sable" or i % 4 == 3:
            objs.append(obj_fight(x, z, "Something guards this place", [enemy("raider", "elite" if giver != "sable" else "champion", R.choice(KITS))],
                                  intro="You are not the first to come looking."))
        objs.append(obj_talk(giver, f"Tell {GIVERS[giver]['name']} what you found"))
        add(f"explore_{giver}_{i:02d}", giver, f"Explore: {name}",
            [f"There's a place called {name}, {where(x, z)}.", "Find it, see what's left there, and come back."],
            objs, [f"give:minecraft:emerald*{12 + i}", "renown:+2", "give:minecraft:map"], min_arc=1 + i // 2, difficulty=1 + i // 4)

# ------------------------------------------------------------------ 6. relics: Echoes of the Resets
for i in range(20):
    x, z = wild_spot((0, 0), 300, 800)
    reset = 1 + i % 4
    item = ["minecraft:recovery_compass", "minecraft:echo_shard*4", "minecraft:heart_of_the_sea", "minecraft:nether_star",
            "minecraft:dragon_breath*3", "minecraft:skull_banner_pattern", "minecraft:goat_horn", "minecraft:disc_fragment_5*3"][i % 8]
    add(f"relic_{i:02d}", "old_tomas", f"Echo of Reset #{reset}: Relic {i + 1}",
        [f"Before Reset #{reset}, someone buried something precious {where(x, z)}.", "Find it. I want to know who we were."],
        [obj_reach(x, z, f"Find the Reset #{reset} ruin", structure="ruin", radius=14),
         {"type": "loot", "region": "crossroads", "at": [x, z], "hint": "Dig through the ruin's chest", "items": [item, "minecraft:emerald*10"]},
         obj_talk("old_tomas", "Bring the relic's story back to Old Tomas")],
        ["give:minecraft:emerald*20", "renown:+3", "give:minecraft:experience_bottle*16"], min_arc=1 + i // 2, difficulty=2 + i // 7)

# ------------------------------------------------------------------ 7. faction chains (6 quests each)
CHAINS = {
    "captain_aldric": ("Covenant", "orrin", "alive:orrin || !flag:covenant_member", [
        ("The Watch Needs You", "Recruit-level work: clear the rats out of the north road.", "fight"),
        ("Tax Season", "The tax wagons keep vanishing. Escort... well, find where they went.", "reach"),
        ("The Deserter", "A Covenant guard ran off with the armoury key. Bring him back.", "fight"),
        ("Supplies for the Walls", "The wall needs stone. Lots of it.", "collect:minecraft:stone_bricks:64"),
        ("The Night Patrol", "Something hunts the farms after dark. Find it.", "fight"),
        ("Captain's Honour", "Duel me. If you win, the Watch is yours to command.", "duel")]),
    "kora": ("Ironvale", "draxis", "alive:draxis || flag:side_ironvale", [
        ("Blood on the Sand", "Spar with three Ironvale recruits. Don't hold back.", "duel3"),
        ("Iron for the Riders", "The riders need ingots for new maces.", "collect:minecraft:iron_ingot:32"),
        ("The Sunreach Spy", "A Sunreach spy is mapping our walls from the hills.", "fight"),
        ("The Lost Patrol", "A patrol rode out and never came back. Find what's left.", "reach"),
        ("Wind and Steel", "Bring wind charges for the mace riders.", "collect:minecraft:wind_charge:24"),
        ("The Warlord's Trial", "Draxis's champions want to test you. All of them.", "duel_champion")]),
    "odette": ("Sunreach", "sola", "alive:sola || flag:side_sunreach", [
        ("Whispers in the Bazaar", "A merchant is selling our secrets. Follow him.", "reach"),
        ("Poisoned Gold", "Someone is paying assassins in our gold. Find their camp.", "fight"),
        ("A Gift for the Queen", "The Queen deserves gold. Find some.", "collect:minecraft:gold_ingot:32"),
        ("The Masked Courier", "Intercept a masked courier on the south road.", "fight"),
        ("Glass Eyes", "We need spyglasses to watch the roads.", "collect:minecraft:spyglass:3"),
        ("The Queen's Blade", "Assassins are coming for the Queen tonight. Stop them first.", "fight_hard")]),
    "grell": ("Fleet", "brine", "alive:brine || flag:fleet_joined", [
        ("Swab the Deck", "Every pirate starts somewhere. Bring rope. Lots of rope.", "collect:minecraft:string:32"),
        ("Rival Crew", "Another crew is raiding our coves.", "fight"),
        ("Buried Treasure", "A map, an X, and a shovel. Classic.", "reach"),
        ("Powder Run", "Gunpowder for the ships' cannons.", "collect:minecraft:gunpowder:32"),
        ("Mutiny", "Half a crew wants Brine dead. Settle it.", "fight"),
        ("The Captain's Test", "Brine's first mate wants to see you fight on the water.", "duel_champion")]),
    "hale": ("Mandate", "corr", "alive:corr", [
        ("Wanted Posters", "Nail up posters at the hamlets. Yes, really.", "reach"),
        ("The Smuggler's Road", "Contraband TNT is coming in from the west.", "fight"),
        ("Iron for the Cells", "We need iron bars. Many iron bars.", "collect:minecraft:iron_bars:64"),
        ("The Escaped Prisoner", "A prisoner broke out of the Iron Jail.", "fight"),
        ("Courthouse Records", "Bring writable books for the records.", "collect:minecraft:writable_book:6"),
        ("The Last Outlaw Gang", "The biggest gang left. End it.", "fight_hard")]),
    "edda": ("Hamlets", "ivy", "true", [
        ("Wolves in the Fields", "Raiders keep taking our sheep. Make them stop.", "fight"),
        ("Seeds for Spring", "Our seed store was burned.", "collect:minecraft:wheat_seeds:64"),
        ("The Missing Child", "Little Tam wandered off toward the old ruins.", "reach"),
        ("A Wall of Our Own", "Help us fortify: cobblestone, and lots.", "collect:minecraft:cobblestone:128"),
        ("Night Raid", "They're coming tonight. Stand with us.", "fight"),
        ("The Hamlets' Champion", "The hamlets want to name you their protector. First, one last threat.", "fight_hard")]),
}
for giver, (faction, leader, cond, steps) in CHAINS.items():
    prev = None
    centre = REGIONS[GIVERS[giver]["region"]]
    for i, (title, text, kind) in enumerate(steps):
        x, z = wild_spot(centre, 110, 360)
        diff = 1 + i * 5 // 6
        if kind.startswith("collect:"):
            _, item_ns, item_id, n = kind.split(":")
            objs = [obj_collect(f"{item_ns}:{item_id}", int(n), f"Bring {n} {item_id.replace('_', ' ')}")]
        elif kind == "reach":
            objs = [obj_reach(x, z, f"{title}: search the area", structure="ruin", radius=14),
                    {"type": "loot", "region": "crossroads", "at": [x, z], "hint": "Search what you found", "items": ["minecraft:paper", "minecraft:emerald*6"]},
                    obj_talk(giver, f"Report back to {GIVERS[giver]['name']}")]
        elif kind.startswith("duel"):
            gr, gz = GIVERS[giver]["at"]
            n = 3 if kind == "duel3" else 1
            tier = "champion" if kind == "duel_champion" or i == 5 else "elite"
            objs = [obj_fight(gr + 6, gz + 6, title, [enemy("duelist", tier, R.choice(KITS[:7]), count=n, yields=True)],
                              intro="Steel up. This one is for honour.", region=GIVERS[giver]["region"])]
        else:
            hard = kind == "fight_hard"
            objs = [obj_reach(x, z, f"{title}: find them", structure="camp", radius=20),
                    obj_fight(x, z, title, [enemy("raider", "champion" if hard else "elite", R.choice(KITS), count=1 if not hard else 2),
                                            enemy("raider", "elite", R.choice(KITS[:7]), count=1 + diff // 2)], intro="They saw you coming."),
                    obj_talk(giver, f"Report back to {GIVERS[giver]['name']}")]
        rew = [f"give:minecraft:emerald*{10 + diff * 6}", f"trust:{leader}:+5", "renown:+2"]
        if i == 5:
            rew += ["give:minecraft:totem_of_undying*2", "give:minecraft:enchanted_golden_apple", f"flag:chain_{faction.lower()}_done"]
        qid = f"chain_{faction.lower()}_{i + 1}"
        add(qid, giver, f"{faction} {i + 1}/6: {title}", [text], objs, rew, min_arc=1 + i * 2, difficulty=diff, after=prev, cond=cond)
        prev = qid

# ------------------------------------------------------------------ 8. Edge challenges
for i in range(10):
    x, z = wild_spot((900, 0), 110, 260)
    nm = f"{R.choice(FIRST)} {R.choice(EPITHET)}"
    add(f"edge_{i:02d}", "sable", f"Edge Challenge: {nm}",
        [f"{nm} came to the Edge to become unbeatable. Maybe they did.", f"They wait {direction(x - 900, z)} of my camp."],
        [obj_reach(x, z, f"Find {nm}", structure="shrine", radius=14),
         obj_fight(x, z, f"Defeat {nm}", [enemy("raider", "champion", KITS[i % len(KITS)], count=1 + i // 4, name=nm)], intro=f"{nm}: Finally. A real fight.")],
        [f"give:minecraft:emerald*{40 + i * 6}", "give:minecraft:totem_of_undying", "renown:+4"] + (["give:minecraft:netherite_ingot"] if i % 3 == 2 else []),
        min_arc=9 + i // 4, difficulty=4 + i // 5)


def characters():
    out = {}
    for gid, g in GIVERS.items():
        out[gid] = {"name": g["name"], "skin": g["skin"], "color": g["color"]}
    out["duelist"] = {"name": "Duelist", "skin": "kai", "color": "red", "generic": True}
    out["bandit"] = {"name": "Bandit", "skin": "steve", "color": "gray", "generic": True}
    out["covenant_bandit"] = {"name": "Road Bandit", "skin": "ari", "color": "gray", "generic": True}
    return out


def data():
    givers = {gid: {k: v for k, v in g.items() if k in ("region", "at", "greeting")} for gid, g in GIVERS.items()}
    return {"givers": givers, "quests": QUESTS}
