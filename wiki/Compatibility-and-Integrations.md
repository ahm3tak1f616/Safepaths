# Compatibility

## The Roads More Travelled (TRMT)

The Roads More Travelled (`trmt` **0.6+**) is optional on both Forge 1.20.1 and NeoForge 1.21.1. When TRMT 0.6+ is installed (older TRMT builds without `PathSpeedBuff` are ignored safely):

- Safepaths disables its own footstep counting, path conversion, and decay so TRMT owns all terrain erosion and recovery. Pre-existing `safepaths_memory.dat` records are cleared when those blocks are broken, replaced, exploded, or moved by pistons without creating new save files.
- Road speed bonuses stay unified without stacking: the higher active bonus between TRMT (`trmt:path_speed_buff`) and Safepaths (`safepaths:path_speed`) wins, and only one modifier is kept active at a time.
- TRMT's 3-tier speed bonuses (+8% / +16% / +25% by default on wide eroded paths) also apply to mobs, villagers, and MineColonies citizens.
- **Path creators & colonists:** Adult non-player entities in `#safepaths:path_creators` (and not in `#safepaths:path_blocked`), including MineColonies citizens, visitors, and mercenaries, erode and refresh TRMT paths using TRMT's single-block mob rules and `config/trmt.json` settings (`erosionMultipliers.player * freeRoaming`). MineColonies permissions, `#safepaths:cannot_become_path`, and `trmt:lightness` are respected, and entities that are leashed, ridden by a player, or already listed in TRMT's `erosionMobWhitelist` are skipped to prevent double counting.
- **Mixed-road width detection:** When an eroded block sits next to Safepaths roads (`dirt_path`, `gravel`, `#safepaths:is_path`, or positive-speed custom roads), those neighbors count toward TRMT's 3×3×3 width gate (`density >= 0.6`) while tier depth still comes only from the eroded blocks. Isolated 1-wide eroded trails remain unboosted.
- `enableSpeedBoost`, `#safepaths:no_speed_boost`, and Safepaths' water/lava/elytra/flight/spectator/passenger/fall safety rules apply to both modifiers. An explicit self-mapping with `@ 0` on an eroded block suppresses its TRMT bonus.
- Custom conversion rules act as speed-only roads without converting blocks. `/safepaths inspect` and the Config GUI show TRMT status, Creation and Decay controls appear greyed out with TRMT notices, and resetting defaults in TRMT mode preserves those saved Creation/Decay values.
- **Datapack note:** Do not add `trmt:eroded_*` blocks to `#safepaths:is_path`; doing so overrides TRMT's width gate and tier scaling with Safepaths' flat road speed.
- **Removing TRMT:** Always run `/trmt convert-to-vanilla confirm` before removing TRMT from an existing world, or Minecraft will replace eroded blocks with air. Removing Safepaths leaves TRMT worlds untouched.

TRMT handles its own erosion on vanilla terrain (grass, dirt, sand, snow, leaves, and configured vegetation). It does not check MineColonies colony claims, while MineColonies blocks, farmland, and block entities remain untouched and MineColonies citizens still gain TRMT path speed bonuses.

## MineColonies

MineColonies is optional. Citizens, visitors, and mercenaries are included as path creators when their entity types are installed. They can receive road speed bonuses, and Safepaths adds `#safepaths:is_path` plus deeply eroded TRMT blocks (`trmt:eroded_dirt`, `trmt:eroded_coarse_dirt`) to `#minecolonies:pathblocks` so citizens prefer established paths when pathfinding.

On claimed ground, players need break and place permissions to create or refresh paths. Civilian path creators must belong to the colony that owns the ground. Decay checks the recorded creator's permissions or colony ownership. Revoked permissions or a change of ownership can pause restoration.

Farmland, block entities, and blocks with a `minecolonies` ID are protected from trampling. Entities in `#safepaths:path_blocked` (including MineColonies raiders and camp raiders) do not create paths.

## Included biome conversions

Defaults cover the following block IDs when both source and target exist in the installed mods. Rules for unavailable IDs remain listed in the editor but are inactive until both blocks are installed and the rule is safe.

| Mod | Ground | Path |
| --- | --- | --- |
| Oh The Biomes We've Gone | `lush_grass_block`, `lush_dirt` | `lush_dirt_path` |
| Oh The Biomes We've Gone | `sandy_dirt` | `sandy_dirt_path` |
| Biomes O' Plenty | `origin_grass_block` | `minecraft:dirt_path` |
| Regions Unexplored | `peat_grass_block`, `peat_dirt` | `peat_dirt_path` |
| Regions Unexplored | `silt_grass_block`, `silt_dirt` | `silt_dirt_path` |
| Regions Unexplored | `chalk_grass_block`, `chalk_dirt` | `chalk_dirt_path` |

Use companion mod versions for the same Minecraft version and loader. These defaults do not guarantee that every listed biome mod provides the same blocks on both editions.

## Other terrain mods

Terrain mods that place supported vanilla ground, including Terralith and Geophilic, use those ground rules. Other blocks need a conversion or a pathable tag; a soil-like name alone does not make a block eligible.

A modded shovel action is not automatically discovered. Safepaths reads Minecraft's shovel conversion table, then converts remaining blocks in `#safepaths:can_become_path` to dirt paths. Add an explicit rule when needed.

[Conversion editor](In-Game-Configuration-and-GUI) · [Datapack tags](Block-and-Entity-Tags)
