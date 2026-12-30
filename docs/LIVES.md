# The afterlife and life mode

Minecraft 26.4.1 · Abjection 0.4.90-neku.6. [Русский](LIVES_RU.md)

## After death

The screen goes black for the death cue (about 34 seconds). The ash plain
timer or the final-life scene starts afterwards. The Music slider controls
the volume. Occasionally, something appears in the darkness.

Operators can run `/lalala` to guarantee the Easter egg on their next death.
Uses do not stack. The chance then returns to 5%. Other players are unaffected.

Even with life mode disabled, death takes you to a shared ash plain.
Meet other players at the stone arch with the blue lantern near the clearing.
You can run and jump among the bodies and bare trees. There are no ores.
You cannot die, pick up items, open storage or change the terrain here.

**Crouch to find the arch.** Blue flames lead toward the lantern. The arrow
beside the clock shows which way to turn even with particles turned off.
It turns into a diamond when you reach the arch.

The clock in the upper right counts down to your return at your respawn
point. The default is six minutes of online game time. Disconnecting pauses
the clock. The server setting `deathAftermathSeconds` in
`config/decaying-aftermath-survival.json` accepts 1 to 3600 seconds.
At −100 mood on death, the plain loses its color, music plays and memories
surface one at a time. Ordinary visits have no lobby music.

Your inventory and XP are empty on the plain. Your living character's progress
is stored separately. You return with only what survived the death site's
rules, including `keepInventory`. A worn backpack drops with its contents
where you died under the usual Abjection backpack rules.

## Enabling a life limit

`/modelifes` opens setup for an operator with command permission level 2+.
After the escalating warnings, choose 1–100 lives (default: 3). Hover to preview
hearts, click to select, or use the synchronized number field. Click
Confirm → Are you sure? within five seconds. Escape or “Cancel” cancels.
The world is changed only after the final confirmation is accepted by the server.

## But it refused

Losing the last life has a 50% chance to refuse death, once per player per life-mode
session. The heart splits without falling, rejoins in yellow, and displays
"But it refused." You keep your last life and your items and stay in the living
world. Activation performs the same full
medical reset as `/heal`, removing injuries, bleeding and status effects.

BERSERK MAXIMUM lasts 15 minutes of online game time, with night vision, +8 attack
damage, double attack speed, +40% movement speed, full knockback resistance and
65% less incoming medical damage (except explicit kill/void). Energy stays full,
fatigue is suppressed and physiological mood stays at 100%; the monitor's rising
over-100 number is cosmetic. A thin red edge replaces the green euphoria overlay.
New injuries can still occur: this is not invulnerability. Milk cannot reset the
timer or the used flag. The timer and flag survive reconnects/server restarts.

There is a warning 10 seconds before expiration, then a three-second blackout and
ordinary recovery sleep. Death during berserk ends it and consumes the last life.
Turning life mode off clears berserk and resets eligibility; enabling it again
starts a fresh session. These operator commands also accept offline profiles for
reset; activation requires an online living player with lives and enabled life mode:

- `/modelifes berserk activate [players]` — force activation, consuming the one use.
- `/modelifes berserk reset [players]` — stop berserk and clear its used flag.

Omitting players targets yourself. Survival inventory shows active effect icons;
hover for names, durations and the BERSERK MAXIMUM description.

Life mode applies globally to this world. Every player receives the starting
number, including players who join later; remaining lives are tracked individually.
The world saves this in `data/abjection-lives.json`. Reconnecting, replacing the
player entity, healing and restarting the server do not replenish lives.
Only an actual death costs one life. Fainting, Last Stand, cardiac arrest and
medical treatment do not. At 3/2/1 lives, acute stress stays at least 20/40/60%.

## The last life

When the last life is spent, a cutscene shows your spirit leaving your body
on the plain. You return to the Overworld and see the thought “I should have
treasured life. Now I’m just a spirit.” Then you can fly freely. This works for
non-operators on dedicated servers too. Rejoining resumes an interrupted scene.

Spirits remain spectators until an operator grants at least one life or disables
life mode. For example, `/modelifes add PlayerName 1` returns a spirit to their
respawn point. If the player is offline, the grant takes effect when they
next join. The commands `/heal`, `/revivenow` and `/gamemode` cannot restore
lives. Setting a living player's life count to zero turns them into a spirit
immediately without causing another death or dropping items.

The HUD shows hearts for starting amounts up to and including 10. Larger
amounts show a heart and `+N`, where N is the remaining count. With an active
Xaero minimap, placement follows its actual position and size. The life counter
is hidden on the plain.

## Operator commands

| Command | Action |
| --- | --- |
| `/modelifes` | Open warnings and life selection |
| `/modelifes status` | Show global settings |
| `/modelifes off` | Disable life mode and return all spirits to life |
| `/modelifes set <players> <0–100>` | Set remaining lives |
| `/modelifes add <players> <0–100>` | Add lives, capped at 100 |
| `/modelifes remove <players> <0–100>` | Remove lives |
| `/modelifes revive <players> <1–100>` | Set the life count and revive the player |

Targets accept selectors such as `@a` or a known offline player’s name.
To change your own lives, use `/modelifes add 2` or `/modelifes revive 3`.
Server console commands must specify a target, for example
`/modelifes revive PlayerName 3`.

Zero lives no longer triggers a ban. When an older world loads, the server
removes only bans recorded by the life ledger that match the old Abjection
source and reason. Administrator bans remain in effect. Vanilla `/pardon`
does not grant lives.

## Last Stand

Last Stand is available once per life. Stable recovery, adrenaline expiry,
ordinary care, dimension changes and reconnecting do not recharge it.
Only a full `/heal`, `/revivenow` or an actual respawn resets the charge.

For the 12 seconds of Last Stand, mobs lose sight of the player, stop
pursuing them and cannot damage or push them. Mobs can target the player
again when Last Stand ends, even while the adrenaline boost continues.

The player lies down during the 12-second intro and enters prone recovery
afterwards. When stable enough, the player can stand up early. For 40 game
ticks after standing, mobs cannot target or damage the player. A second
injury while critical can be fatal immediately.

## Cues and critical injuries

Each life change has a distinct sound. The heart cracks one second into the loss
animation. Losing the last life leaves a longer echo. The rising chime marks
setup or a restored life. Berserk builds to the golden heart at 2.7 seconds,
then has separate cues at ten seconds remaining and on the adrenaline crash.
Rejoining or respawning does not replay these sounds. The mod includes
[audio credits](../src/main/resources/ABJECTION-LIFE-AUDIO.txt).

In your inventory and both patient views, lines identify injured organs and
body parts, including minor wounds. Amber marks ordinary problems. Red marks
critical problems. If a part has several injuries, critical ones come first.
Hover over a label marked **+N** to see the full list. Damage percentages show
tissue lost, while heart and breathing percentages show function remaining.

On a flashing body part, all three **!!!** stay visible above the status icons.
The white highlight advances from left to right every 0.2 seconds. Wound icons
remain visible when you inspect the muscles or organs.

At 10% remaining organ function, muscle condition or tissue integrity, the
label border and its own **!!!** alternate between red and white every half
second. Cardiac arrest, extreme bleeding, burns, infection and oxygen loss
can also trigger this alert. The most urgent problem appears first.

## Breathing and filtration

Penetrating chest injuries can puncture either lung independently. Abdominal
injuries can affect the kidneys, liver, stomach and intestines. Each lung
label shows its remaining function. The torso reports overall ventilation and
low oxygen saturation. With one functioning lung, sprinting becomes difficult
and movement drains oxygen and stamina faster. When both lungs stop working,
the remaining oxygen reserve runs down.

Use a **chest drain** on the torso in the medical inventory. Breathing returns
gradually. Tissue damage, bleeding and foreign objects still need separate care.
The drain expires when the collapse has cleared.

One healthy kidney can compensate for the other. When the liver or both kidneys
fail, toxins accumulate, drugs last longer and wound infections progress faster.
Prolonged severe impairment can also cause a gut infection. Hover over the liver
or a kidney to check overall clearance and kidney filtration. These values are
specific to the game.

Existing saves retain their previous chest condition. Update the mod on both
the server and the clients to sync the new examination data.

## In-game verification

`AftermathClientGameTest` covers walking on the plain, both `keepInventory`
settings, death at −100 mood, the cutscene and free flight. On a dedicated server
the client disconnects and rejoins while walking, during the cutscene and after
becoming a spirit.
