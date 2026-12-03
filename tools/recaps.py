"""'Previously on Untraceable' lines shown at the start of each arc, based on what the player chose in the arc before."""

R = [
    # after arc 1
    (1, "flag:paid_tax", "You paid the Covenant's tax."), (1, "flag:refused_tax", "You refused the Covenant's tax, and Garrick learned what that costs."),
    (1, "flag:covenant_member", "You beat Talon and wore Orrin's badge."), (1, "!flag:covenant_member", "You beat Talon and refused Orrin's badge."),
    (1, "true", "Kael's base burned. Someone left Covenant banners in the ashes."), (1, "flag:silas_ally", "Inquisitor Silas asked for your help. You said yes."),
    # after arc 2
    (2, "flag:joined_hexel", "You helped Hexel rob the Covenant vault."), (2, "flag:reported_hexel", "You turned Hexel in to Orrin."),
    (2, "true", "Kael died in a night raid. There was no body."), (2, "flag:blamed_covenant", "You blamed the Covenant."),
    (2, "flag:blamed_hexel", "You blamed Hexel."), (2, "flag:saw_purple_thread", "The relay keepers wore purple thread. The Puppeteer's men."),
    # after arc 3
    (3, "dead:orrin", "Orrin Vale is dead."), (3, "flag:orrin_advisor", "You spared Orrin. He advises you now."),
    (3, "flag:side_ironvale", "You rode with Ironvale through the Ashlands War."), (3, "flag:side_sunreach", "You fought for Sunreach in the Ashlands War."),
    (3, "flag:side_own", "You raised your own banner over the ash."), (3, "flag:mira_skull_coin", "Mira paid you in skull-stamped gold."),
    # after arc 4
    (4, "flag:mira_arrested", "You exposed Mira as the Syndicate's banker."), (4, "flag:mira_owned", "Mira, the Syndicate's banker, works for you now."),
    (4, "flag:syndicate_destroyed", "You broke the Syndicate."), (4, "flag:syndicate_mine", "The Syndicate answers to you."),
    (4, "dead:mara", "Nobody is dead."), (4, "alive:mara", "Nobody is Mara, a survivor of Reset #4. Resets aren't accidents."),
    # after arc 5
    (5, "true", "Spawn burned. The orders were signed with your name."), (5, "flag:saved_ivy", "You pulled Ivy out of the fire."),
    (5, "dead:ivy", "Ivy died in the fire."), (5, "flag:asked_pell", "Pell always seems to know where you are."),
    # after arc 6
    (6, "flag:silas_believed", "Silas was framed too. You believed him."), (6, "flag:silas_dead", "You killed Silas. He was innocent."),
    (6, "flag:kael_partner", "Kael was the Puppeteer. You joined him."), (6, "flag:kael_spared", "Kael was the Puppeteer. You let him live."),
    (6, "dead:kael", "Kael was the Puppeteer. Kael is dead."), (6, "flag:pell_exiled", "Pell read every letter for Kael. You exiled him."),
    # after arc 7
    (7, "flag:fleet_sunk", "You sank the Fleet."), (7, "flag:fleet_joined", "The Fleet sails for you."), (7, "flag:fleet_peace", "You made peace between Brine and Sola."),
    # after arc 8
    (8, "flag:railgun_shared", "Tess built your railgun, and you shared the design."), (8, "flag:railgun_secret", "Tess built your railgun. Nobody else gets one."),
    (8, "flag:riven_met_1", "Riven appeared, wearing your own face."),
    # after arc 9
    (9, "flag:fired_ironvale", "You fired the orbital cannon on Ironvale."), (9, "flag:fired_sunreach", "You fired the orbital cannon on Sunreach."),
    (9, "flag:cannons_destroyed", "You destroyed the cannons."), (9, "flag:cannons_given", "You gave the cannons away."),
    # after arc 10
    (10, "true", "On the Night of Knives, everyone who didn't trust you came for you."), (10, "flag:draxis_loyal", "Draxis tested you, and now rides with you."),
    # after arc 11
    (11, "flag:lawman", "You wore the Mandate's badge."), (11, "flag:outlaw", "You fought the Mandate as an outlaw."),
    (11, "flag:odette_exposed", "Odette rigged the vote. You exposed her."), (11, "dead:corr", "Marshal Corr is dead."),
    # after arc 12
    (12, "true", "The Hollow Engine is silent. The world stopped shrinking."),
]


def data():
    return [{"arc": a, "if": c, "text": t} for a, c, t in R]
