# Main integration into neku — 6 December 2026

Version: `0.4.85-neku.1`. The merge combines `neku` at `6407dff` with
`origin/main` at `482c831effff80f55a42877ee59b68adcceca157`.

## Result

- Retains position-driven hand tilt, shared Shift + wheel calibration, hand
  interpolation/debugging, the oxygen vignette, revised stamina balance and
  exhaustion audio from `neku`.
- Retains Last Stand recovery, the exact 40-tick grace after standing,
  catastrophic trauma handling and cancellation of unconscious screams/echoes.
- Integrates co-op permissions, patient treatment/inventory, CPR, dislocations,
  speech/optional voice-chat impairment and the expanded food appetite policy.
- The combined body packet/save data preserve both joint injuries and combat
  experience, including the specific Last Stand recovery state.
- New patient and dislocation screens also accept the shared Shift + wheel hand
  calibration. Normal wheel handling remains available.
- Branch prereleases retain separate `neku`/`raiver` tag namespaces and show the
  source branch and short commit SHA in their titles. Local branch instructions
  continue to target `neku`.

## Local verification

Java 25, Minecraft 26.3 and Fabric Loom 1.19.4:

```powershell
node --test .github/scripts/*.test.cjs
.\gradlew.bat build --console=plain
.\gradlew.bat -PmedicalClientTest -PmedicalHandClientTest -PsurvivalBreathClientTest -PmedicalRecoveryClientTest -PcoopClientTest runClientGameTest --console=plain
```

The release policy suite passed 34 tests; the module suite passed 833 tests.
The combined real-client/GPU run completed successfully with eight selected
test entrypoints. It covers co-op permissions and persistence, treatment and
inventory transfers, patient thoughts, selection/denial feedback, both
defibrillators, crafting, hand pose/calibration, oxygen vignette/audio and
Last Stand/critical trauma. Existing codec/save regression tests verify the
combined model fields.

Co-op checks use a real local client and server with synthetic other-player
fixtures; they do not represent a two-client multiplayer session. Simple Voice
Chat PCM behavior is covered by unit tests, not a live microphone session.
Visual screenshots cover the patient UI, hand/debug UI and oxygen vignette;
the dislocation hand is checked through native render state without a separate
dislocation screenshot.

Use the same mod version on client and server because this merge changes the
body packet schema. Build products, test worlds and screenshots stay outside
the source commit.
