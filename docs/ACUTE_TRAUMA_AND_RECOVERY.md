# Acute trauma and recovery

Last Standing keeps the player lying throughout its 12-second introduction. Hostile
target acquisition and damage credited to a mob are suppressed during that introduction.
Player attacks, falls, fire, lava, drowning and other environmental damage remain real.

When the introduction ends, the body enters unconscious recovery with the early-stand
timer already available. The heartbeat can begin while the player is still lying.
Mobs may target and hurt this post-introduction recovery state. The player can deliberately
try to stand when physiology and at least one leg permit it; ordinary automatic recovery
also remains available. Once a medical collapse actually ends, mobs ignore the player
and their attacks cannot hurt the player for exactly 40 game ticks (two seconds).
The window begins on standing, not while the player is still lying, and healthy joining,
voluntary sleep, death, or creative/spectator state cannot create it.
The specific post-introduction lying recovery is saved separately from the adrenaline
boost timer: a later ordinary faint is not mistaken for that original critical recovery,
and a long blocked recovery does not silently lose its targeting rules when the boost expires.

Acute damage uses already mitigated damage units. A fall impact of at least 40 units
(roughly a 43-block unprotected vanilla fall) is immediately fatal. A single physical
head or torso hit of at least 60 units is also immediately fatal; destroying one limb
alone does not use this rule. These thresholds are gameplay boundaries, not claims
about real injury survival.

A further actual damaging event during Last Standing, its lying recovery, dying, cardiac
arrest, or a physiologically extreme state ends the medical life immediately. After
using Last Standing, a new external injury that causes another extreme vital collapse
also ends life instead of opening another slow dying countdown. Passive blood loss,
hypoxia and untreated deterioration retain their existing rescue countdown and treatment
opportunities. Explicit death sets BPM to zero through the normal medical death path;
it does not create a resuscitable rhythm for a catastrophically destroyed body.

All anatomical consequences of one external event share one acute-trauma scope. A fall,
water impact, lava tick, explosion, or distributed fire hit therefore cannot count its
second injured body part as a second attack on the critical state caused by the first.

Validation for `0.4.83-neku.6`: all 723 JUnit tests and the focused native
Minecraft recovery/breath client suite passed. `RecoveryTraumaClientGameTest`
uses a real server player and zombie, native enemy visibility and hurt hooks,
the lying intro/heartbeat boundary, exactly 40 game ticks of standing grace,
allowed environment/player damage, single-event fall handling, catastrophic
fall/vital hits and repeated critical damage.
