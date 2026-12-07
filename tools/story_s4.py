# Season 2 of the Untraceable SMP script (Arcs 14-20). Starts after any Season 1 ending except death.
# Reset #6: the server resets again, but this time you remember. Run tools/build_story.py to write the JSON files.
from story_lib import *
from story_cinema import cutscene, shot, flyover, orbit


def D(step, dim):
    step["dim"] = dim
    return step


CHARACTERS = {
    "wren": {"name": "Archivist Wren", "color": "aqua",
             "bio": "Archivist of the Ledger. Writes down every newcomer. Wrote you down too."},
    "hollis": {"name": "Captain Hollis", "color": "gray",
               "bio": "Captain of the Ledger's enforcers. Hunts the unregistered."},
    "sallow": {"name": "Registrar Sallow", "color": "dark_aqua",
               "bio": "Keeper of the Ledger's archive. Very careful about what gets written."},
    "neris": {"name": "Admiral Neris", "color": "blue",
              "bio": "Rules the Tide Courts from a fleet that never docks."},
    "kesh": {"name": "Kesh of the Ashborn", "color": "gold",
             "bio": "Leader of the Ashborn. Burned once. Wants the world to burn with him."},
    "vey": {"name": "Cantor Vey", "color": "dark_purple",
            "bio": "Sings for the Hollow Choir. Every song is a prayer to something listening."},
    "smith": {"name": "The Smith", "color": "dark_red",
              "bio": "The owner of the server. The one who has been listening."},
    "ledger_guard": {"name": "Ledger Enforcer", "skin": "fracture:enforcer", "color": "gray", "generic": True},
    "tide_sailor": {"name": "Tide Sailor", "skin": "fracture:fleet", "color": "blue", "generic": True},
    "ashborn": {"name": "Ashborn", "skin": "fracture:raider", "color": "gold", "generic": True},
    "chorister": {"name": "Chorister", "skin": "fracture:cultist", "color": "dark_purple", "generic": True},
    "seam_warden": {"name": "Seam Warden", "skin": "fracture:enforcer", "color": "dark_red", "generic": True},
    "remnant": {"name": "Remnant", "skin": "fracture:citizen_a", "color": "green", "generic": True},
}

ENDINGS = {
    "quench": {"revived": '{revived} helps you carry the broken hammer out of the Forge. Neither of you looks back.', "number": "15", "season": 2, "title": "The Quench", "selectable": True, "cond": "true",
               "choice": "Break the anvil. No more resets, ever.",
               "lines": ["You bring the hammer down on the anvil itself. The Forge cools for the first time since the first world burned.",
                         "There is no Reset #7. Whatever this world is now, it stays. Scars and all."],
               "server": "The Forge is cold."},
    "bearer": {"revived": '{revived} watches you lift the hammer. "Just don\'t forget who you brought back," they say.', "number": "16", "season": 2, "title": "The Bearer", "selectable": True, "cond": "true",
               "choice": "Take the hammer. Someone has to forge the next world.",
               "lines": ["The hammer is warm in your hand. It was always going to be.",
                         "Reset #7 begins tomorrow. You already know who will be watching."],
               "server": "Reset #7 is scheduled."},
    "reforge": {"revived": 'When Reset #7 wakes up, {revived} is the first one to say your name.', "number": "17", "season": 2, "title": "The Reforging", "selectable": True, "cond": "flag:remnant_trusted || pages>=18",
                "choice": "Reforge the world once more, and let everyone remember.",
                "lines": ["One last reset. This time the Forge keeps every memory and burns away only the lies.",
                          "Reset #7 wakes up knowing its own name."],
                "server": "Reset #7. Everyone remembers."},
    "sacrifice": {"revived": '{revived} is the only one who still remembers you. They never tell anyone how they came back.', "number": "19", "season": 2, "title": "The Last Reset", "selectable": True, "cond": "true",
                  "choice": "Sacrifice yourself. Become the fire, so nobody else ever has to.",
                  "lines": ["You step onto the anvil and let the hammer fall on you instead of the world.",
                            "The Forge takes your memories as fuel. All of them. It will never need another player again.",
                            "Untraceable keeps running. Nobody on it remembers your name. That was the price, and you paid it."],
                  "server": "Player [you] left the game."},
    "chunkban": {"revived": '{revived} seals the last edge of the chunk with you. "Two signatures," they grin. "Make it official."', "number": "20", "season": 2, "title": "Chunk-Banned", "selectable": True, "cond": "true",
                 "choice": "Chunk-ban the owner. Lock it in a chunk that no one can ever load.",
                 "lines": ["You carve a single chunk out of the world, fill it with every crash the server ever had, and throw the owner inside.",
                           "The chunk will never load again. Nobody owns Untraceable now. Nobody can reset it.",
                           "Somewhere in the save file, a god is waiting for a chunk that will never come."],
                 "server": "Untraceable SMP: owner not found."},
    "duo": {"number": "21", "season": 2, "title": "Two at the Anvil", "selectable": True, "cond": "flag:_forge_revived",
            "choice": "Share the Forge with {revived}. Two keepers, so no one ever rules alone.",
            "lines": ["You hand {revived} the second hammer. It was always meant to be held by two.",
                      "Every world from now on needs both of you to agree. Some days you don't. The server survives anyway.",
                      "Untraceable finally has something it never had: a conscience."],
            "server": "Untraceable SMP: 2 admins online."},
    "debt": {"number": "22", "season": 2, "title": "The Debt", "selectable": True, "cond": "flag:_forge_revived",
             "choice": "Let {revived} pay the price instead of you.",
             "lines": ["\"You gave me a second life,\" {revived} says. \"Let me spend it on something.\"",
                       "Before you can stop them, they step onto the anvil. The Forge takes their second life and goes quiet forever.",
                       "No more resets. No more owners. You walk out alone, and you remember them every single day."],
             "server": "Player {revived} left the game."},
    "unwritten": {"revived": "Of all the names written back, {revived}'s is the only one written twice.", "number": "18", "season": 2, "title": "The Unwritten", "selectable": True,
                  "cond": "flag:forge_heart && flag:archive_copied",
                  "choice": "Put the First Forge's heart back where it belongs.",
                  "lines": ["The heart you carried out of the Underworld fits the anvil like it never left.",
                            "The Forge stops choosing. Every name the Ledger erased is written back, one by one.",
                            "Nobody rules Untraceable now. Nobody can reset it. For the first time, it's just a world."],
                  "server": "Untraceable SMP has no admin."},
}


def arc14():
    return arc("Reset #6", [3200, 0], [
        title("SEASON 2", "Reset #6"),
        do("quake:160", "eclipse:200"),
        msg("The server resets. Again. Every block you knew dissolves."),
        await_build("outlands", teleport=True),
        flyover("outlands", 36, 24, ("UNTRACEABLE SMP", "Reset #6. You remember. Nobody else does."), 110),
        server("Welcome to Untraceable SMP. Reset #6. Register at the Ledger desk."),
        msg("Your Codex is still in your pocket. Every page you wrote is still there."),
        build("arena", "landing", at=[0, 0, 0], size=12, style="law"),
        dialogue("wren", ["Name? ...No? You're not in the Ledger.",
                          "Everyone who arrives gets written down. That's how we keep this world honest.",
                          "Unregistered players have a way of... disappearing at the next reset."],
                 [choice("Write me down.", ["flag:registered", "renown:+5"]),
                  choice("I'll stay off your books.", ["flag:unregistered", "fear:+5"])]),
        dialogue("kael", ["Do I know you? You looked at me like you do.", "Weird. Welcome to the Outlands, I guess."],
                 if_="alive:kael"),
        dialogue("you", ["He doesn't remember. Nobody remembers.", "Except me. Why me?"]),
        chapter("Chapter 14.1: The Graffiti"),
        build("burned", "graffiti_wall", at=[160, 0, -60]),
        reach("Someone painted something on a ruined wall north-east of the landing", place="graffiti_wall", radius=6),
        orbit("graffiti_wall", 6, 2, 70, "WE REMEMBER."),
        dialogue("old_tomas", ["You saw it too. Good.", "Some of us keep pieces. A face, a name, a smell of smoke.",
                               "You kept everything, didn't you? Come. There are others."],
                 [choice("Who are you people?", ["trust:old_tomas:+10"]), choice("I don't trust anyone this reset.", [])]),
        build("cellar", "remnant_cellar", at=[-170, 0, 80]),
        reach("Follow Old Tomas to the Remnant's cellar", place="remnant_cellar", radius=6),
        dialogue("old_tomas", ["We call ourselves the Remnant. We remember a little. You remember a lot.",
                               "The Ledger writes everyone down. Every reset, the people it crossed out never come back.",
                               "We think the Ledger isn't keeping records. We think it's choosing."]),
        secret("Remnant Stash", "vault", place="remnant_cellar", offset=[6, 0, 6], size=3,
               items=["fracture:lore_page#16", "minecraft:golden_apple*4"], do=["page:16"]),
        chapter("Chapter 14.2: Unregistered"),
        msg("Ledger enforcers are sweeping the streets for unregistered players."),
        fight([enemy("ledger_guard", "elite", "sword_shield", count=2), enemy("ledger_guard", "grunt", "crossbow", count=2)],
              at="hero", hint="Ledger enforcers. They ask questions after."),
        chapter("Chapter 14.3: Captain Hollis"),
        build("arena", "checkpoint", at=[0, 0, -175], size=10, style="law"),
        reach("Break the Ledger checkpoint north of the landing", place="checkpoint", radius=10),
        orbit("checkpoint", 9, 4, 70, "Captain Hollis. He never forgets a face."),
        dialogue("hollis", ["Unregistered. Or registered under a lie. Either way, you're coming with me.",
                            "Funny. I feel like I've arrested you before."]),
        fight([enemy("hollis", "champion", "sword_shield", yields=True), enemy("ledger_guard", "elite", "sword", count=2)],
              place="checkpoint", hint="Hollis yields when he's beaten."),
        dialogue("hollis", ["...Archivist Wren will hear about this.", "So will the Registrar. Run while you can."],
                 [choice("Let him go.", ["spare:hollis", "trust:wren:+5"]), choice("Make an example of him.", ["kill:hollis", "fear:+10"])]),
        chapter("Chapter 14.4: The Ledger's Shadow"),
        dialogue("old_tomas", ["The Ledger has a city to the north-east. An archive older than this reset.",
                               "If they're choosing who comes back, the proof is in there."]),
        dialogue("you", ["Then that's where I'm going."]),
    ])


def arc15():
    return arc("The Ledger", [3750, -450], [
        title("ARC 15", "The Ledger"),
        chapter("Chapter 15.1: The Paper City"),
        build("arena", "ledger_gate", at=[-150, 0, 130], size=12, style="law"),
        flyover("ledger_gate", 30, 20, ("The Ledger.", "Every name on the server is written somewhere in here."), 100),
        reach("Reach the gates of the Ledger city", place="ledger_gate", radius=12),
        dialogue("wren", ["You actually came. Most people avoid the archive.",
                          "Look, I write names. I don't decide anything. That's the Registrar's job.",
                          "But some of the names I wrote... I can't find them anymore."],
                 [choice("Help me get into the archive.", ["trust:wren:+10", "flag:wren_ally"]),
                  choice("You're part of this.", ["trust:wren:-10"])]),
        chapter("Chapter 15.2: Missing Names"),
        clues("Ask the clerks about the missing names.", [
            ("lin", (-6, 4), ["I balance the books. Some pages come back from the archive blank.", "Not torn. Blank."]),
            ("hale", (5, -3), ["People get crossed out after they cause trouble.", "Next reset, they're just... gone."]),
            ("nim", (2, 7), ["The archive has a lower floor. It's not on any of my maps.", "Maps don't lie. People lie to maps."]),
        ], place="ledger_gate"),
        build("vault", "archive", at=[-190, -10, 220], size=8),
        reach("Find the archive's hidden lower floor", place="archive", radius=6, height=12),
        fight([enemy("ledger_guard", "elite", "sword_shield", count=2), enemy("ledger_guard", "elite", "crossbow", count=2)],
              place="archive", hint="Archive guards."),
        dialogue("you", ["Rows of books. Every reset, every player.",
                         "Red lines through hundreds of names. And next to each one, the same stamp: UNWRITTEN."]),
        dialogue("you", ["What do I do with this?"],
                 [choice("Copy the records and take them.", ["flag:archive_copied", "renown:+10"]),
                  choice("Burn the archive to the ground.", ["flag:archive_burned", "fear:+10", "burn:archive:14"])]),
        chapter("Chapter 15.3: The Registrar"),
        build("arena", "registry", at=[-235, 0, 60], size=11, style="law"),
        reach("Confront the Registrar in the registry hall", place="registry", radius=10),
        orbit("registry", 10, 5, 80, "Registrar Sallow. Keeper of the pen."),
        dialogue("sallow", ["You read the books. Of course you did. You're the one who remembers.",
                            "We don't choose who disappears. We're told. A voice gives us the names every reset.",
                            "You think I like this? The voice gave us YOUR name too. Six resets in a row."]),
        fight([enemy("sallow", "champion", "potion", yields=True), enemy("ledger_guard", "elite", "sword_shield", count=3)],
              place="registry", hint="Registrar Sallow throws potions and hides behind guards."),
        dialogue("sallow", ["The voice... it doesn't come from the server. It comes from under it. From the heat.",
                            "Find where the heat comes from and you'll find who's choosing."],
                 [choice("Spare him.", ["spare:sallow", "trust:wren:+5"]), choice("He chose who lived. Now I choose.", ["kill:sallow", "fear:+10"])]),
        secret("Registrar's Desk", "cellar", place="registry", offset=[-8, 0, 8], size=3,
               items=["fracture:lore_page#17", "minecraft:ender_pearl*8"], do=["page:17"]),
        dialogue("wren", ["The voice. The heat. Ships come in from the west sea with talk of fire on the water.",
                          "Maybe that's where to start."], if_="alive:wren"),
    ])


def arc16():
    return arc("The Drowned Sea", [3150, 650], [
        title("ARC 16", "The Drowned Sea"),
        chapter("Chapter 16.1: Harbor of Rumors"),
        build("arena", "tide_dock", at=[-160, 0, -60], size=11, style="spawn"),
        flyover("tide_dock", 30, 18, ("The Drowned Sea.", "The Tide Courts never come ashore."), 100),
        reach("Reach the Tide Courts' harbor to the south", place="tide_dock", radius=12),
        do("weather:thunder"),
        dialogue("brine", ["I know your face. From a dream, maybe. A ship, a storm, a debt.",
                           "Neris rules this water now. Her fleet never docks. She says the sea talks to her."], if_="alive:brine"),
        dialogue("neris", ["A landwalker who remembers. The sea told me you'd come.",
                           "Every night the water glows red far to the east. Something under the world is burning.",
                           "Prove you can fight and I'll tell you what the sea knows."],
                 [choice("I'll prove it.", ["trust:neris:+10"]), choice("Tell me now, or I sink your fleet.", ["trust:neris:-10", "fear:+5"])]),
        chapter("Chapter 16.2: Storm Raiders"),
        build("ship", "raider_ship", at=[-120, 0, 175], size=10),
        reach("Board the raider ship anchored off the coast", place="raider_ship", radius=8),
        do("lightning:raider_ship:6"),
        fight([enemy("tide_sailor", "elite", "trident", count=2), enemy("tide_sailor", "elite", "sword", count=3)],
              place="raider_ship", hint="Storm raiders. Watch the tridents."),
        chapter("Chapter 16.3: The Sunken Vault"),
        build("sunken", "sunken_vault", at=[-225, -8, 140], size=8),
        reach("Dive to the sunken vault under the harbor", place="sunken_vault", radius=8, height=14),
        secret("Drowned Chest", "vault", place="sunken_vault", offset=[5, 0, -5], size=3,
               items=["fracture:lore_page#18", "minecraft:heart_of_the_sea", "minecraft:trident"], do=["page:18"]),
        dialogue("you", ["Carvings on the walls. A hammer over an anvil, over and over.",
                         "And a line, repeated in every language I know: THE SMITH CHOOSES."]),
        chapter("Chapter 16.4: Admiral Neris"),
        build("ship", "flag_ship", at=[165, 0, 170], size=11),
        reach("Meet Neris on her flagship", place="flag_ship", radius=8),
        orbit("flag_ship", 12, 7, 80, "Admiral Neris. The sea listens to her."),
        dialogue("neris", ["The Smith. You found the name. Then you know what the red water means.",
                           "The Ashborn in the east worship it. They burn whatever they touch so it will notice them."],
                 [choice("Then we stop the Ashborn together.", ["flag:neris_ally", "trust:neris:+10"]),
                  choice("Your fleet is next.", ["flag:neris_enemy"])]),
        fight([enemy("neris", "champion", "trident", yields=True), enemy("tide_sailor", "elite", "crossbow", count=2)],
              place="flag_ship", hint="Admiral Neris fights you on her own deck.", if_="flag:neris_enemy"),
        do("weather:clear"),
        msg("To the east, the sky is orange. The Ashborn are moving."),
    ])


def arc17():
    return arc("Ashborn", [3800, 520], [
        title("ARC 17", "Ashborn"),
        do("meteors:hero:6", "quake:100"),
        chapter("Chapter 17.1: Falling Fire"),
        msg("Fire falls from the sky over the eastern hills."),
        build("arena", "ash_camp", at=[-170, 0, 0], size=12, style="ash"),
        flyover("ash_camp", 30, 20, ("The Ashborn.", "They burn so something will notice them."), 100),
        reach("Reach the Ashborn camp in the burning hills", place="ash_camp", radius=12),
        dialogue("kesh", ["You're the one who remembers. The Smith remembers too, you know.",
                          "It forged this world. It will forge the next. We just want it to forge it HOT.",
                          "Join us. Burn with us. Or burn anyway."],
                 [choice("Show me what you're planning.", ["trust:kesh:+5", "flag:kesh_listened"]),
                  choice("No.", ["trust:kesh:-10"])]),
        chapter("Chapter 17.2: The Burning Town"),
        build("arena", "burning_town", at=[-180, 0, -175], size=12, style="spawn"),
        do("burn:burning_town:16"),
        reach("Save the town the Ashborn set on fire", place="burning_town", radius=12),
        battle("The Burning Town", "survive", [soldier("ashborn", "elite", "sword", 3), soldier("ashborn", "elite", "tnt", 1),
                                              soldier("ashborn", "grunt", "crossbow", 2)],
               total=24, max_alive=7, seconds=100, place="burning_town", hint="Hold the town until the Ashborn break.",
               allies=[ally("tide_sailor", "elite", "trident", if_="flag:neris_ally")]),
        chapter("Chapter 17.3: The Caldera"),
        build("crater", "caldera", at=[170, 0, 165], size=10),
        reach("Climb to the caldera where Kesh holds his rite", place="caldera", radius=10),
        do("meteors:caldera:8", "quake:80"),
        orbit("caldera", 10, 8, 90, "Kesh of the Ashborn."),
        fight([enemy("kesh", "champion", "axe", yields=True), enemy("ashborn", "elite", "sword_shield", count=2),
               enemy("ashborn", "elite", "crossbow", count=2)], place="caldera", hint="Kesh fights in the fire. Bring fire resistance."),
        dialogue("kesh", ["...It didn't notice. It never notices us. It only ever noticed YOU.",
                          "Go ask the Choir. They sing to it. Maybe it answers songs."],
                 [choice("Your fire's out. Go home.", ["spare:kesh", "renown:+10"]), choice("You burned a town.", ["kill:kesh", "fear:+10"])]),
        secret("Caldera Shrine", "ruin", place="caldera", offset=[-9, 0, 9], size=3,
               items=["fracture:lore_page#19", "minecraft:netherite_scrap*2"], do=["page:19"]),
    ])


def arc18():
    return arc("The Choir", [2650, -560], [
        title("ARC 18", "The Choir"),
        do("eclipse:600"),
        chapter("Chapter 18.1: The Eclipse"),
        msg("The sun goes out in the middle of the day. Somewhere to the north-west, people are singing."),
        build("vault", "cathedral", at=[170, 0, -90], size=12, style="core"),
        flyover("cathedral", 30, 20, ("The Hollow Choir.", "Every song is a prayer to something listening."), 100),
        reach("Follow the singing to the Choir's cathedral", place="cathedral", radius=12),
        dialogue("vey", ["Hush. Listen. Under the song there's a hammer. Clang. Clang.",
                         "The Smith forges every reset. We sing so it will forge the next one gentler.",
                         "You... it sings back when you're near. Why does it sing back to you?"]),
        chapter("Chapter 18.2: Choristers"),
        fight([enemy("chorister", "elite", "potion", count=2), enemy("chorister", "elite", "sword", count=3)],
              place="cathedral", hint="The Choir does not like questions."),
        dialogue("riven", ["Not bad. Still not yet.", "I remember you. Not from this reset. From all of them.",
                           "The Smith made me to test you. Every time. Let's see if you've improved."],
                 if_="alive:riven"),
        fight([enemy("riven", "champion", "copy")], at="hero", hint="Riven. He learns from you.", if_="alive:riven"),
        chapter("Chapter 18.3: Cantor Vey"),
        orbit("cathedral", 8, 3, 90, "Cantor Vey."),
        fight([enemy("vey", "champion", "mace", yields=True), enemy("chorister", "elite", "sword_shield", count=2)],
              place="cathedral", hint="Vey sings while he fights. The song hurts."),
        dialogue("vey", ["The First Forge under the old world was a copy. A practice anvil.",
                         "The real one is past the Seam, where the world tears open in the east.",
                         "Don't go. Please. Whatever goes in comes out... reforged."],
                 [choice("Spare him.", ["spare:vey", "flag:vey_spared"]), choice("End the song.", ["kill:vey", "fear:+10"])]),
        secret("Hymnal Vault", "cellar", place="cathedral", offset=[0, -6, -9], size=3,
               items=["fracture:lore_page#20", "minecraft:enchanted_golden_apple"], do=["page:20"]),
        chapter("Chapter 18.4: The Remnant Gathers"),
        dialogue("old_tomas", ["Everyone who remembers anything is coming with you. All of us.",
                               "If the Smith is real, we want to look it in the eye."],
                 [choice("Then we go together.", ["flag:remnant_trusted", "trust:old_tomas:+10"]),
                  choice("This is mine to finish alone.", [])]),
    ])


def arc19():
    return arc("The Seam", [4500, 0], [
        title("ARC 19", "The Seam"),
        do("quake:200", "lightning:hero:6"),
        chapter("Chapter 19.1: Where the World Tears"),
        build("glitch", "seam", at=[-175, 0, 0], size=14, style="edge"),
        flyover("seam", 36, 26, ("The Seam.", "The world stops making sense here."), 110),
        reach("Travel east to the Seam", place="seam", radius=14),
        do("lightning:seam:10"),
        battle("The Seam Wardens", "hold", [soldier("seam_warden", "elite", "sword_shield", 2), soldier("seam_warden", "elite", "crossbow", 1),
                                           soldier("seam_warden", "champion", "spear", 1)],
               total=26, max_alive=7, seconds=110, place="seam", hint="Hold the tear open while the Remnant crosses.",
               allies=[ally("remnant", "elite", "sword", if_="flag:remnant_trusted"), ally("remnant", "elite", "crossbow", if_="flag:remnant_trusted")]),
        chapter("Chapter 19.2: Wren's Choice"),
        dialogue("wren", ["I came to stop you. The Ledger says you're the last unfinished name.",
                          "...But I read the books you copied. I was crossed out too. Four resets ago.",
                          "I don't want to write anymore. I want to see who's holding the pen."],
                 [choice("Come with me.", ["trust:wren:+10", "flag:wren_with_you"]), choice("Go home, Wren.", [])],
                 if_="alive:wren && trust:wren>=10"),
        fight([enemy("wren", "champion", "potion", yields=True), enemy("ledger_guard", "elite", "sword_shield", count=3)],
              place="seam", hint="Wren came to finish the Ledger's work.", if_="alive:wren && trust:wren<10"),
        chapter("Chapter 19.3: Through the Seam"),
        build("tower", "seam_spire", at=[-130, 0, 0], size=8),
        reach("Climb the spire at the heart of the Seam", place="seam_spire", radius=6, height=24),
        cutscene(shot("seam_spire", (-20, 30, -30), (20, 40, -10), look=(80, 30, 0), ticks=140, text="Beyond the Seam, something enormous is glowing."),
                 shot("seam_spire", (10, 34, 0), (30, 36, 0), look=(120, 30, 0), ticks=120, text="A hammer the size of a mountain, rising and falling.")),
        dialogue("you", ["That's it. That's the Forge.", "Every reset. Every world. Made there."]),
        secret("Seam Relic", "ruin", place="seam", offset=[-12, 0, 12], size=3,
               items=["fracture:lore_page#21", "minecraft:totem_of_undying"], do=["page:21"]),
        build("rift", "forge_rift", place="seam_spire", offset=[0, 0, 12]),
        reach("Step into the rift at the foot of the spire", place="forge_rift", radius=3),
    ])


def arc20():
    return arc("The Forge", [6000, 0], [
        title("ARC 20", "The Forge"),
        D(build("true_forge", "true_forge", at=[0, 0, 0], size=14), "forge"),
        do("tp:forge:true_forge.top"),
        cutscene(shot("true_forge", (-40, 30, -40), (-16, 14, -16), look=(0, 10, 0), ticks=140, text="The Forge."),
                 shot("true_forge", (16, 12, -16), (8, 6, -6), look=(0, 8, 0), ticks=110, text="Every world you've ever stood in was hammered out here."),
                 dim="forge"),
        do("quake:120"),
        chapter("Chapter 20.1: The Owner"),
        D(reach("Walk to the anvil at the heart of the Forge", place="true_forge", radius=10, height=16), "forge"),
        dialogue("smith", ["You remember. Good. That was the test. It was always the test.",
                           "I own this server. I was its first player, back when it was another world, and when that world burned I kept the fire.",
                           "Every reset I forge a new world and wait for someone who remembers it all.",
                           "Six resets. Thousands of players. One of you."]),
        dialogue("you", ["You erased people. You made the Ledger cross them out."],
                 [choice("Why?", []), choice("It doesn't matter why.", ["fear:+5"])]),
        dialogue("smith", ["Every name I keep makes the next world heavier. I kept only what I needed.",
                           "You want to decide this server's fate? Then take it from its god."]),
        chapter("Chapter 20.2: The God of the Server"),
        D(cutscene(shot("true_forge", (14, 7, 14), (6, 5, 6), look=(0, 10, 0), ticks=100, text="The Owner of Untraceable."), dim="forge"), "forge"),
        D({"type": "godfight", "place": "true_forge"}, "forge"),
        do("quake:60"),
        dialogue("smith", ["...Nobody has ever won. Not in six resets.",
                           "The hammer. The anvil. The switch for every world that will ever be. They answer to you now.",
                           "Decide what happens to my server. Forever."]),
        {"type": "revive", "speaker": "smith",
         "lines": ["Before you choose. The anvil owes the winner one thing.",
                   "It can forge anything. Even someone who's gone. But only once, and only one.",
                   "Name a name."]},
        do("msg:The anvil at the Forge is yours now. Bring it an enchanted book in your off-hand and it will forge what the rules forbid. /forge brings you back here."),
        ending_select("you", ["The hammer. The anvil. Every world that ever was, and every one that could be.",
                              "Choose the fate of Untraceable. Forever."]),
    ])


def arcs():
    return [arc14(), arc15(), arc16(), arc17(), arc18(), arc19(), arc20()]


LORE = {
    "16": ["Reset #6. The first one where someone kept their memories. I wonder if they know how rare that is.",
           "We are the Remnant. We remember a face here, a smell of smoke there.",
           "The Ledger writes everyone down. The ones it crosses out don't come back. We have stopped thinking that is an accident."],
    "17": ["To the Registrar, from the voice under the world:",
           "These names are too heavy for the next world. Cross them out.",
           "Keep the one who remembers. Keep them every time. I am still waiting."],
    "18": ["Carved on a sunken wall, older than the sea above it:",
           "A hammer over an anvil. A world on the anvil. THE SMITH CHOOSES.",
           "Under it, scratched by a different hand: then who chose the Smith?"],
    "19": ["The Ashborn creed: burn bright enough and the Smith will notice you.",
           "We have burned for three resets. It has never noticed us.",
           "It only ever looks at one player. Every time."],
    "20": ["The Choir's oldest hymn has a verse nobody sings:",
           "The anvil under the old world is a practice piece.",
           "The true Forge stands past the Seam, where the world was never finished."],
    "21": ["If you are reading this, you have come further than anyone.",
           "The Smith is not a god. It is a player who would not let go.",
           "Whatever you choose at the anvil, choose it as yourself. That is the only thing it cannot forge."],
}


# ---------------------------------------------------------------- Season 2 war campaigns
def _campaigns():
    import random
    import war_campaigns as wc
    saved, wc.R = wc.R, random.Random(2026)  # own dice, so Season 1's battlefields stay where they were
    try:
        return _campaigns_inner(wc)
    finally:
        wc.R = saved


def _campaigns_inner(wc):
    S, A = soldier, ally
    out = {}
    led = [S("ledger_guard", "grunt", "sword", 3), S("ledger_guard", "elite", "sword_shield", 2), S("ledger_guard", "elite", "crossbow", 2)]
    o = (3200, 0)
    out[14] = wc.war("sweep", 1, "Sweep 14.1: Papers, Please", ["Enforcers are dragging people out of their homes.", "Not on my watch."], "old_tomas",
                     wc.site(o, 210, 300), "annihilate", led, total=26, max_alive=7, style="law") + \
              wc.war("sweep", 2, "Sweep 14.2: The Census Square", ["They're registering people at sword-point in the square.", "Hold it until the crowd escapes."], None,
                     wc.site(o, 210, 300), "hold", led, seconds=100, max_alive=8, style="law")
    l = (3750, -450)
    out[15] = wc.war("riot", 1, "Riot 15.1: Ink and Fire", ["The paper city is rioting. The enforcers are coming down hard."], "wren",
                     wc.site(l, 210, 300), "survive", led, seconds=120, max_alive=8, style="law") + \
              wc.war("riot", 2, "Riot 15.2: The Clerk Captain", ["Their clerk-captain is coordinating the crackdown. End it."], None,
                     wc.site(l, 210, 300), "commander", led, total=30, max_alive=8, style="law",
                     commander={"char": "ledger_guard", "tier": "champion", "kit": "sword_shield", "name": "Clerk-Captain Marsh"})
    t = (3150, 650)
    tide = [S("tide_sailor", "grunt", "sword", 3), S("tide_sailor", "elite", "trident", 3), S("tide_sailor", "elite", "crossbow", 1)]
    out[16] = wc.war("tide", 1, "Tide 16.1: The Breakwater", ["Raiders are landing on the breakwater.", "Push them back into the sea."], None,
                     wc.site(t, 210, 300), "hold", tide, seconds=110, max_alive=8, style="spawn") + \
              wc.war("tide", 2, "Tide 16.2: Boarding Party", ["A raider ship ran aground. Take it."], None,
                     wc.site(t, 210, 300), "capture", tide, seconds=70, max_alive=8, structure="ship") + \
              wc.war("tide", 3, "Tide 16.3: The Storm Line", ["The storm is bringing the whole raider fleet in."], None,
                     wc.site(t, 220, 320), "survive", tide, seconds=150, max_alive=9, style="spawn")
    a = (3800, 520)
    ash = [S("ashborn", "grunt", "sword", 3), S("ashborn", "elite", "tnt", 1), S("ashborn", "elite", "axe", 2), S("ashborn", "elite", "crossbow", 1)]
    out[17] = wc.war("ashfall", 1, "Ashfall 17.1: The Cinder Road", ["The Ashborn are burning their way west.", "Stop them on the road."], None,
                     wc.site(a, 210, 300), "annihilate", ash, total=32, max_alive=8, style="ash") + \
              wc.war("ashfall", 2, "Ashfall 17.2: The Kiln", ["Their kiln makes the fire that falls from the sky. Take it."], None,
                     wc.site(a, 210, 300), "capture", ash, seconds=80, max_alive=8, style="ash") + \
              wc.war("ashfall", 3, "Ashfall 17.3: The Pyre Captain", ["Kesh's pyre captain leads the next wave. Cut her down."], None,
                     wc.site(a, 220, 320), "commander", ash, total=34, max_alive=9, style="ash",
                     commander={"char": "ashborn", "tier": "champion", "kit": "axe", "name": "Pyre Captain Ilsa"})
    c = (2650, -560)
    choir = [S("chorister", "grunt", "sword", 3), S("chorister", "elite", "potion", 2), S("chorister", "elite", "sword_shield", 2)]
    out[18] = wc.war("mass", 1, "Black Mass 18.1: Candles", ["The Choir is holding a mass in the dark. Break it up."], None,
                     wc.site(c, 210, 300), "survive", choir, seconds=130, max_alive=8, style="core") + \
              wc.war("mass", 2, "Black Mass 18.2: The Bell Tower", ["Their bell calls more of them every time it rings. Take the tower."], None,
                     wc.site(c, 210, 300), "capture", choir, seconds=80, max_alive=8, structure="tower")
    sm = (4500, 0)
    seam = [S("seam_warden", "elite", "sword_shield", 2), S("seam_warden", "elite", "crossbow", 2), S("seam_warden", "grunt", "sword", 3)]
    out[19] = wc.war("march", 1, "March 19.1: The Broken Road", ["The road east breaks apart into floating pieces.", "Fight across it."], None,
                     wc.site(sm, 230, 320), "annihilate", seam, total=34, max_alive=9, style="edge") + \
              wc.war("march", 2, "March 19.2: Glass Rain", ["The sky is raining shards of the world. Survive it."], None,
                     wc.site(sm, 230, 320), "survive", seam, seconds=150, max_alive=9, style="edge")
    return out


def _insert_campaigns(arcs_):
    camp = _campaigns()
    for n, steps in camp.items():
        a = arcs_[n - 14]["steps"]
        last_chapter = max(i for i, s in enumerate(a) if s.get("type") == "title" and s.get("sub", "").startswith("Chapter"))
        a[last_chapter:last_chapter] = steps


_plain_arcs = arcs


def arcs():
    out = _plain_arcs()
    _insert_campaigns(out)
    return out
