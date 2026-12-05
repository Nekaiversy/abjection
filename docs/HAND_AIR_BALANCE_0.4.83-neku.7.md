# Position-driven hand, final-air vignette and stamina balance

The inventory/procedure cursor hand derives its screen-plane inclination and 3D
reach from the current rendered palm position. Tool type and the act of grabbing
do not select a fixed hand-tilt preset. The existing shared wrist-axis calibration
remains available, and the inventory debug readout reports the live position and
resulting pose. Procedure grip/contact mechanics still determine the real tool
position used by the hand.

The survival post effect adds a radial black vignette during the final ten
percent of available air. Its target rises smoothly from zero at ten percent to
black outer edges at zero; the center remains visible. Frame-time easing also
smooths recovery. This uses the lower of vanilla air and medical oxygen while
leaving unconscious/death presentation in control of their own overlays.

For a healthy unloaded body, ground sprinting now consumes 0.65 percentage points
of energy per second, walking 0.1, and each actual jump another 0.25. At two jumps
per second, sprint jumping consumes 1.15 points per second instead of 2.2.
Base resting regeneration rises from 0.9 to 3 points per second, retaining
oxygen-delivery, hydration, nutrition and fatigue modifiers. Energy does not
regenerate during exertion or cardiac arrest. Oxygen recovery is unchanged.

Validation: `gradlew build` passed all 733 JUnit tests. The combined native
Minecraft suite passed with `-PmedicalClientTest -PmedicalHandClientTest
-PsurvivalBreathClientTest -PmedicalRecoveryClientTest runClientGameTest`.
It verifies position-driven tilt at rest in both inventory and procedures,
identical hand poses across held tool types, stable palm contact while grabbing,
shared wrist calibration and frame interpolation. The GPU air test checks zero
vignette at ten percent, half strength at five percent, black edges at zero and
smooth restoration, alongside the existing voice/FoV and recovery regressions.
Inventory/procedure and ten/five/zero-percent-air screenshots were inspected.
