# Changelog

## 3.0.0 — 2026-12-20

### Added

- Optional compatibility with **The Roads More Travelled (TRMT)** (`trmt` 0.6+) on both Forge 1.20.1 and NeoForge 1.21.1, with a safe runtime API probe so older/incompatible TRMT builds do not crash.
- Unified road speed handling when TRMT is installed: TRMT's 3-tier graduated speed bonuses on wide eroded paths are preserved and extended to non-player living entities (mobs, villagers, and MineColonies citizens), while Safepaths road bonuses, `#safepaths:no_speed_boost`, `enableSpeedBoost`, and water/lava/elytra/flight/spectator/passenger/fall safety checks apply across both mods without stacking modifiers.
- Combined 3×3×3 mixed-road width detection so adjacent Safepaths roads (`dirt_path`, `gravel`, `#safepaths:is_path`, positive-speed custom roads) count toward TRMT's width gate while keeping TRMT tier depth tied to eroded blocks and leaving isolated 1-wide trails unboosted.
- Optional `#minecolonies:pathblocks` tag adding `#safepaths:is_path`, `trmt:eroded_dirt`, and `trmt:eroded_coarse_dirt` so MineColonies citizens prefer established paths.
- Non-player `#safepaths:path_creators` erosion bridge in TRMT mode: adult citizens/path creators (outside `#safepaths:path_blocked`) erode and refresh TRMT paths using TRMT's single-block mob rules while respecting MineColonies permissions, `#safepaths:cannot_become_path`, `trmt:lightness`, and avoiding double counting with TRMT's `erosionMobWhitelist` or leashed mobs.
- TRMT-aware Config GUI banners and tooltips, greyed-out Creation and Decay controls while TRMT is active, default-reset preservation for disabled Creation/Decay values, dimmed unused source sides in the conversions list, and TRMT status/speed output in `/safepaths inspect`, with translations in all nine supported languages.
- Runtime GameTest suite covering TRMT compatibility (`-PwithTrmt`).

### Changed

- When TRMT is loaded, Safepaths disables its own footstep counting, block conversion, and decay maintenance so TRMT manages all terrain erosion and recovery, while clearing stale records from an existing `safepaths_memory.dat` on break/place/explosion/piston without creating new files.

### Upgrade notes

Existing configuration files and saved path records remain compatible with no new TOML keys. Installing **TRMT 0.6+** automatically enables TRMT compatibility mode; if you later remove TRMT from an existing world, run `/trmt convert-to-vanilla confirm` first so eroded blocks do not turn into air. Back up your world before updating.

## 2.5.2 — 2026-12-18

### Fixed

- Footsteps converting ground beneath rails, redstone components, torches, signs, banners, carpets, pressure plates, levers, buttons, doors, and other surface blocks that require firm ground support, preventing them from popping off as items.
- Footsteps trampling planted saplings, crops, sweet berry bushes, nether wart, solid bushes, blocks with block-entity data (such as modded functional flowers), and MineColonies blocks above terrain (including construction tape).
- Footsteps breaking multi-layer snow (`2+` layers) or converting submerged riverbeds and lakebeds under water, lava, seagrass, or waterlogged blocks into dry dirt paths.
- Ledge blocks converting into non-full paths when a ladder, wall torch, redstone wall torch, tripwire hook, wall lever, or wall button is mounted on their side face.
- Tracked custom full-block roads decaying back to original terrain underneath newly built structures or surface blocks.
- Unconvertible blocks accumulating wasted trample progress and `/safepaths inspect` reporting them as ready for footsteps.
- The `verifyDescriptions` build check after the README banner switched to Markdown image syntax.

### Upgrade notes

Existing configuration files and saved path records remain compatible. Plain ground, short grass, wildflowers, single-layer snow, and open fence gates continue to form paths as before. Back up your world before updating.

## 2.5.1 — 2026-12-08

### Added

- An option (`creativePlayersCreatePaths`) to control whether players in Creative mode add new construction passes, with translations in all nine supported languages and status reporting in `/safepaths inspect`.
- The `#safepaths:no_speed_boost` entity-type tag to exclude selected entities from road speed bonuses.
- A default conversion for red sand, optional modded path entries in `#safepaths:is_path`, and MineColonies raider entries in `#safepaths:path_blocked`.

### Changed

- Replaced block- and entity-name substring fallbacks with tag, conversion-rule, and `FarmBlock` checks so untagged blocks cannot match by name alone while blocks in `#safepaths:can_become_path` still fall back to dirt paths.
- Logged malformed, unsafe, and duplicate conversion rules on configuration load while keeping missing optional-mod entries quiet at default log levels.
- Cached road-block lookups with automatic refresh on datapack reloads, precomputed block-picker search metadata, and omitted redundant legacy fields when saving new path records.
- Reduced server-tick overhead and per-tick allocations across entity road checks and loaded-chunk decay maintenance (in NeoForge 1.21.1 JFR benchmark: -42.6% off-road entity ticks, -24.5% on-road entity ticks, -28.9% overall).

### Fixed

- NeoForge's server-list compatibility check (`displayTest`) so unmodded clients are not marked incompatible with servers running Safepaths.
- Generated-resource cache exclusion in the NeoForge build and dynamic plugin and manifest-timestamp variance in the Forge build.

### Upgrade notes

Existing configuration files and saved path records remain compatible. Creative mode path creation stays enabled by default, and `#safepaths:no_speed_boost` starts empty. Back up your world before updating.

## 2.5.0 — 2026-11-11

### Added

- Optional speed bonuses per conversion, including permanent roads. Rules without a speed keep using the global bonus.
- Separate creation and decay switches, plus an option to prevent path creation while sneaking.
- The operator command `/safepaths inspect [x y z]` to explain progress, road speed, decay, and protection checks.

### Changed

- Rebuilt settings into compact creation, decay, and speed tabs, with aligned controls, visible units, source-to-road previews, and an inventory-style searchable block picker.
- Made speed fields numeric only, with percentages and inherited bonuses shown beside them. Decimal input accepts a dot or comma.
- Combined settings and conversions in one draft: the main Done saves both, while Cancel discards both. Defaults come from the config specification and wait for confirmation and saving.
- Explained unsafe or conflicting rules in the editor while preserving inventory and farmland protections.
- Improved configuration labels, conversion-editor help, translations in all nine supported languages, and installation instructions.
- Unified the version and release process for the Forge 1.20.1 and NeoForge 1.21.1 downloads.
- Updated the mod icon, banner, shared project descriptions, and wiki guides for 2.5.0.

### Fixed

- Mud and moss being marked pathable without a working default conversion.
- The configured speed value changing when opening and saving the configuration screens.
- Forge's server-list compatibility check for servers where clients do not need Safepaths installed.
- Shifting tab positions and unreadable block names when translations are missing.
- Incomplete editor inputs being lost across resizing. Rules for optional mods that are not installed remain listed as inactive.

### Upgrade notes

Existing conversion entries without a speed keep inheriting the global bonus. Existing configuration files and path records remain supported. Back up your world before updating.

## 2.0.2 — 2026-10-28

- Prevented sand and gravel from falling away when a path restores unsupported terrain, including roads over water. Existing holes are not rebuilt.
- Rejected unsafe conversion targets and protected blocks with inventories or other block-entity data.
- Cleared stale path records after block replacements and piston movement.
- Preserved original block properties and creator permissions when saving paths.
- Applied MineColonies permissions to path creation and decay.
- Fixed conflicting conversion rules and removed decay records when a road becomes speed-only.
- Preserved unsaved speed and search inputs when resizing the editor or returning from a confirmation.
- Showed server configuration instructions to multiplayer clients instead of editing local settings.
- Stopped jumping in place and creative flight from adding footsteps on the same block.

Existing configurations and older path saves remain compatible. Back up your world before updating.

## 2.0.1 — 2026-10-07

- Fixed ground detection on dirt paths and mud.
- Preserved path records in unloaded chunks until they can be processed again.
- Made explicit conversions take priority over speed-only road rules.
- Fixed speed-only blocks being converted through fallback rules.
- Added support for comma decimal input in the conversion editor.
- Fixed palette selection when clicking conversion fields.
- Improved handling of incomplete path save data.

## 2.0.0 — 2026-09-30

- Added permanent speed roads by mapping a block to itself.
- Made gravel a speed-only road by default.
- Added conversion defaults for selected blocks from Oh The Biomes We've Gone, Biomes O' Plenty, and Regions Unexplored.
- Fixed duplicate conversion handling and cleaned up unused path records.
- Fixed a configuration-screen tooltip error.

## 1.3.0 — 2026-09-30

- Added the visual block-conversion editor.
- Added default terrain conversion rules and the `safepaths:is_path` tag.
- Restored the saved original ground when unused paths decay.

## 1.2.0 — 2026-09-29

- Added translations for nine languages.
- Reduced speed changes at path edges and small gaps.
- Improved path activity refreshes and road detection beneath entities.
- Stopped storing the temporary road speed bonus in entity saves.

## 1.1.0 — 2026-07-17

- Updated the license and modpack permissions.
- Improved footstep tracking and memory use.

## 1.0.2 — 2026-07-14

- Added the configuration menu and MineColonies support.
- Saved path progress and decay state across restarts.
- Added farmland protection and improved path-memory cleanup.

## 1.0.1 — 2026-07-07

- Moved decay processing to level ticks to avoid loading chunks for path updates.

## 1.0.0 — 2026-07-06

- Initial release for Minecraft 1.21.1 NeoForge.
