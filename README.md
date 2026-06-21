# MundoZ AntiFly

MundoZ AntiFly is a server-side Fabric mod that detects suspicious flying and illegal movement patterns on the MundoZ Minecraft server.

The mod is designed to reduce false positives by using an accumulated suspicion system instead of instantly banning players.

## Features

- Server-side movement checks
- Hover detection
- Impossible slow-fall detection
- Air ascent detection
- Vehicle movement checks
- Warning-based punishment system
- Admin commands for reviewing and clearing warnings
- Join warnings for previously flagged players
- No automatic bans

## Detection model

MundoZ AntiFly checks online players every few ticks and assigns suspicion points when movement looks impossible under normal survival gameplay.

The system ignores legitimate cases such as:

- Creative mode
- Spectator mode
- Players with flying permissions
- Elytra flight
- Water
- Lava
- Climbable blocks
- Slow Falling effect
- Levitation effect
- Cobwebs
- Powder Snow
- Scaffolding
- Vines and ladders

Suspicion is reduced over time when the player returns to normal movement.

## Detection reasons

The mod currently tracks the following suspicious movement reasons:

| Reason | Description |
|---|---|
| `PLAYER_HOVER` | Player appears to be floating in the air without support |
| `SLOW_FALL_IMPOSSIBLE` | Player is falling slower than expected without a valid reason |
| `AIR_ASCEND` | Player is moving upward in the air without a valid source |
| `VEHICLE_AIR_MOVE` | Vehicle is moving horizontally while unsupported in the air |
| `VEHICLE_AIR_FLOAT` | Vehicle appears to be floating while unsupported |

## Punishment flow

The mod does not automatically ban players.

Instead, it uses a warning flow:

1. First major detection:
   - Player is kicked
   - Warning tag 1 is applied

2. Second major detection:
   - Player is kicked again
   - Warning tag 2 is applied
   - Player receives a final warning

3. Further detections:
   - Player is kicked again
   - Staff should manually review the case

This approach keeps administrative control in human hands and helps avoid unfair automatic bans.

## Commands

### `/antifly status <player>`

Shows the current AntiFly information for a player:

- warning level
- suspicion score
- air ticks
- last detection reason
- last known suspicious position
- dimension

### `/antifly clear <player>`

Removes AntiFly warning tags from a player.

### `/antifly list`

Lists online players who currently have AntiFly warnings.

## Technical details

- Minecraft version: `26.2`
- Fabric Loader: `0.19.3+`
- Fabric API: `0.149.2+26.2`
- Java: `25`
- Environment: server only

## Known limitations

Anti-cheat systems can produce false positives when vanilla mechanics create unusual movement.

A known example that was investigated during development was boat falling behavior. The old vehicle slow-fall rule was disabled to avoid incorrectly flagging legitimate boat falls.

This mod is intended as a server-side detection and staff-review tool, not as a fully automatic punishment system.

## Project status

This mod is part of the MundoZ server ecosystem and is currently developed for private server use.

Future improvements may include:

- Better vehicle-specific handling
- More detailed staff logs
- Configurable thresholds
- Persistent warning storage
- Optional integration with a staff review dashboard

## License

All rights reserved.
