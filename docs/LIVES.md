# Life mode

Minecraft 26.4 · Abjection 0.4.87. [Русский](LIVES_RU.md)

`/modelifes` opens setup for an operator with command permission level 2+.
After the escalating warnings, choose 1–100 lives (default: 3). Hover to preview
hearts, click to select, or use the synchronized number field. Click
Confirm → Are you sure? within five seconds. Escape or “I chickened out” cancels.
The world is changed only after the final confirmation is accepted by the server.

Life mode applies globally to this world. Every player receives the starting
number, including players who join later; remaining lives are tracked individually.
The world saves this in `data/abjection-lives.json`. Reconnecting, replacing the
player entity, healing and restarting the server do not replenish lives.
Only an actual death costs one life. Fainting, Last Stand, cardiac arrest and
medical treatment do not. At 3/2/1 lives, acute stress stays at least 20/40/60%.

At zero lives:

- Singleplayer and LAN: permanent spectator.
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

## In-game verification

The user requested to perform gameplay testing themselves. Check the screens at
your GUI scale, counts 1/3/10/11/100, removing extra hearts, the five-second
confirmation timeout, the evasive final Yes, cancellation, concurrent operators,
reconnecting/restarting, death animations and administrative recovery. Check
dedicated and LAN separately, including offline recovery. Repeat a lethal injury
after Last Stand adrenaline expires and after prolonged stable recovery.
