# Life mode

Minecraft 26.4.1 · Abjection 0.4.90-neku.3. [Русский](LIVES_RU.md)

`/modelifes` opens setup for an operator with command permission level 2+.
After the escalating warnings, choose 1–100 lives (default: 3). Hover to preview
hearts, click to select, or use the synchronized number field. Click
Confirm → Are you sure? within five seconds. Escape or “Cancel” cancels.
The world is changed only after the final confirmation is accepted by the server.

## But it refused

Losing the last life has a 50% chance to refuse death, once per player per life-mode
session. The heart splits without falling, rejoins in yellow, and displays
"But it refused." Death, item drops, spectator mode and the life-mode ban are
prevented on success; the last life remains. Activation performs the same full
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

At zero lives:

- In singleplayer and LAN worlds, eliminated players remain spectators and can fly freely.
- Dedicated servers: non-operators are permanently banned after the animation;
  operators remain spectators. Disconnecting during the animation also applies
  the ban and preserves elimination.
- `/heal`, `/revivenow` and `/gamemode` do not restore lives. Operators can
  explicitly revive players with the life commands or disable this mode.

The HUD shows hearts for starting amounts up to and including 10. Larger
amounts show a heart and `+N`, where N is the remaining count. With an active
Xaero minimap, placement follows its actual position and size. Death animations
expand large counts into a scaled heart grid.

## Operator commands

| Command | Action |
| --- | --- |
| `/modelifes` | Open warnings and life selection |
| `/modelifes status` | Show global settings |
| `/modelifes off` | Disable, release eliminated players and remove this mode’s bans |
| `/modelifes set <players> <0–100>` | Set remaining lives |
| `/modelifes add <players> <0–100>` | Add lives, capped at 100 |
| `/modelifes remove <players> <0–100>` | Remove lives |
| `/modelifes revive <players> <1–100>` | Restore lives, remove a life-mode ban and revive |

Targets accept selectors such as `@a` or a known offline player’s name.
Omit the target to affect yourself: `/modelifes add 2`, `/modelifes revive 3`.
Server console commands must specify a target. To restore a banned player, use
`/modelifes revive PlayerName 3`.

Vanilla `/pardon PlayerName` permits rejoining and restores the starting life
count on the next join. Life-mode commands only remove bans issued by this mode;
unrelated administrator bans are preserved.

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

During cardiac arrest or an active fatal countdown, a translucent **SUICIDE**
button rises from the bottom of the screen to the center over 12 seconds.
Click it three times. Wait for **ARE YOU SURE?** and then **CONFIRM DEATH**
to appear before clicking each new prompt.
The first click stops its movement. Waiting five seconds between clicks resets
the confirmation. Escape dismisses it until the next crisis. You can still open
chat and, while able, the inventory. Treatment that ends the crisis cancels
even a countdown started from this button. The separate command is unchanged.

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

The user requested to perform gameplay testing themselves. Check the screens at
your GUI scale, counts 1/3/10/11/100, removing extra hearts, the five-second
confirmation timeout, the evasive final Yes, cancellation, concurrent operators,
reconnecting/restarting, death animations and administrative recovery. Check
dedicated and LAN separately, including offline recovery. Repeat a lethal injury
after Last Stand adrenaline expires and after prolonged stable recovery.
