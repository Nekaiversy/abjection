# <img src=".github/abjection.png" width="64" height="64" align="absmiddle" alt=""> Abjection

[По-русски](README_RU.md) · [Download for Minecraft 26.4.1](https://github.com/Nekaiversy/abjection/releases/latest) · [All releases](https://github.com/Nekaiversy/abjection/releases)

Abjection is a Fabric survival mod for Minecraft. Injuries affect individual body parts and organs. Treat wounds, monitor vital signs and help other players recover.

## Installation

Use **Minecraft 26.4.1**, **Java 25** and **Fabric Loader 0.20.1 or newer**. Put [Fabric API](https://modrinth.com/mod/fabric-api) for this game version and one Abjection JAR in `mods/`. Use the same Abjection build on the server and all clients.

Abjection works on its own. The optional 18+ content is available separately in [**NSFW|Addon**](https://github.com/Nekaiversy/nsfwaddon) by Nekaiversy. [Latest addon release](https://github.com/Nekaiversy/nsfwaddon/releases/latest)

## Getting started

- Press **E** to check your injuries and vital signs. Drag a medical item onto an injured body part to treat it.
- Aim at a nearby player and press **E** to examine them with their permission. [Co-op settings](docs/COOP.md)
- Your backpack adds 27 slots. With `keepInventory` enabled, your backpack and its contents return when you respawn. With it disabled, they drop where you die.
- TaCZ Fabric 1.1.8 can use matching rounds from your equipped backpack and all pages of the G-Man briefcases you carry.
- After death, crouch on the ash plain to find the lantern. [Life mode and revival](docs/LIVES.md)

## Commands

Use `/abjection status` to check your condition and `/suicide` to end your character’s life. Only operators can use `/heal`.

Only operators with permission level 2 or higher can target another player. Examples include `/heal Alex`, `/suicide Alex`, `/abjection status Alex` and `/abjection set energy 80 Alex`. You can also put the name first, as in `/abjection Alex set energy 80`. Use `/abjection Alex` to check Alex’s condition.

[Server configuration example](docs/SURVIVAL_CONFIG_EXAMPLE.json) · [Source code license (MIT)](LICENSE)

Textures, icons, sounds and other assets from *Casualties Unknown* belong to Orsoniks and fall outside the MIT license.
