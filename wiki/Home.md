# Safepaths 3.0.0

Let journeys shape the world: footsteps form paths, roads speed up travel, and unused trails return to nature. Customize your paths and pace, with optional MineColonies support for citizen-made paths that respect colony permissions.

Supports **Minecraft 1.21.1 with NeoForge** and **Minecraft 1.20.1 with Forge**. Choose the download for your version and loader.

**Version note:** these guides describe **3.0.0**. Optional TRMT 0.6+ integration requires 3.0.0+; the separate switches, sneaking/Creative options, and per-rule speed suffix require 2.5.x+. Check your installed version and the [published releases](https://github.com/ahm3tak1f616/Safepaths/releases) before using the examples.

## New in 3.0

- Optional compatibility with **The Roads More Travelled (TRMT) 0.6+** on Forge 1.20.1 and NeoForge 1.21.1: TRMT handles erosion and recovery while Safepaths bridges `#safepaths:path_creators` (including MineColonies citizens) to TRMT erosion with permission checks and unifies non-stacking road speed bonuses across players, mobs, villagers, and MineColonies citizens.
- Combined 3×3×3 mixed-road width detection when TRMT is installed, keeping TRMT tier depth tied to eroded blocks and isolated 1-wide trails unboosted.
- Optional `#minecolonies:pathblocks` tag adding `#safepaths:is_path`, `trmt:eroded_dirt`, and `trmt:eroded_coarse_dirt` so citizens prefer established paths.
- TRMT-aware Config GUI (greyed-out Creation and Decay controls, banners, tooltips, and dimmed conversion sources) and `/safepaths inspect` output across all nine languages.

## Guides

- [Getting started](Getting-Started): installation, defaults, and updating.
- [Path creation and decay](Core-Mechanics): footsteps, timing, switches, and protected blocks.
- [Road speed](Speed-Boosts-and-Roadways): global and per-conversion bonuses, shared targets, and permanent roads.
- [Settings and conversion editor](In-Game-Configuration-and-GUI): tabs, block selection, validation, and saving.
- [Configuration](Configuration-Guide): all settings, ranges, and TOML examples.
- [Inspect command](Inspect-Command): diagnose a block without installing Safepaths on the client.
- [Datapack tags](Block-and-Entity-Tags): custom ground, road, and entity tags.
- [Compatibility](Compatibility-and-Integrations): TRMT, MineColonies, and modded soils.
- [Troubleshooting](FAQ-and-Troubleshooting): common questions and bug reports.

[CurseForge](https://www.curseforge.com/minecraft/mc-mods/safepaths) · [Modrinth](https://modrinth.com/mod/safepaths) · [Changelog](https://github.com/ahm3tak1f616/Safepaths/blob/main/CHANGELOG.md)
