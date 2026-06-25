# MundoZ AntiFly

MundoZ AntiFly is a server-side Fabric mod that detects suspicious movement patterns on the MundoZ Minecraft server.

The mod focuses on common movement cheats while prioritizing compatibility with vanilla mechanics. It uses accumulated suspicion instead of instant punishment.

## Features

- Server-side movement checks
- Hover detection
- Impossible slow-fall detection
- Air ascent detection
- Ground speed detection
- Vehicle air-movement detection
- Grace periods after login, damage, vehicle changes and dimension changes
- Vanilla movement exemptions
- Warning-based punishment system
- Admin commands
- Join warnings for previously flagged players
- No automatic bans

## Detection model

MundoZ AntiFly tracks player movement every server tick.

Suspicious movement adds points to a player's suspicion score. Normal movement reduces suspicion over time.

A player is not punished for one isolated event. A warning/kick is only triggered after accumulated suspicion reaches the configured threshold.

## Vanilla exemptions

The mod ignores or resets movement checks for legitimate situations such as:

- Creative mode
- Spectator mode
- Players with flying permissions
- Elytra flight
- Water and lava
- Climbable blocks
- Slow Falling effect
- Levitation effect
- Cobwebs
- Powder Snow
- Scaffolding
- Vines and ladders
- Ice, Packed Ice and Blue Ice
- Soul Sand
- Honey Blocks
- Slime Blocks
- Vehicle transitions
- Recent damage and knockback
- Recent login
- Dimension changes

## Detection reasons

| Reason | Description |
|---|---|
| PLAYER_HOVER | Player remains suspended in the air without valid support |
| SLOW_FALL_IMPOSSIBLE | Player falls much slower than expected without a valid mechanic |
| AIR_ASCEND | Player moves upward in the air without a valid source |
| VEHICLE_AIR_MOVE | Vehicle remains unsupported in the air while moving horizontally |
| SPEED_GROUND | Player maintains an unusually high horizontal speed on the ground |

## Suspicion system

Each detection adds a small amount of suspicion.

| Detection | Typical suspicion added |
|---|---:|
| SPEED_GROUND | 4 |
| PLAYER_HOVER | 5 |
| VEHICLE_AIR_MOVE | 6 |
| SLOW_FALL_IMPOSSIBLE | 8 |
| AIR_ASCEND | 10 |

Suspicion decreases during normal movement.

Default punishment threshold: 100 suspicion points.

## Punishment flow

The mod does not automatically ban players.

1. First threshold reached:
   - Player is kicked
   - Warning tag 1 is applied

2. Second threshold reached:
   - Player is kicked again
   - Warning tag 2 is applied
   - Player receives a final warning

3. Further threshold reaches:
   - Player is kicked again
   - Staff should manually review the case

## Commands

### /antifly status <player>

Shows current AntiFly information:

- warning level
- current suspicion score
- air ticks
- last detection reason
- last suspicious position
- dimension

Air ticks means consecutive server ticks during which the player was considered airborne without valid support.

20 air ticks is about 1 second.
40 air ticks is about 2 seconds.

### /antifly clear <player>

Removes AntiFly warning tags from a player.

### /antifly list

Lists online players with AntiFly warning tags.

## Technical details

- Minecraft version: 26.1.2
- Fabric Loader: 0.19.2
- Fabric API: 0.145.4
- Java: 25
- Environment: dedicated server only

## Known limitations

Anti-cheat systems must account for vanilla mechanics, lag and unusual player movement.

Boat falls were specifically tested during development. The vehicle check allows normal falling movement and only evaluates vehicles that remain unsupported in the air with near-zero vertical movement while continuing horizontally.

The mod is intended as a lightweight server-side detection and staff-review tool. It is not intended to replace a full packet-level anti-cheat.

## Planned improvements

- Conservative NoFall detection
- AirJump / Double Jump detection
- Step-hack detection
- Detailed staff logs
- Configurable thresholds
- Persistent warning storage
- Optional staff review dashboard integration

## License

All rights reserved.
