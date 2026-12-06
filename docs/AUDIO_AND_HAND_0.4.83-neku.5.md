# Audio and hand corrections — 0.4.83-neku.5

- Strong fire/lava repeats full BurnDeath clips on the shared voice lane until the
  player stops burning. Extinguishing cancels the next reaction; the active clip
  finishes. Ordinary weak fire retains its 15% BurnPain selection.
- A single actual injury raising effective pain by at least 20 percentage points
  to 60% or more also requests IncapacitatedPain. Strong burning takes priority.
- Depression pitch and echoes exempt interface feedback, medical state music and
  drones, and the ECG monitor. Heartbeat, heavy heartbeat, physical items,
  procedures, injury voices and world sounds retain distortion. Classification
  uses sound identity, since physical procedure sounds also use UI playback.
  Injury/stamina voices and the legacy player scream keep the original pitch so
  their full recording still matches the shared server voice lane and breath-phase
  timing. Their delayed echoes retain depression detuning; heartbeat and physical
  item/procedure originals retain both pitch distortion and echoes.
- Shift + mouse wheel rotates the cursor arm about its longitudinal axis, 5° per
  notch (fractional scrolling supported). Shift + middle-button horizontal drag
  retains fine adjustment. The angle persists across inventory/procedure screens
  for this client session, including closing/reopening the inventory.
- A small panel below the inventory monitor displays the exact axial angle in
  degrees for reporting a preferred calibration. It applies to both 2D and 3D hands.
- Minecraft 26.3 passes frame duration to screen extraction. Procedure, defibrillator
  and self-harm screens now fetch the actual game-tick interpolation fraction;
  hand velocity rotation and the inspected 3D limb also follow the rendered pose.
  This removes tick-sized jumps caused by treating frame duration as interpolation.

BurnPain asset selections are unchanged, including every InsArabMale1 clip.

Validation: `gradlew build` passed all 698 JUnit tests. Native Minecraft client
checks passed with `-PmedicalClientTest -PmedicalHandClientTest runClientGameTest`
and `-PmedicalClientTest -PsurvivalBreathClientTest runClientGameTest`. The former
verifies real Shift/scroll input, extracted debug text, persistent calibration and
different native 3D hand poses between tick fractions. The latter verifies GPU
breath/vision, original voice timing, actual OpenAL pitch and echo channels for
protected and physical sounds, and recovery after healing.
