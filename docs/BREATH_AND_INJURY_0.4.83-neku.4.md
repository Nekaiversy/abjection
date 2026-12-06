# Breathing vision and injury voices — 0.4.83-neku.4

Survival pixelization now eases in and out, including crossfades between adjacent
pixel grids. Ordinary air loss uses fine pixels up to 4 reference pixels; the
existing 9-pixel/strong-blur effect is reserved for the final 2% of vanilla air
or medical oxygen below 5%. Heat and exhaustion can still cause their own strong
effect. Disconnect, respawn and presentation resets discard previous lens state.

The server sends the selected voice clip's phase and full duration to its owner.
The visual follows the actual inhale/exhale sequence; there is no independent
breathing oscillator or duplicate client audio playback. Other players hear the
same spatial sound through Minecraft's normal sound packet.

Breathing and injury reactions use the same UUID voice selection and playback
lane. The existing gender preference applies to both. Injury clips retain their
full duration, including the longest 666-tick clip. A stronger pending reaction
waits for the current clip to finish, and healing clears pending reactions without
allowing a second voice to overlap a sound already broadcast.

- A hit entering unconsciousness, Last Standing, dying, cardiac arrest, condition
  at or below 20%, or brain health at or below 15% selects IncapacitatedPain.
  Amputation also selects it. Already critical players do not restart the same
  long reaction on every small hit.
- Lava, a fire hit of at least 4 damage, a new critical burn state, or at least
  6 direct IN_FIRE damage within 80 ticks selects BurnDeath. ON_FIRE damage does
  not add to direct exposure or erase interleaved direct-fire hits.
- Other fire damage rolls a 15% chance per damage event for BurnPain.

The 132 injury clips and exact per-voice BurnPain exclusions are documented in
[INJURY_AUDIO.md](INJURY_AUDIO.md). BurnDeath and IncapacitatedPain use all supplied
variants for the chosen voice. The importer preserves source OGG bytes.

Validation:

```powershell
./gradlew.bat build
./gradlew.bat -PmedicalClientTest -PsurvivalBreathClientTest runClientGameTest
```

The focused client option selects only SurvivalBreathClientGameTest in generated
test metadata. Normal test source metadata continues to include the full suite.
The test loads the real dynamic post chain and writable GPU uniform, renders the
critical-air effect, checks smooth entry/recovery and receives server timing
packets without creating extra audio channels. Unit tests cover clip hashes,
Ogg durations, exclusions, critical transitions, fire probability, exposure,
queue priority and full-duration playback reservations.

The same real-client test applies minimal lava damage through ServerMedicalSystem,
observes one female BurnDeath audio channel, and verifies repeated damage and
healing cannot add another injury/breathing channel before the clip ends.

The custom post-pass access interface lives outside the mixin package so Fabric
can load it normally. It is implemented by the transformed native PostPass.
