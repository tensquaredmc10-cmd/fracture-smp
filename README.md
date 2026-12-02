# Fracture SMP

A 13-arc hardcore story + PvP mod for **Minecraft 1.21.1 (Fabric)**. Empires rise and fall, choices carry through the whole story, and you only get one life.

## Install
1. Install Fabric Loader for 1.21.1 and **Fabric API**.
2. Download the newest `fracture-smp-x.y.z.jar` from the **Releases** page (or the latest Actions run) and put it in `mods/`.
3. Make a new world (Hardcore recommended) and join. The story **starts by itself**: the Crossroads is built around world spawn (takes a minute or two), then Arc 1 begins.

## Commands
| Command | What it does |
| --- | --- |
| `/fracture start` | Begin the story here. This spot becomes spawn; all arcs are placed around it. |
| `/fracture status` | Arc, Fear / Renown / Crown, trust, deaths, lore pages, vault keys. |
| `/fracture dialogue` | Reopen the current dialogue if you closed it. |
| `/fracture choose <n>` | Pick a dialogue choice from chat. |
| `/fracture echo` | After your story ends: start a new life (New Game+). |
| `/fracture skip`, `/fracture arc <n>`, `/fracture reset` | Op only, for testing. |

## The map
Built from vanilla blocks around spawn as the story reaches each region (or when you travel within 400 blocks):
the **Crossroads** (walled Covenant capital, ~70 houses, keep, colosseum, market), **Ironvale**, **Sunreach**, **Fleet Haven**,
**the Mandate**, **the Forge** volcano, **the Ashlands**, **the Undervault**, **the Edge**, **the Hollow Waste**, eight hamlets, and roads with lanterns between them.
`config/fracture.properties`: `autoStart`, `buildSpeed` (blocks per tick, default 3500), `battleScale` (war army size, default 1.0).

## Wars
60 outnumbered battles across 12 wars (annihilate, survive, hold the point, capture the flag, kill the commander).
Only 6-12 enemies are on the field at once; the rest arrive as reinforcements. A red battle bar shows progress.

## Side quests
**252 side quests** from 15 quest givers (gold `[!]` over their heads; right-click them): a 30-rank Arena Ladder, bounties, deliveries,
gathering orders, exploration, 20 relic hunts, six 6-part faction chains and late-game Edge challenges. `/quests` shows progress; `/quests abandon <n>`.

## What's in it
- **13 arcs, 14 endings (4 secret)** driven by Trust, Fear, Renown, Crown and ~150 story flags.
- **Fighters that play like players**: same weapons, cooldowns, reach and armour; crits, strafing, shield-breaking axe swaps, pearl escapes and chases, mace dives, totem swaps and totem-pop punishes, potions, crossbows, tridents, TNT. They learn your habits; **Riven** copies your kit.
- **No crystal or anchor PvP** for anyone.
- **Redstone abilities found as hidden secrets**: Pearl Stasis Core, TNT Cart Launcher, Sculk Relays, Breach Rig, Handheld Railgun, Shulker Arsenal, Orbital Strike Remote, Nuke Strike.
- **One life**: death gives the *Fallen* ending; co-op players who die become spectators.

The story script lives in `tools/story_s*.py`; run `python3 tools/build_story.py` to regenerate the JSON.
