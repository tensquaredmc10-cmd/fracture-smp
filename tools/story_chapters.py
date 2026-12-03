"""The expanded main story: extra chapters for every arc, and the twists
(Inquisitor Silas the fake Puppeteer; Courier Pell, Mira and Odette as hidden agents)."""
from story_lib import *

CHAPTER_SPOTS = []


def spot(x, z):
    CHAPTER_SPOTS.append((x, z))
    return [x, z]


CHARACTERS = {
    "silas": {"name": "Inquisitor Silas", "skin": "noor", "color": "dark_blue"},
    "bo": {"name": "Farmer Bo", "skin": "steve", "color": "green", "generic": True},
    "guard_wren": {"name": "Guard Wren", "skin": "ari", "color": "blue", "generic": True},
    "smith_dov": {"name": "Smith Dov", "skin": "makena", "color": "gray", "generic": True},
    "widow_ines": {"name": "Widow Ines", "skin": "sunny", "color": "gray", "generic": True},
    "dockhand_rui": {"name": "Dockhand Rui", "skin": "kai", "color": "dark_aqua", "generic": True},
    "scout_yara": {"name": "Scout Yara", "skin": "alex", "color": "aqua", "generic": True},
    "scout_tib": {"name": "Scout Tib", "skin": "efe", "color": "aqua", "generic": True},
    "citizen_a": {"name": "Baker Olm", "skin": "steve", "color": "white", "generic": True},
    "citizen_b": {"name": "Teacher Pia", "skin": "sunny", "color": "white", "generic": True},
    "citizen_c": {"name": "Miner Gus", "skin": "kai", "color": "white", "generic": True},
    "cultist_seer": {"name": "Engine Seer", "skin": "efe", "color": "dark_red", "generic": True},
    "loyalist": {"name": "Covenant Loyalist", "skin": "steve", "color": "blue", "generic": True},
    "puppet_agent": {"name": "Puppet Agent", "skin": "zuri", "color": "dark_purple", "generic": True},
}

E = enemy
A = ally


def waves(place_or_none, region, at_, groups, hint, allies=None):
    """Several fights in a row at the same place (a defence)."""
    out = []
    for i, g in enumerate(groups):
        out.append(msg(f"Wave {i + 1} of {len(groups)}!"))
        out.append(fight(g, place=place_or_none, region=region, at=at_ if not place_or_none else None,
                         allies=allies if i == 0 else None, hint=hint if i == 0 else ""))
    return out


# =========================================================================== ARC 1
def arc1_post():
    camp = spot(230, 70)
    return [
        chapter("Chapter 1.5: Ashes and Questions"),
        clues("Someone burned Kael's base. Ask around before the trail goes cold.", [
            ("bo", (4, 0), ["I farm the slope below Kael's place.", "I saw a man in a grey hood walk up there at dusk. Carried nothing. Left with nothing."]),
            ("guard_wren", (-4, 2), ["Covenant banners in the ashes? We don't burn our own banners.", "Whoever did this WANTED you to blame us."]),
            ("ivy", (0, -4), ["Kael didn't cry when he saw it. Isn't that strange?", "People cry over a lost dog. That was his whole life."]),
        ], place="kael_burned"),
        say("kael", "Forget the base. I can build another. What I can't replace is you, so don't go dying on me."),
        chapter("Chapter 1.6: Iron Skin"),
        dialogue("kael", ["Nobody survives Untraceable in leather.", "Full iron, head to toe. Then we talk about what's next."]),
        gear("iron", "Kael: get full iron armour before the next storm"),
        chapter("Chapter 1.7: The Inquisitor"),
        say("silas", "I am Inquisitor Silas. I hunt the one who signs nothing. The one who lights fuses."),
        npc("silas", place="spawn", offset=[0, 0, 14]),
        reach("Meet Inquisitor Silas by the plaza", place="spawn", offset=[0, 0, 14], radius=5),
        dialogue("silas", ["Every reset, someone pulls strings from the dark. Nobody believes me.",
                           "You saw the banners in the ashes. You know it wasn't the Covenant.",
                           "Help me, and we find the fuse-lighter together."],
                 [choice("I'll help you, Silas.", ["flag:silas_ally", "trust:silas:+15"]),
                  choice("You sound paranoid.", ["trust:silas:-10"])]),
        do("despawn:silas"),
        chapter("Chapter 1.8: Bandits at the Grey Camp"),
        msg("Silas's first lead: bandits who sell secrets, camped east of the city."),
        build("ruin", "grey_camp", region=camp, at=[0, 0, 0], size=5),
        reach("Ride to the Grey Camp east of the Crossroads", place="grey_camp", radius=10),
        fight([E("raider", "grunt", "sword", count=3), E("raider", "elite", "crossbow")], place="grey_camp",
              hint="Grey Camp bandits. One has a crossbow; close the distance."),
        secret("Bandit Strongbox", "ruin", region=camp, at=[10, 0, 8], size=3,
               items=["minecraft:iron_ingot*12", "minecraft:bread*16", "minecraft:shield"]),
        msg("Among the loot: a letter in elegant handwriting. 'The newcomer is promising. Keep watching. -P'"),
        do("flag:found_p_letter"),
        chapter("Chapter 1.9: A Letter from a Friend"),
        say("pell", "Special delivery! No sender, no return address. Don't look at me, I just carry them."),
        msg("The letter reads: 'Welcome to Untraceable. You will need friends. Trust Kael. -A friend'"),
        dialogue("ivy", ["A friendly letter on the same day as a threatening one.",
                         "Someone is playing with you. Be careful who you trust."],
                 [choice("I trust Kael.", ["trust:kael:+5"]),
                  choice("I trust nobody yet.", ["renown:+2"])]),
    ]


# =========================================================================== ARC 2
def arc2_post():
    r1, r2, r3 = spot(70, -190), spot(-230, -30), spot(240, -150)
    return [
        chapter("Chapter 2.6: The Pearl Rain"),
        msg("Hexel's stasis relays let killers pearl anywhere in the city. Three relay towers stand outside the walls."),
        if_("flag:joined_hexel && alive:hexel", "c2_protect", "c2_destroy"),
        label("c2_protect"),
        say("hexel", "The Covenant found my relays. Keep them standing or we're finished."),
        build("tower", "relay1", region=r1, size=14, style="sky"),
        reach("Defend relay tower 1 (north)", place="relay1", radius=10),
        *waves("relay1", None, None, [[E("covenant_guard", "elite", "sword_shield", count=2)], [E("covenant_guard", "elite", "axe_shield", count=2)]],
               "Covenant guards want to tear the relay down."),
        build("tower", "relay2", region=r2, size=14, style="sky"),
        reach("Defend relay tower 2 (west)", place="relay2", radius=10),
        fight([E("covenant_guard", "elite", "sword_shield", count=3)], place="relay2", hint="Hold the relay."),
        goto("c2_after_relays"),
        label("c2_destroy"),
        say("silas", "Pearl relays. Every assassination this month went through them. Burn them.", ),
        build("tower", "relay1", region=r1, size=14, style="sky"),
        reach("Destroy relay tower 1 (north)", place="relay1", radius=10),
        fight([E("puppet_agent", "elite", "pearl", count=2)], place="relay1", hint="The relay keepers pearl around. Chase them down."),
        build("tower", "relay2", region=r2, size=14, style="sky"),
        reach("Destroy relay tower 2 (west)", place="relay2", radius=10),
        fight([E("puppet_agent", "elite", "pearl", count=2)], place="relay2", hint="More keepers."),
        build("tower", "relay3", region=r3, size=14, style="sky"),
        reach("Destroy relay tower 3 (north-east)", place="relay3", radius=10),
        fight([E("puppet_agent", "champion", "pearl")], place="relay3", hint="The head keeper. Pressure his pearls."),
        msg("The keepers didn't work for Hexel. They wore a purple thread on their sleeves: the Puppeteer's men."),
        do("flag:saw_purple_thread"),
        label("c2_after_relays"),
        chapter("Chapter 2.7: The Infirmary"),
        dialogue("ivy", ["The infirmary is full. Covenant crackdown, bandit raids, pearl murders.",
                         "I need golden carrots for the wounded. Sixteen of them. Please."]),
        collect("Bring Ivy 16 golden carrots for the wounded", "minecraft:golden_carrot", 16, take=True),
        do("trust:ivy:+15", "renown:+5", "give:minecraft:golden_apple*3"),
        say("ivy", "You saved people today. Not with a sword. Remember that it counts."),
        chapter("Chapter 2.8: The Inquisition"),
        clues("Silas is interrogating suspects in the plaza. Listen to them yourself.", [
            ("garrick", (5, 0), ["I took Syndicate money, fine. But I never killed anyone.", "The killers wore purple thread. Ask Silas why he doesn't care about THAT."], "alive:garrick"),
            ("smith_dov", (-5, 0), ["Someone ordered a hundred ender pearls through me. Paid in clean Covenant gold.", "The order was signed with a single letter. P."]),
            ("widow_ines", (0, 5), ["My husband was an officer. Before he died he said 'the friend is not a friend.'", "I don't know what it means."]),
        ], place="spawn", offset=[0, 0, 14]),
        dialogue("silas", ["P. Always P. Someone close to the Covenant, close to you.",
                           "I'll find them. I always do."],
                 [choice("I'll find them first.", ["trust:silas:-5", "renown:+3"]),
                  choice("Let's find them together.", ["trust:silas:+10"])]),
        chapter("Chapter 2.9: Kael's Funeral"),
        build("ruin", "grave", at=[115, 0, -60], size=3),
        reach("Kael's funeral, outside the east wall", place="grave", radius=8),
        npc("ivy", place="grave", offset=[2, 0, 0]),
        dialogue("ivy", ["There's no body. Just his burned sword.", "Say something. You knew him best."],
                 [choice("'He was the first person here who was kind to me.'", ["trust:ivy:+10", "flag:eulogy_kind"]),
                  choice("'Whoever did this will pay.'", ["fear:+5", "flag:eulogy_vengeance"]),
                  choice("Say nothing.", ["flag:eulogy_silent"])]),
        do("despawn:ivy"),
        msg("Walking away, you notice footprints near the grave. Fresh. Someone was watching the funeral."),
    ]


# =========================================================================== ARC 3
def arc3_post():
    return [
        chapter("Chapter 3.8: Spoils of War"),
        dialogue("ivy", ["The war is over, but the city is starving.", "Bring food for the refugees: 32 bread."]),
        collect("Bring 32 bread to the refugees in the plaza", "minecraft:bread", 32, take=True),
        do("renown:+5", "trust:ivy:+5"),
        chapter("Chapter 3.9: The Envoy"),
        if_("flag:side_sunreach", "c3_sunreach", "c3_ironvale"),
        label("c3_ironvale"),
        reach("Travel to Ironvale, the fortress city to the north-east", region=[320, -260], at=[0, 0, 22], radius=10),
        dialogue("draxis", ["Welcome to Ironvale. Every stone here was carried by a fighter.",
                            "You want our respect? Spar with my riders."], if_="alive:draxis"),
        fight([E("ironvale", "elite", "mace", count=2, yields=True)], region=[320, -260], at=[0, 0, 26],
              hint="Friendly spar with Ironvale riders (they yield)."),
        do("trust:draxis:+10", "renown:+5"),
        goto("c3_after_envoy"),
        label("c3_sunreach"),
        reach("Travel to Sunreach, the trade city to the south-west", region=[-220, 300], at=[0, 0, 10], radius=10),
        dialogue("sola", ["Sunreach welcomes its friends with gold.", "And tests them with contracts. Escort my treasure wagon home."], if_="alive:sola"),
        fight([E("raider", "elite", "crossbow", count=2), E("raider", "elite", "sword_shield", count=2)], region=[-220, 300], at=[0, 0, 40],
              hint="Bandits ambush the treasure wagon outside the gate."),
        do("trust:sola:+10", "give:minecraft:gold_ingot*16"),
        label("c3_after_envoy"),
        chapter("Chapter 3.10: The Arms Race"),
        dialogue("draxis", ["Iron is for recruits. Every champion on this server wears diamond.",
                            "Get some, or don't show up to the next war."], if_="alive:draxis"),
        gear("diamond", "Arms race: wear at least 2 pieces of diamond armour", pieces=2),
        chapter("Chapter 3.11: Mira's Gold"),
        say("mira", "War is good for business. I'll buy anything you looted. No questions."),
        msg("Mira pays you in gold coins stamped with a tiny skull. Not Covenant. Not Sunreach. Not Ironvale."),
        do("flag:mira_skull_coin", "give:minecraft:gold_nugget*9"),
        chapter("Chapter 3.12: The Border Riots"),
        server("Riots in the Crossroads! Covenant loyalists refuse to accept the treaty."),
        reach("Return to the Crossroads plaza", place="spawn", radius=12),
        *waves("spawn", None, None, [[E("loyalist", "grunt", "sword", count=4)], [E("loyalist", "elite", "sword_shield", count=3)],
                                     [E("loyalist", "elite", "axe_shield", count=2), E("loyalist", "elite", "crossbow")]],
               "Loyalist rioters. Protect the plaza.", allies=[A("guard_wren", "elite", "sword_shield")]),
        dialogue("silas", ["Loyalists armed with brand new diamond swords. Who pays for that?",
                           "Someone wants this city to burn, slowly."]),
    ]


# =========================================================================== ARC 4
def arc4_pre():
    return [
        chapter("Chapter 4.1: Follow the Gold"),
        msg("The skull-stamped coin from Mira. Syndicate gold. Someone in the city launders it."),
        clues("Ask the merchants about skull-stamped gold.", [
            ("citizen_a", (6, 0), ["Skull coins? Only one trader takes them at full value.", "Mira. Every night after closing she goes down to her cellar."]),
            ("smith_dov", (-6, 0), ["I melted some for a client. Real gold, Syndicate mint.", "The client's courier? Pell. Always Pell."]),
            ("widow_ines", (0, 6), ["Mira paid off my husband's debts. With skull coins.", "Two days later he was dead."]),
        ], region=[0, 0], at=[-50, 0, 20]),
        build("vault", "mira_cellar", at=[-58, -12, 50]),
        reach("Sneak into Mira's cellar under the market", place="mira_cellar", radius=8, height=4),
        fight([E("syndicate", "elite", "assassin", count=2)], place="mira_cellar", hint="Mira's cellar has guards."),
        npc("mira", place="mira_cellar", offset=[2, 0, 0]),
        dialogue("mira", ["Fine. I'm the Syndicate's banker. Somebody has to count the money.",
                          "But I'm not the one who orders the killings. That's Nobody.",
                          "So. What now, hero?"],
                 [choice("Arrest her.", ["flag:mira_arrested", "renown:+10", "removegiver:mira", "despawn:mira"]),
                  choice("You work for me now.", ["flag:mira_owned", "crown:+10", "despawn:mira", "give:minecraft:emerald*32"]),
                  choice("Walk away. I need her quiet.", ["flag:mira_ignored", "despawn:mira"])]),
        chapter("Chapter 4.2: Silas's Accusation"),
        say("silas", "The Syndicate! Of course. Their leader is the Puppeteer. Find Nobody and you find P."),
        dialogue("you", ["Silas is certain. Too certain?"],
                 [choice("Silas is right.", ["trust:silas:+5"]),
                  choice("Silas is guessing.", ["flag:doubt_silas"])]),
    ]


def arc4_post():
    return [
        chapter("Chapter 4.8: The Lower Tunnels"),
        msg("Mara said the Syndicate has more rooms below. Old Reset #4 halls."),
        reach("Go back down into the Undervault's main chamber", place="undervault", radius=10, height=6),
        fight([E("syndicate", "elite", "assassin", count=3)], place="undervault", hint="Syndicate holdouts crawl out of the side tunnels."),
        reach("Go down to Nobody's old hall", place="dark_hall", radius=8, height=6),
        fight([E("syndicate", "champion", "assassin")], place="dark_hall", hint="A Syndicate captain who refused to surrender."),
        msg("On the captain's body: a purple thread, and a list of names. Yours is at the top. Then Ivy. Then Kael, crossed out long ago."),
        do("flag:saw_list"),
        chapter("Chapter 4.9: Shadows at the Hamlet"),
        server("Invisible attackers are hitting a hamlet north-east of the Crossroads."),
        reach("Defend the north-east hamlet", region=[150, -150], radius=12),
        *waves(None, [150, -150], [0, 0, 0], [[E("syndicate", "elite", "assassin", count=3)], [E("syndicate", "elite", "potion", count=2), E("syndicate", "champion", "assassin")]],
               "Shadows in the fields. Splash potions reveal them.", allies=[A("bo", "grunt", "sword")]),
        do("renown:+8"),
        chapter("Chapter 4.10: The Price of Silence"),
        dialogue("mara", ["The list? It isn't mine. The Syndicate takes orders from someone else.",
                          "Someone who never shows their face. We just call them the Friend."], if_="alive:mara"),
        dialogue("you", ["'The friend is not a friend.' The widow said that.", "Who in this city calls themselves your friend?"]),
    ]


# =========================================================================== ARC 5
def arc5_pre():
    return [
        chapter("Chapter 5.1: Preparing the Summit"),
        dialogue("ivy", ["The leaders meet in a week. The plaza is a ruin.", "Help rebuild: stone bricks and lanterns."]),
        collect("Bring 64 stone bricks for the summit", "minecraft:stone_bricks", 64, take=True),
        collect("Bring 16 lanterns for the summit", "minecraft:lantern", 16, take=True),
        do("renown:+5"),
        chapter("Chapter 5.2: Silas's Warning"),
        npc("silas", place="spawn", offset=[0, 0, 14]),
        dialogue("silas", ["I intercepted a supply order: three hundred TNT, delivered to a barn near the Crossroads.",
                           "Nobody will listen to me. Will you?"],
                 [choice("Show me the barn.", ["flag:checked_barn"], goto="c5_barn"),
                  choice("You see conspiracies everywhere, Silas.", ["trust:silas:-15"], goto="c5_skip")]),
        label("c5_barn"),
        do("despawn:silas"),
        build("house", "tnt_barn", at=[-120, 0, -70]),
        reach("Search the barn west of the city", place="tnt_barn", radius=8),
        fight([E("puppet_agent", "elite", "tnt", count=2)], place="tnt_barn", hint="The barn is guarded. They throw TNT."),
        msg("The barn is empty. Scorch marks where three hundred TNT used to be. You're too late."),
        goto("c5_after"),
        label("c5_skip"),
        do("despawn:silas"),
        label("c5_after"),
        gear("diamond", "Before the summit: wear full diamond armour", pieces=4),
    ]


def arc5_post():
    safe = spot(-60, 262)
    return [
        chapter("Chapter 5.6: Accused"),
        say("silas", "It was you! The orders bear your name! Seize the traitor!"),
        *waves("summit", None, None, [[E("loyalist", "elite", "sword_shield", count=3)], [E("covenant_guard", "elite", "crossbow", count=2), E("loyalist", "elite", "axe_shield", count=2)]],
               "The city turns on you. Break out."),
        chapter("Chapter 5.7: On the Run"),
        dialogue("ivy", ["Not everyone believes it. I don't.", "There's a safehouse south of the city. Go. I'll find you."], if_="alive:ivy"),
        build("house", "safehouse", region=safe, at=[0, 0, 0]),
        reach("Reach the safehouse far to the south", place="safehouse", radius=8),
        msg("Days pass. Hunters ride past the safehouse twice. Nobody knocks."),
        wait(400),
        chapter("Chapter 5.8: Letters in the Dark"),
        say("pell", "Found you! Don't worry, I'd never tell. I've got a letter for you."),
        msg("The letter: 'I know you didn't do it. Lie low. Wait for my signal. -A friend'"),
        dialogue("you", ["How did Pell know where you were?"],
                 [choice("Ask Pell how he found you.", ["flag:asked_pell"]),
                  choice("Let it go. Pell is harmless.", [])]),
        say("pell", "Me? I just follow the roads. Couriers know everyone's roads.", if_="flag:asked_pell"),
    ]


# =========================================================================== ARC 6 (mid insert: the fake Puppeteer)
def arc6_mid():
    tower = spot(-320, -140)
    return [
        chapter("Chapter 6.5: The Wrong Man"),
        clues("Every hunter carried orders signed 'P'. Ask who hired them.", [
            ("dockhand_rui", (5, 0), ["The hunters were paid at the docks. By a man in a dark blue coat.", "Inquisitor's coat. You know the one."]),
            ("smith_dov", (-5, 0), ["Silas ordered pearls from me. Lots of them. For 'evidence'."]),
            ("citizen_b", (0, 5), ["Silas keeps a tower in the north-west. Nobody's allowed in."]),
        ], region=[0, 0], at=[20, 0, 20]),
        build("tower", "silas_tower", region=tower, size=20, style="law"),
        reach("Storm Silas's tower in the north-west", place="silas_tower", radius=10),
        fight([E("puppet_agent", "elite", "sword_shield", count=2)], place="silas_tower", hint="Silas's guards."),
        reach("Climb Silas's tower", place="silas_tower.top", radius=6, height=4),
        fight([E("silas", "champion", "potion", yields=True)], place="silas_tower.top",
              hint="Inquisitor Silas: splash potions, a sword, and absolute certainty."),
        dialogue("silas", ["Wait! WAIT! I am not the Puppeteer! I've been HUNTING him!",
                           "The blue coat at the docks? Stolen from my closet a month ago.",
                           "Someone framed me exactly the way they framed you. Think!"],
                 [choice("I believe you, Silas.", ["flag:silas_believed", "trust:silas:+30", "spare:silas"]),
                  choice("Liar. End of the line.", ["kill:silas", "flag:silas_dead", "fear:+10"]),
                  choice("Lock him up until I'm sure.", ["flag:silas_jailed", "spare:silas"])]),
        msg("That night, another bounty hunter finds you anyway. The orders are still signed 'P'. Silas was not the one."),
        do("flag:silas_fakeout"),
    ]


def arc6_post():
    c1, c2, c3 = spot(450, -80), spot(-300, 60), spot(100, -480)
    return [
        chapter("Chapter 6.10: Pell's Confession"),
        npc("pell", place="spawn", offset=[0, 0, -10]),
        reach("Find Courier Pell in the Crossroads", place="spawn", offset=[0, 0, -10], radius=6),
        dialogue("pell", ["...He told you, didn't he.",
                          "Kael paid me to read every letter I carried. Every single one. Yours too.",
                          "That's how he always knew. It was me. I'm sorry. I needed the money."],
                 [choice("Get out of Untraceable. Never come back.", ["flag:pell_exiled", "removegiver:pell", "despawn:pell", "renown:+5"]),
                  choice("You'll carry letters for ME now. Every one goes through me first.", ["flag:pell_double", "crown:+10", "despawn:pell"]),
                  choice("Kill him.", ["kill:pell", "removegiver:pell", "fear:+10"])]),
        say("silas", "You believed me when nobody else would. I won't forget it.", if_="flag:silas_believed"),
        chapter("Chapter 6.11: Cutting the Strings"),
        msg("Kael's network still has three cells: hideouts full of agents with purple thread."),
        build("ruin", "cell1", region=c1, size=5),
        reach("Raid Puppet cell 1 (east)", place="cell1", radius=10),
        fight([E("puppet_agent", "elite", "pearl", count=2), E("puppet_agent", "elite", "crossbow")], place="cell1", hint="Puppet agents."),
        build("ruin", "cell2", region=c2, size=5),
        reach("Raid Puppet cell 2 (west)", place="cell2", radius=10),
        fight([E("puppet_agent", "elite", "tnt", count=2), E("puppet_agent", "elite", "sword_shield")], place="cell2", hint="Bomb-makers."),
        build("ruin", "cell3", region=c3, size=5),
        reach("Raid Puppet cell 3 (far north)", place="cell3", radius=10),
        fight([E("puppet_agent", "champion", "pearl")], place="cell3",
              allies=[A("silas", "champion", "potion", if_="flag:silas_believed")], hint="The cell leader."),
        do("renown:+10", "flag:cells_cleared"),
        msg("The strings are cut. For the first time since you joined, nobody is watching you."),
    ]


# =========================================================================== ARC 7
def arc7_pre():
    cove = spot(-500, -150)
    return [
        await_build("fleet_haven"),
        chapter("Chapter 7.1: Into Fleet Haven"),
        reach("Travel to Fleet Haven, the pirate town on stilts in the far west", region=[-380, -70], at=[0, 0, 0], radius=14),
        clues("Learn what you can about Brine before you face him.", [
            ("dockhand_rui", (4, 0), ["Brine never loses on water. On land? Different story."]),
            ("scout_yara", (-4, 0), ["His flagship anchors south of town. Storms follow him like dogs."]),
            ("grell", (0, 4), ["Har. You want Brine? Prove you can fight a sailor first."], "true"),
        ], region=[-380, -70], at=[0, 0, 0]),
        chapter("Chapter 7.2: The Smugglers' Cove"),
        build("ship", "smuggler_ship", region=cove),
        reach("Find the smugglers' cove beyond Fleet Haven", place="smuggler_ship", radius=14),
        fight([E("fleet", "elite", "trident", count=3), E("fleet", "elite", "crossbow")], place="smuggler_ship", hint="Smugglers loading weapons for Brine."),
        secret("Smugglers' Hold", "ruin", region=cove, at=[16, 0, 12], size=3, items=["minecraft:trident", "minecraft:heart_of_the_sea", "minecraft:emerald*24"]),
        chapter("Chapter 7.3: Raid on the West Hamlet"),
        server("Fleet raiders are burning the west hamlet!"),
        reach("Defend the west hamlet", region=[-300, 140], radius=12),
        *waves(None, [-300, 140], [0, 0, 0], [[E("fleet", "elite", "trident", count=3)], [E("fleet", "elite", "sword_shield", count=2), E("fleet", "champion", "trident")]],
               "Fleet raiders storm the hamlet."),
        do("renown:+8"),
        gear("diamond", "Before boarding the flagship: full diamond armour", pieces=4),
    ]


def arc7_post():
    return [
        chapter("Chapter 7.6: Storm Debt"),
        dialogue("brine", ["You beat me in my own storm. The sea owes you a debt.",
                           "Bring me rope and wood; I'll build you a ship of your own."], if_="alive:brine && !flag:fleet_sunk"),
        collect("Bring 32 string for the rigging", "minecraft:string", 32, take=True),
        collect("Bring 64 spruce logs for the hull", "minecraft:spruce_log", 64, take=True),
        do("give:minecraft:oak_boat", "give:minecraft:trident", "renown:+5"),
    ]


# =========================================================================== ARC 8
def arc8_pre():
    return [
        await_build("forge"),
        chapter("Chapter 8.1: Fire and Brimstone"),
        dialogue("tess", ["The railgun core needs heat you can't get on this side of the world.",
                          "Go to the Nether. Bring blaze rods and magma cream."]),
        collect("Bring Tess 8 blaze rods from the Nether", "minecraft:blaze_rod", 8, take=True),
        collect("Bring Tess 6 magma cream", "minecraft:magma_cream", 6, take=True),
        do("trust:tess:+10"),
        chapter("Chapter 8.2: The Crater"),
        reach("Climb to the volcano's crater rim for Tess's heat readings", region=[0, 440], at=[0, 0, 14], radius=10, height=12),
        fight([E("raider", "elite", "potion", count=2), E("raider", "champion", "mace")], region=[0, 440], at=[0, 0, 14],
              hint="Scavengers on the crater rim."),
    ]


def arc8_post():
    return [
        chapter("Chapter 8.6: Riven's Shadow"),
        server("A hooded fighter wearing YOUR armour is attacking the south hamlet."),
        reach("Hurry to the south hamlet", region=[-30, 210], radius=12),
        fight([E("riven", "champion", "copy", yields=True)], region=[-30, 210], at=[0, 0, 0], hint="Riven again. He's learned since last time."),
        do("escape:riven"),
        say("riven", "Every time you win, I learn more. Soon there won't be anything left to learn."),
        chapter("Chapter 8.7: Target Practice"),
        dialogue("tess", ["A railgun is useless if you can't hit anything.", "Raiders are camped in the hills. Use it."]),
        fight([E("raider", "elite", "crossbow", count=3), E("raider", "elite", "sword", count=2)], at="hero", hint="Try the railgun: hold to charge, release to fire."),
    ]


# =========================================================================== ARC 9
def arc9_pre():
    return [
        chapter("Chapter 9.1: Steel from the Underworld"),
        dialogue("mara", ["The Edge is no place for diamond. Bring netherite or bring a coffin."], if_="alive:mara"),
        gear("netherite", "Before the Edge: wear at least 2 pieces of netherite armour", pieces=2),
        chapter("Chapter 9.2: The Long Road East"),
        reach("Follow the east road to the waystation hamlet", region=[600, 30], radius=12),
        *waves(None, [600, 30], [0, 0, 0], [[E("ironvale", "elite", "mace", count=2)], [E("sunreach", "elite", "crossbow", count=3)]],
               "Both empires want the waystation."),
        await_build("edge"),
        chapter("Chapter 9.3: Glitch Storms"),
        clues("The scouts at the Edge camp know where the cannon tower is.", [
            ("scout_yara", (4, 0), ["The tower is right at the rim. The ground stops making sense near it."]),
            ("scout_tib", (-4, 0), ["Pillars grow out of nowhere. Islands float. Don't look down."]),
            ("sable", (0, 4), ["Every empire is coming. You'll have to be faster than all of them."], "true"),
        ], region=[900, 0], at=[-40, 0, 30]),
    ]


def arc9_post():
    return [
        chapter("Chapter 9.6: The Weight of the Cannon"),
        dialogue("ivy", ["You fired it. People lived there. Children lived there.", "I need time away from you."], if_="alive:ivy && flag:fired_cannon_capital",
                 ops=["trust:ivy:-25"]),
        dialogue("ivy", ["You had the power to erase a city, and you didn't.", "That's the bravest thing I've seen on this server."], if_="alive:ivy && !flag:fired_cannon_capital",
                 ops=["trust:ivy:+15"]),
        dialogue("silas", ["Power like that should never belong to one person.", "Not even you. Especially not you."], if_="flag:silas_believed"),
    ]


# =========================================================================== ARC 10
def arc10_pre():
    return [
        chapter("Chapter 10.1: Victory Lap"),
        clues("Before the feast, visit the people who stood with you.", [
            ("ivy", (5, 0), ["A feast. I keep waiting for something to go wrong."], "alive:ivy"),
            ("tess", (-5, 0), ["Railgun's working. You owe me, remember."], "alive:tess"),
            ("silas", (0, 5), ["Keep your back to a wall tonight. Old habit."], "flag:silas_believed"),
            ("citizen_c", (0, -5), ["You're a hero to some and a monster to others. That's how you know you matter."]),
        ], region=[0, 0], at=[0, 0, 16]),
        chapter("Chapter 10.2: Odette's Offer"),
        say("odette", "Spymaster Odette of Sunreach. I sell information. Tonight's is free: someone at your feast is carrying a knife."),
        do("flag:odette_warned"),
    ]


def arc10_post():
    return [
        chapter("Chapter 10.6: Who Stays"),
        dialogue("ivy", ["I stayed. I'm still here.", "Whatever happens next, I'm with you."], if_="alive:ivy && trust:ivy>=-20 && !flag:fired_cannon_capital",
                 ops=["trust:ivy:+10"]),
        dialogue("silas", ["Told you to keep your back to a wall."], if_="flag:silas_believed"),
        chapter("Chapter 10.7: Rebuilding the Hold"),
        collect("Rebuild your hold: bring 128 cobblestone", "minecraft:cobblestone", 128, take=True),
        collect("Bring 64 oak planks", "minecraft:oak_planks", 64, take=True),
        do("renown:+5", "give:minecraft:totem_of_undying"),
    ]


# =========================================================================== ARC 11
def arc11_pre():
    return [
        await_build("mandate"),
        chapter("Chapter 11.1: The New Law"),
        clues("Ask the people what they think of the Mandate.", [
            ("citizen_a", (5, 0), ["No more PvP? I can finally sleep at night."]),
            ("citizen_b", (-5, 0), ["The vote was strange. Half my street never voted, but the count says they did."]),
            ("citizen_c", (0, 5), ["A spymaster from Sunreach handled the ballots. Odette, I think."]),
        ], region=[-260, -260], at=[30, 0, 0]),
        chapter("Chapter 11.2: Odette Unmasked"),
        npc("odette", region=[-260, -260], at=[34, 0, 6]),
        dialogue("odette", ["Yes, I rigged the vote. Somebody had to end the wars.",
                            "And before you ask: I sold information to Kael too. Everyone buys from me.",
                            "I'm not your enemy. I'm everyone's market."],
                 [choice("Expose her to Corr.", ["flag:odette_exposed", "removegiver:odette", "despawn:odette", "trust:corr:+10"]),
                  choice("Keep her secret, for a price.", ["flag:odette_owned", "crown:+10", "despawn:odette", "give:minecraft:emerald*40"]),
                  choice("Let her be.", ["despawn:odette"])]),
        gear("netherite", "The Mandate's enforcers wear netherite. So should you: full set", pieces=4),
    ]


def arc11_post():
    return [
        chapter("Chapter 11.8: Aftermath of the Law"),
        dialogue("silas", ["Laws, rebels, votes. In the end it's always one person deciding.", "Make sure it's the right person."], if_="flag:silas_believed"),
        collect("Supply the hamlets after the siege: 32 bread", "minecraft:bread", 32, take=True),
        do("renown:+5"),
    ]


# =========================================================================== ARC 12
def arc12_pre():
    h1, h2, h3 = spot(380, 420), spot(180, 380), spot(440, 220)
    return [
        await_build("engine_waste"),
        chapter("Chapter 12.1: Holes in the World"),
        build("crater", "hole1", region=h1, size=12),
        reach("Investigate the first hole in the world", place="hole1", radius=14),
        fight([E("cultist", "elite", "tnt", count=3)], place="hole1", hint="Engine cultists blasting the ground."),
        build("crater", "hole2", region=h2, size=12),
        reach("Investigate the second hole", place="hole2", radius=14),
        fight([E("cultist", "elite", "sword", count=2), E("cultist", "champion", "tnt")], place="hole2", hint="More cultists."),
        build("crater", "hole3", region=h3, size=12),
        reach("Investigate the third hole", place="hole3", radius=14),
        npc("cultist_seer", place="hole3", offset=[3, 0, 0], kit="sword"),
        dialogue("cultist_seer", ["You can't stop it. Wick says the world is a cage.", "When the last chunk falls, we are free."]),
        do("despawn:cultist_seer"),
        chapter("Chapter 12.2: Siege Supplies"),
        dialogue("you", ["The Engine is fortified. A siege needs explosives and food."]),
        collect("Bring 32 TNT for the siege", "minecraft:tnt", 32, take=True),
        collect("Bring 32 golden carrots for the army", "minecraft:golden_carrot", 32, take=True),
    ]


# =========================================================================== ARC 13
def arc13_pre():
    return [
        chapter("Chapter 13.1: Last Preparations"),
        dialogue("you", ["Whatever waits under spawn, you'll need every edge you can get."]),
        collect("Gather 3 totems of undying", "minecraft:totem_of_undying", 3, take=False),
        collect("Gather 6 golden apples", "minecraft:golden_apple", 6, take=False),
        chapter("Chapter 13.2: Farewells"),
        clues("Say goodbye to whoever is left.", [
            ("ivy", (5, 0), ["Come back. That's all I ask."], "alive:ivy"),
            ("silas", (-5, 0), ["If the Architect is real, ask him why he let the strings exist at all."], "flag:silas_believed"),
            ("mara", (0, 5), ["I've seen one reset. I don't want to see another."], "alive:mara"),
            ("tess", (0, -5), ["Bring the railgun back in one piece."], "alive:tess"),
            ("citizen_a", (6, 6), ["Good luck. Whatever you do down there, we live with it."]),
        ], region=[0, 0], at=[0, 0, 16]),
        say("silas", "My journal, if I don't make it: 'P was never one person. P was the cycle.'", if_="flag:silas_dead"),
    ]


PRE = {4: arc4_pre, 5: arc5_pre, 7: arc7_pre, 8: arc8_pre, 9: arc9_pre, 10: arc10_pre, 11: arc11_pre, 12: arc12_pre, 13: arc13_pre}
POST = {1: arc1_post, 2: arc2_post, 3: arc3_post, 4: arc4_post, 5: arc5_post, 6: arc6_post, 7: arc7_post, 8: arc8_post, 9: arc9_post, 10: arc10_post, 11: arc11_post}


def apply(arcs):
    """Inserts the chapters into the generated arcs."""
    for i, a in enumerate(arcs, 1):
        steps = a["steps"]
        if i in PRE:
            t = next(k for k, s in enumerate(steps) if s["type"] == "title")
            steps[t + 1:t + 1] = PRE[i]()
        if i == 6:
            k = next(k for k, s in enumerate(steps) if "pearl chambers all point" in str(s.get("do", "")))
            steps[k:k] = arc6_mid()
        if i in POST:
            steps.extend(POST[i]())
        a["steps"] = [s for s in steps if s is not None]
