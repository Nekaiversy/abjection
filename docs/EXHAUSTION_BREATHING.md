# Exhaustion ambience and breath visuals

The user supplied `C:/Users/Dima/Downloads/ExhaustedLoop.ogg`. Its exact 721,824 bytes
are packaged separately as `assets/abjection/sounds/exhaustion_loop.ogg`, with the
streaming event `abjection:exhaustion_loop`. SHA-256:
`2b65e7950332f78db0a88e9e06ba4b776cd40d629dce16d539778055cb861129`.
The original is stereo Vorbis, 44,100 Hz, 22.285714 seconds. No transcoding, trimming,
or changes to air, underwater, legacy drone, or injury sounds are involved.

The owner's loop fades in below 60% medical energy. Its target gain is
`0.32 * smoothstep((0.60 - energy) / 0.60)`, and gain changes are faded in real time.
It fades out on recovery or submersion, stops immediately on sleep or loss of
consciousness, and closes on disconnect/player replacement. Short selected inhale/exhale voices retain their
separate server cadence. The loop has no independent breathing oscillator.

The survival pixel effect begins gradually below the shared 45% energy threshold,
with a further smooth increase below the shared near-empty heavy threshold.
The previous maximum of nine pixels is reached only at zero energy or near-zero air.
Heat keeps its existing presets. Integer pixel grids crossfade in the shader.

The owner's native `Camera.calculateFov` follows the same
packet-driven breath phase used by the visual effect: inhale moves the multiplier
from 1 to 1.012, exhale returns it to 1. There is no separate camera timer.
This runs per rendered frame after vanilla's tick-smoothed movement/item lens.
Spyglass zoom, other players, unconscious players and underwater presentation are
excluded. The selected clip's duration determines each half-cycle.

Light breathing starts below 75% energy, medium below the shared 45% energy or
64% oxygen pixel boundary, and heavy below 12% energy or oxygen. Even the smallest
nonzero impairment target keeps the post effect enabled, so medium breathing
cannot begin ahead of its visual effect.

For a healthy, unloaded body, continuous ground sprinting spends 0.65 percentage
points of energy per second; walking spends 0.1. A jump adds 0.25 percentage
points once, rather than charging every airborne tick. Sprint jumping once per
ten ticks leaves 77% energy after twenty seconds, versus the previous 56%.
Energy does not regenerate during exertion. Resting recovery remains subject to
oxygen delivery, hydration, nutrition and fatigue; its healthy base rate is now
3 percentage points per second, up from 0.9. An otherwise healthy player recovers
from empty stamina in roughly 34 seconds, while oxygen depletion, malnutrition,
dehydration, fatigue and cardiac arrest retain their existing restrictions.
The existing sleep minimum is unchanged. Base oxygen recovery remains
0.7 percentage points per second, down from 1.6, before medical modifiers.

Validation for `0.4.83-neku.6`: `gradlew build` passed all 723 JUnit tests.
`gradlew -PmedicalClientTest -PsurvivalBreathClientTest -PmedicalRecoveryClientTest
runClientGameTest` passed in the native Minecraft client. The breath/audio test
checks a writable GPU post pass, smooth critical transition and recovery, the
actual camera lens for both clip phases, the supplied loop's gain and single
channel, protected GUI audio pitch, and actor-bound scream/active echo/queued echo
cancellation with no replay after waking. Its critical-air screenshot was inspected.
