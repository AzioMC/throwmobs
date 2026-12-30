# Mob Toss (Fabric 1.21.11)

An original mod by Azio (MIT). Grab a mob or another player, carry it in front of you, charge up and throw it.

## Controls
| Key | What it does |
|---|---|
| **V** | Grab the nearest mob or player (within 3 blocks) / drop it gently. Rebind it in Options > Controls > Mob Toss. |
| **Hold right click** | While holding something, the power bar goes up and down |
| **Left click** | Throw with the power the bar shows (40% if you never charged) |

While you hold something, left and right click do nothing else (no hitting, placing or using items).

## What a throw does
- The creature flies where you look; the higher the bar, the faster and farther it goes.
- It hurts whatever it crashes into and itself when it lands hard (configurable).
- Mobs lose their AI while carried and get it back when you let go or throw them.

## Config (`config/mobtoss.json`, created on first start)
reach (grab radius), holdDistance, minPower, maxPower, barCycleTicks, defaultPower, cooldownTicks, maxSize, allowPlayers, blockedEntities
(the Ender Dragon and the Wither are blocked by default), impactDamage, collisions, damageMultiplier, damageCap.

## Build
Java 21, `gradle build`, or push to GitHub and use the included Actions workflow.
