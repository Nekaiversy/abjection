# <img src=".github/abjection.png" width="48" height="48" align="absmiddle" alt=""> Abjection

[По-русски](README_RU.md) · [Download builds for Minecraft 26.4.1](https://github.com/Nekaiversy/abjection/releases?q=neku)

Abjection is a Fabric survival mod for Minecraft. Injuries affect individual body parts and organs. Diagnose wounds, treat other players, and manage blood loss, pain, fatigue and mental health.

## Installation

Use **Minecraft 26.4.1**, **Java 25**, **Fabric Loader 0.20.1 or newer** and [Fabric API](https://modrinth.com/mod/fabric-api) for the same game version. Put Fabric API and one Abjection JAR in `mods/`. On a server, everyone needs the same Abjection build.

## Playing

- Press **E** to inspect injuries and vital signs. Drag a medical supply onto the injured area to start treatment.
- Aim at a nearby player and press **E** to examine them. [Co-op permissions](docs/COOP.md)
- Your backpack holds 27 extra slots. It drops with its contents when you die, even with `keepInventory`.
- After death, crouch to find the lantern on the ash plain. The clock shows when you return. [Life mode and revival](docs/LIVES.md)

## Playing on neku

- **Voices and breathing.** Exertion, low oxygen and injuries trigger spatial voice cues. The voice follows the player's UUID, with a female voice available in sound settings. The field of view follows the breathing cycle.
- **Combat confidence.** Defeating hostile mobs temporarily improves mood. Night victories in darkness gradually overcome nyctophobia. Light and enclosed rooms with no monsters inside prevent darkness stress. Walls, windows and closed doors keep monsters outside from causing fear. Injuries slow progress, which persists across deaths.
- **Medical hand.** Cursor position controls hand tilt. Shift + scroll adjusts wrist rotation in the legacy inventory and during treatment. During 3D amputation, use Shift + middle drag to rotate the wrist.

## Optional addon

[**NSFW|Addon**](https://github.com/Nekaiversy/nsfwaddon) is Nekaiversy’s separate 18+ addon. Abjection works on its own. Starting with this build, the addon’s content is available only when you install it.

## Configuration

Server settings are in `config/decaying-aftermath-survival.json`. See the [example configuration](docs/SURVIVAL_CONFIG_EXAMPLE.json) and [MIT license](LICENSE).

## Build and test

Run `./gradlew build` or `.\gradlew.bat build` on Windows. The JAR appears in `build/libs/`.
Run `./gradlew -PbackpackClientTest runClientGameTest` to check inventory, anatomy and the afterlife. Use `./gradlew -PbloodRagClientTest runClientGameTest` for BLooDA and RAgDOLA.
After checks pass, GitHub publishes a `neku` prerelease with the short commit hash in the file name.

## License and assets

The source code is licensed under the [MIT License](LICENSE).

Some textures, icons, sounds, and other materials come from **Casualties Unknown** and remain the property of **Orsoniks**. Those assets are not covered by the MIT License.
