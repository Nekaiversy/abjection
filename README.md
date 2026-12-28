# <img src=".github/abjection.png" width="64" height="64" align="absmiddle" alt=""> Abjection

Abjection (formerly *Decaying Aftermath*) is a standalone **Minecraft 26.4.1 / Fabric** mod written for **Java 25**. It adds a deep medical, physiological, and psychological survival layer: localized body-part injuries, typed bleeding, interactive treatment procedures, vitals, defibrillators, depression/mood dynamics, and a post-mortem aftermath.

[Русская версия](README_RU.md)

**Downloads:** [All releases](https://github.com/Nekaiversy/abjection/releases) · [raiver builds](https://github.com/Nekaiversy/abjection/releases?q=raiver) · [neku builds](https://github.com/Nekaiversy/abjection/releases?q=neku) · [Latest stable (main)](https://github.com/Nekaiversy/abjection/releases/latest).


After death, players meet on a shared ash plain. Crouch to find the arch with the blue lantern. The clock in the upper right shows when you return. With `/modelifes` enabled, losing the last life triggers a cutscene and lets you fly through the Overworld as a spirit. [Configuring life mode and bringing players back](docs/LIVES.md)

## RAgDOLA and BLooDA

Use `/ragdoll` without operator permissions to fall, then press **Space** to try to get up. You need enough clearance, health and support. The camera retains your perspective. **F3+B** toggles the colored segment outlines. Hits always use the body segments. BLooDA uses existing player physiology, adds bleeding to mobs and synchronizes pools and footprints. Update both server and clients.

[Manual scenarios and physics limits](docs/RAGDOLA_MANUAL_RU.md) · [Anatomy profiles](docs/ANATOMY.md) · [Wounds and decals](docs/BLOODA.md)

## Backpack and controls

Survival players start with a backpack worn separately from chest armor. It unlocks 27 slots in addition to the nine hotbar positions. Death drops the loaded pack even with `keepInventory` enabled. Recover it or craft another with leather in both outer columns and string, an iron nugget and string down the middle.

- Press **E** and hover over a body part, label or organ. Lines connect each status label to its body part. The medical monitor sits on the left, crafting and recipes on the right.
- Hold **left click** on the torso and drag sideways or click **Turn to pack**. Scroll down for the rear view and up for the front. **Left click** the pack to toggle storage. **Right click** to remove it into a free hotbar position. Use the pack in hand or drag it from the hotbar onto the torso to equip it.
- Drag armor onto the body. Right click a body part to remove equipment. Use the arms for the offhand. The stone hotbar appears only inside the inventory. Scroll to rotate a held item.
- Drag supplies or tools onto the body to treat an injury in place. Hold **left click** on the bandage or pressure dressing roll and move it clockwise around the limb. Scrolling cannot wind the dressing. Press **Esc** to return to the body. Scroll to aim the spray and right click when the target is green. Align the blade with the guide and hold left click while sawing back and forth. Shift + scroll changes the joint before the first cut.
- At or above 150% of current carrying capacity, the pack has a 0.25% chance to tear each second and spill its contents.
- `/enableoldinventory` restores the previous layout with storage locked until a pack is worn. `/disableoldinventory` restores the 3D view. `/enable2dsystem` toggles the legacy procedures.

A critical injury makes both the affected area and its label flash red and white, even while the pointer is elsewhere. The right edge of the label shows wound and treatment icons. The head in the details panel uses the patient's skin during co-op care.

### G-Man’s briefcase

Use `/give @s abjection:gman_briefcase` with operator permissions or find it under **Tools & Utilities** in Creative. There is no recipe or loot drop. Right click with the case in hand to open it.

- Open the 3D inventory with **E**. In Creative or the legacy inventory, use **Sneak + Inventory** (default **Shift + E**). Drag the case from the hotbar onto a green target on your torso or the outside of either leg. Remove your backpack first if you want the back mount.
- Left click a worn case to open it. Right click to return it to a free hotbar slot. Rotate the character to reach the back.
- The arrows switch between pages of 45 slots. Advance past the last page to start a new one. The counter tracks the current and last pages. Each slot holds up to 1,000 matching items. Left click for a normal stack, right click for one item, or Shift-click for as much as fits. The case and its contents add no weight.
- Click the model in the case window to see the other side. Its storage is saved in the world. Copying an initialized case in Creative preserves its storage ID. Use a fresh item for independent storage.

GitHub Actions exercises the inventory in a generated world at GUI scales 2, 3 and 4.

## Features

- **Localized body model**: separate head, torso, arms, and legs with tissue integrity, fractures, burns, cold injuries, embedded foreign objects, and typed external/internal bleeding (capillary, venous, arterial).
- **Interactive treatment procedures**: bandaging, pressure dressings, splints, tourniquets, antiseptic sprays, local anesthetics, tweezers extraction, chest drains, blood/saline bags, syringes, and AED / manual defibrillators.
- **Fracture recovery**: about 2 minutes in active survival play with a splint, or 4 without, when the limb can heal. A tourniquet or severe complications can pause recovery. Hover the injured limb in the medical inventory to see its progress.
- **Vitals & physiology**: blood volume, oxygenation, red cells/plasma, pain, consciousness, energy, cardiac rhythm/arrest, hydration, nutrition, body temperature, encumbrance, and infection progression.
- **Functional anatomy**: inspect or select a body part to reveal its organs and muscles. Heart and lung damage affects circulation and oxygenation; the liver and kidneys affect clearance. Food passes through the stomach and intestines, with pancreatic function affecting digestion and fuel availability. Muscles tire under load and recover at rest.
- **Inventory mass**: items, equipment, cursor stacks and container contents have weight. A healthy strong character has a normal carrying capacity of 120 kg and can slowly carry 150–200 kg; twice the current capacity prevents movement. Injuries and muscle fatigue reduce capacity. A stack of cobblestone weighs 48 kg. These are portable game material units, with compressed physiological time, rather than literal cubic metres of stone or clinical measurements.
- **Mental health and the afterlife.** The mod tracks mood and supports several types of depression and treatment. Dying at −100 mood drains the color from the plain and brings back memories.
- **Survival feedback**: every vanilla food has a palatability rating, including golden apples, honey, chorus fruit and suspicious stew. Food from other mods is estimated from its item ID words, then from nutrition and saturation when its type is unknown. Repetition counts matching items among the last 12 meals within 15 minutes; nutrition at 30% or lower overrides refusal. See the [complete food table and rules](docs/FOOD_PALATABILITY.md) (Russian). Characters sometimes speak directly to the player. Sprinting uses medical reserves; heat, exhaustion, low oxygen, and depression alter the world image without blurring the HUD.
- **Dark nights.** Overworld skylight gradually fades after sunset. Torches and night vision still work.
- **Critical injuries.** A body part flashes red and white with a centered `!!!` when its tissue, muscle or an organ reaches 30% condition or less. Hover over it in your inventory or a patient's view to identify the injury. The alert also covers severe bleeding, burns, infection and critical heart or lung problems.
- **Consciousness.** Falling consciousness blurs and distorts the world, with longer periods of darkness at lower levels. A fatal countdown shows its cause above the ring and ends as soon as the danger clears. During a faint, the ring tracks recovery.
- **Fictional lobotomy kit**: craft it from an echo shard, a copper ingot and redstone, then apply it to the head in the medical inventory. It clears current depression once, at the cost of reduced neural function for that life. It does not prevent future depression.

## Requirements

Co-op friends, queued requests, and 33 separate inventory and treatment permissions:
[controls and consent rules (Russian)](docs/COOP.md).

- Minecraft 26.4.1
- Fabric Loader 0.20.1 or newer
- Fabric API for Minecraft 26.4.1
- Java 25

The client and server should use the same mod version.


## Build

To use the depression overlay from your installed copy of Casualties Unknown, install `UnityPy==1.25.4` and run `python tools/import_cu_depression.py <CasualtiesUnknown_Data> <resourcepacks/abjection-cu-depression.zip>`. Enable the pack in Minecraft. The pack reads the original texture, preserves the Unity material and shader as raw data, and uses a GLSL port for rendering. The copied files are not shipped in the public JAR.

GitHub Actions builds and tests the `raiver` branch. Download the JAR from [Abjection prereleases](https://github.com/Nekaiversy/abjection/releases?q=raiver).

## Contributing

1. Fork the repository and create a focused branch.
2. Make the smallest change that solves the issue.
3. Describe the scenarios to exercise in GitHub Actions.
4. Open a pull request with a short description of the change and how it was tested.

Please do not commit generated files, build output, or private assets.

## License and assets

The source code is licensed under the [MIT License](LICENSE).

Some textures, icons, sounds, and other materials come from **Casualties Unknown** and remain the property of **Orsoniks**. Those assets are not covered by the MIT License.

## Push and releases

For `raiver`, the private CI repository checks out the full commit SHA on GitHub-hosted runners. It builds the mod, runs JUnit and release policy tests, and exercises the client on OpenGL and Vulkan. Once these checks pass, we publish the JAR here under `raiver/v<VERSION>-<full SHA>`.

The `main` and `neku` branches use their own CI. Development JAR names include the branch and short commit SHA.

GitHub Releases is shared by all branches. New release titles begin with `[main]`, `[neku]`, or `[raiver]`; development build titles also include the short commit SHA. Open **All releases** or a branch link above to find development prereleases: **Latest** points to the stable `main` release.

The stable release workflow runs only when `VERSION` changes on `main`. It builds the mod and publishes the JAR to GitHub Releases. Use a new unused semantic version in `VERSION` for each stable release.

## CU defibrillators (0.4.22)

The old symbol puzzle and three rhythm locks are removed. Original CU electrode dragging, dial, charge/shock buttons, art, numeric font and audio are ported. LMB interacts with the inertial hand; RMB/Esc exits. Update both client and server. See [port notes](docs/CU_DEFIBRILLATORS_0.4.22.md) for verified source bindings and explicit adaptations.
