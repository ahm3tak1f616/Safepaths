# Safepaths

![A golden path winds across a grassy island toward subtle timber-framed settlement silhouettes.](https://raw.githubusercontent.com/ahm3tak1f616/Safepaths/main/docs/assets/safepaths-banner-2.5.png)

Let journeys shape the world: footsteps form paths, roads speed up travel, and unused trails return to nature. Customize your paths and pace, with optional MineColonies support for citizen-made paths that respect colony permissions.

[![CurseForge](https://img.shields.io/badge/CurseForge-Download-F16436?style=for-the-badge&logo=curseforge&logoColor=white)](https://www.curseforge.com/minecraft/mc-mods/safepaths) [![Modrinth](https://img.shields.io/badge/Modrinth-Download-1BD96A?style=for-the-badge&logo=modrinth&logoColor=white)](https://modrinth.com/mod/safepaths) [![DevStand](https://www.devstand.com/xenotokens/badge.svg)](https://www.devstand.com/safepaths) [![GitHub Releases](https://img.shields.io/badge/GitHub-Releases-24292F?style=for-the-badge&logo=github&logoColor=white)](https://github.com/ahm3tak1f616/Safepaths/releases)

[Install](#install) · [Settings](#settings) · [Compatibility](#compatibility) · [Wiki](https://github.com/ahm3tak1f616/Safepaths/wiki)

> 🔊 **Playing with MineColonies?** Pair Safepaths with my companion mod, **AmbientColony** — positional client-side soundscapes for 52 buildings, belfry bells, and living town ambience with zero server overhead. ([CurseForge](https://www.curseforge.com/minecraft/mc-mods/ambientcolony) · [Modrinth](https://modrinth.com/mod/ambientcolony))

| 👣 Trails shaped by your journeys                                                                                                                                                                                                                                             | ⚡ Roads that reward the journey                                                                                                                                                                                                                         |
| ----------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| The routes you walk become part of the landscape. Grass, dirt, sand, and other supported ground turn into paths after repeated use — <strong>20 passes within one Minecraft day</strong> by default. Want to keep a patch untouched? Enable ground protection while sneaking. | Enjoy a <strong>20% road speed bonus</strong> by default, or set a different bonus for each conversion. Grass and sand can lead to the same path block while keeping their own bonuses. Add permanent roads from your favorite building materials, too. |
| <strong>🌿 Let nature take the path back</strong>                                                                                                                                                                                                                             | <strong>🏘️ At home in your colony</strong>                                                                                                                                                                                                             |
| Unused tracked paths return to their original terrain after <strong>three Minecraft days</strong> by default. Creation and decay have separate switches, so you choose how the landscape changes. Placed and shovel-made paths are not automatically given a decay timer.     | MineColonies citizens can form paths as they travel. Colony permissions apply, and farmland, inventories, and MineColonies blocks are protected. <strong>MineColonies is optional</strong> — Safepaths also works on its own.                           |

## New in 2.5

*   **Make each route your own:** speed bonuses per conversion, separate creation and decay controls, and optional protection while sneaking or in Creative mode.
*   **Choose blocks visually:** compact settings tabs, source-to-road previews, and a searchable inventory-style block picker.
*   **Keep changes together:** the main **Done** saves settings and conversions; **Cancel** discards the whole draft.
*   **Refined in 2.5.1:** `#safepaths:no_speed_boost` entity exemptions, tag-driven road and terrain detection, NeoForge server-list compatibility, and reduced server-tick overhead.

## Install

Choose the jar that matches **both** your Minecraft version and loader:

| Minecraft               | Loader             | Java | File ending                       | Status    |
| ----------------------- | ------------------ | ---- | --------------------------------- | --------- |
| <strong>1.21.1</strong> | NeoForge 21.1.235+ | 21   | <code>-1.21.1-neoforge.jar</code> | Available |
| <strong>1.20.1</strong> | Forge 47.3.0+      | 17   | <code>-1.20.1-forge.jar</code>    | Available |

1.  Install **NeoForge 21.1.235+** (Minecraft **1.21.1**) or **Forge 47.3.0+** (Minecraft **1.20.1**).
2.  Drop the matching JAR (e.g., `safepaths-2.5.1-1.21.1-neoforge.jar` or `safepaths-2.5.1-1.20.1-forge.jar`) into your instance's `mods/` folder.
3.  Launch the game and walk a short route back and forth to try it.

**Playing on a server?** Install Safepaths on the server. Clients do not need it to use the paths or speed bonus. Settings are controlled by the server owner.

**Updating to 2.5.1?** Back up your world and replace the previous Safepaths jar. Keep only one installed version. Existing configs and path records remain supported; conversion entries without `@ speed` keep using the global bonus.

## Settings

Open **Mods → Safepaths → Config**. Choose **Creation**, **Decay**, or **Speed**, then open **Block Conversions…** to edit your ground and road choices.

*   **Your roads, your pace:** Enter `12.5` or `12,5` for a +12.5% bonus. Leave a rule's speed empty to use the global bonus, or enter `0` for no bonus. Time values show their tick unit beside the field.
*   **Permanent roads:** Choose the same block for source and road. Gravel already works this way by default. Missing-mod rules stay in your list as inactive entries.
*   **Inspect command:** Operators can use `/safepaths inspect` to see progress, the selected speed, decay, and protection status. The command and its messages also work for clients without Safepaths installed.

[All settings](https://github.com/ahm3tak1f616/Safepaths/wiki/Configuration-Guide) · [Conversion editor](https://github.com/ahm3tak1f616/Safepaths/wiki/In-Game-Configuration-and-GUI) · [Inspect command](https://github.com/ahm3tak1f616/Safepaths/wiki/Inspect-Command)

## Compatibility

Safepaths works on its own. These integrations are optional:

| Mod                                       | Status   | Notes                                                  |
| ----------------------------------------- | -------- | ------------------------------------------------------ |
| <strong>MineColonies</strong>             | Optional | Citizen-made paths and colony permission checks.       |
| <strong>Oh The Biomes We've Gone</strong> | Optional | Default conversions for selected lush and sandy soils. |
| <strong>Biomes O' Plenty</strong>         | Optional | Default conversion for origin grass.                   |
| <strong>Regions Unexplored</strong>       | Optional | Default conversions for peat, silt, and chalk soils.   |

Other soils and road materials can be added through the conversion editor or [datapack tags](https://github.com/ahm3tak1f616/Safepaths/wiki/Block-and-Entity-Tags). Each optional mod must match your Minecraft version and loader.

## Help and support

**[Report a bug](https://github.com/ahm3tak1f616/Safepaths/issues)** with your Minecraft, loader, and Safepaths versions, reproduction steps, and a relevant log or screenshot.

[Wiki](https://github.com/ahm3tak1f616/Safepaths/wiki) · [Changelog](https://github.com/ahm3tak1f616/Safepaths/blob/main/CHANGELOG.md) · [Support development on Patreon](https://www.patreon.com/ahmetakif616)

**Modpacks are welcome with credit.** Mod code is licensed under the **GNU GPLv3** ([LICENSE](https://github.com/ahm3tak1f616/Safepaths/blob/main/LICENSE)).

## Development

### Build from source

Install **JDK 17 and JDK 21**, and run the root wrapper with **Java 21**. Set the root Gradle JVM to Java 21. The build selects Java 17 for Forge and Java 21 for NeoForge.

**Windows / PowerShell**

```powershell
git clone https://github.com/ahm3tak1f616/Safepaths.git
cd Safepaths
.\gradlew.bat build --console=plain
```

**Linux / macOS**

```bash
git clone https://github.com/ahm3tak1f616/Safepaths.git
cd Safepaths
./gradlew build --console=plain
```

The first build downloads Minecraft and the development dependencies. `build` compiles both editions, verifies the jars, and puts the **two production downloads** in the root `build/libs/`:

```text
build/libs/
├── safepaths-2.5.1-1.20.1-forge.jar
└── safepaths-2.5.1-1.21.1-neoforge.jar
```

Use these jars in Minecraft. An edition's `-sources.jar` or `-javadoc.jar` is a developer artifact, not an installable mod.

<details>
<summary><strong>More build commands</strong></summary>

Run from the repository root. On Linux and macOS, replace `.\gradlew.bat` with `./gradlew`.

```powershell
# Run GameTests for both editions
.\gradlew.bat test --console=plain

# Build only one edition; output stays in that edition's build/libs/
.\gradlew.bat buildForge --console=plain
.\gradlew.bat buildNeoForge --console=plain

# Test both editions without the optional MineColonies runtime
.\gradlew.bat test -PwithoutMineColonies --console=plain

# Show detailed Gradle deprecation warnings
.\gradlew.bat build --warning-mode=all --console=plain

# Enable detailed Minecraft and loader logs for GameTests
.\gradlew.bat test -PmodLogLevel=debug --console=plain
```

</details>

**Where to edit:** shared behavior, screens, tests, and resources live in `common/`. Loader events, config specs, and API adapters live in `forge-1.20.1/` and `neoforge-1.21.1/`. Both are maintained on `main`, with one `mod_version` in the root `gradle.properties`.

[Development guide](docs/DEVELOPMENT.md)
