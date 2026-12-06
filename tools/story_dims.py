"""Story chapters in other dimensions: the Nether (Cinder Keep), the story's own Underworld (the First Forge)
and the End (the Far Shore). Inserted into arcs 8 and 12 by build_story.py."""
from story_lib import *

CHARACTERS = {
    "varn": {"name": "Varn the Cinder Warden", "skin": "fracture:cultist_seer", "color": "red"},
    "forgekeeper": {"name": "The Forgekeeper", "skin": "fracture:smith_dov", "color": "gold"},
    "ashbound": {"name": "Ashbound", "skin": "fracture:cultist", "color": "dark_gray", "generic": True},
    "voidwarden": {"name": "Void Warden", "skin": "fracture:enforcer", "color": "dark_purple", "generic": True},
}


def D(step, dim):
    step["dim"] = dim
    return step


def arc8_underworld():
    return [
        title("", "Chapter 8.5: Below the Forge"),
        dialogue("tess", ["That vault isn't the bottom.",
                          "There's a gate under my forge, older than the first reset. I built on top of it because nothing burns hotter.",
                          "It's sealed with heat. Only a key forged in the Nether opens it."], if_="alive:tess"),
        msg("Deep under the forge floor, something hums with heat."),
        build("undergate", "undergate", place="forge", offset=[0, -16, -30]),
        reach("Find the sealed gate deep under the forge (north side)", place="undergate", radius=6),
        dialogue("you", ["A gate of crying obsidian, sealed with sculk and black glass.",
                         "It's warm. Something on the other side is still burning."]),
        title("", "Interlude: The Cinder Keep"),
        dialogue("tess", ["The old keepers hid the key in a keep of black stone, in the Nether.",
                          "Right under where the forge stands. Divide the forge's coordinates by eight."], if_="alive:tess"),
        D(build("cinder_keep", "cinder_keep", at=[0, 0, 0], items=["fracture:ember_key"]), "nether"),
        D(reach("Find the Cinder Keep in the Nether (the forge's coordinates divided by 8)", place="cinder_keep", radius=12, height=12), "nether"),
        D(fight([enemy("varn", "champion", "sword_shield", yields=True), enemy("ashbound", "elite", "crossbow", count=2),
                 enemy("ashbound", "elite", "sword", count=2)], place="cinder_keep",
                hint="Varn guards the Ember Key. Mind the edge: it's a long way down to the lava."), "nether"),
        dialogue("varn", ["Take it, then. That gate was never meant to stay shut.",
                          "Just know the forge down there doesn't care who feeds it."], ops=["escape:varn"]),
        collect("Take the Ember Key from the altar in the keep", "fracture:ember_key", 1),
        reach("Bring the Ember Key to the sealed gate under the forge", place="undergate", radius=5),
        do("take:fracture:ember_key", "msg:The key melts into the lock. The sculk peels back like burnt paper."),
        D(build("uw_hall", "uw_hall", at=[0, 0, 0]), "underworld"),
        D(build("uw_ruins", "uw_ruins", at=[70, 0, -40]), "underworld"),
        D(build("uw_forge", "uw_forge", at=[-20, 0, -135]), "underworld"),
        D(secret("Heart of the First Forge", "uw_vault", at=[-78, 0, -128],
                 items=["fracture:forge_heart", "fracture:lore_page#14"], do=["page:14", "flag:forge_heart"]), "underworld"),
        do("tp:underworld:uw_hall.top"),
        title("", "Interlude: The Underworld"),
        msg("No sky. No wind. The air tastes like a forge that never cooled."),
        D(reach("Explore the dead town to the east", place="uw_ruins", radius=10), "underworld"),
        D(fight([enemy("ashbound", "elite", "sword", count=3), enemy("ashbound", "elite", "crossbow", count=2)], place="uw_ruins",
                hint="The Ashbound still guard their town."), "underworld"),
        dialogue("you", ["Houses. A smithy. People lived down here once.",
                         "Every door faces the same way: toward the heat."]),
        D(reach("Follow the heat to the First Forge", place="uw_forge", radius=14, height=12), "underworld"),
        dialogue("forgekeeper", ["You came through the gate. So the keeper above is dead, or foolish.",
                                 "This forge made every weapon the Architect ever hid. It was never meant for a player's hand.",
                                 "Turn back, or be melted down with the rest."]),
        D(fight([enemy("forgekeeper", "champion", "mace", yields=True), enemy("ashbound", "elite", "sword_shield", count=2)], place="uw_forge",
                hint="The Forgekeeper hits like the forge itself. Don't stand still."), "underworld"),
        dialogue("forgekeeper", ["...So the cycle sends another one.",
                                 "The heart is still here. Find it, if you have the patience. Most never do."],
                 [choice("Let him keep his forge.", ["spare:forgekeeper", "flag:forgekeeper_spared", "renown:+5"]),
                  choice("End him.", ["kill:forgekeeper", "fear:+5"])]),
        msg("Somewhere in the walls of the First Forge, one cracked brick doesn't match the rest."),
        D(reach("When you're ready, return to the gate in the arrival hall", place="uw_hall", offset=[0, 0, 15], radius=4), "underworld"),
        do("tp:overworld:undergate.top", "flag:underworld_seen"),
        msg("The gate seals behind you. The forge above feels small now."),
    ]


def arc12_far_shore():
    return [
        title("", "Chapter 12.2: The Far Shore"),
        dialogue("mara", ["Ansel watched every reset from somewhere none of us could reach.",
                          "My notes call it the far shore, past the void. If anyone knows how to kill an engine that eats worlds, it's him."],
                 if_="alive:mara"),
        msg("A rift has torn open just outside the Crossroads."),
        build("rift", "rift", region=[0, 0], at=[40, 0, -40]),
        reach("Step into the rift outside the Crossroads", place="rift", radius=3),
        D(build("observatory", "far_shore", region=[2200, 0], at=[0, 0, 0]), "end"),
        do("tp:end:far_shore.top"),
        title("", "The Far Shore"),
        msg("Endless black. One island, lit like a lighthouse."),
        D(fight([enemy("voidwarden", "elite", "sword_shield", count=2), enemy("voidwarden", "elite", "crossbow", count=2)], place="far_shore",
                hint="Void Wardens. Stay near the middle: the edge is a long way down."), "end"),
        D(reach("Enter the observatory", place="far_shore", radius=5), "end"),
        do("give:fracture:lore_page#15", "page:15"),
        dialogue("you", ["Hundreds of notes. Every reset, every war, every name.",
                         "On the last page: a sketch of the Hollow Engine, and four hearts of crying obsidian."]),
        D(reach("Step onto the return pad (south edge of the island)", place="far_shore", offset=[0, 0, 19], radius=2, height=4), "end"),
        do("tp:overworld:rift.top", "flag:far_shore_seen"),
        msg("The rift closes behind you."),
    ]


def apply(arcs):
    a8 = arcs[7]["steps"]
    k = next(i for i, s in enumerate(a8) if "old vault sealed under the forge floor" in str(s.get("do", "")))
    a8[k + 1:k + 1] = arc8_underworld()
    a12 = arcs[11]["steps"]
    k = next(i for i, s in enumerate(a12) if "Reset #2 vault under the Glass Bridge" in str(s.get("do", "")))
    a12[k + 1:k + 1] = arc12_far_shore()
