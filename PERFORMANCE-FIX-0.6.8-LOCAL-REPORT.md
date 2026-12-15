# Apex Client 0.6.8-alpha — Local Performance Fix Report

## Findings

The GUI did have a substantial avoidable render cost. Its animated rounded RGB perimeter routine created a path containing per-pixel points for each decorated element on every frame. Each point was represented by a newly allocated `double[]`, followed by repeated distance calculations and individual fill calls.

There was also a separate Block ESP cost: up to 64 chunk sections could be scanned per rendered frame, retained results were copied/sorted repeatedly during scanning, rejected candidates allocated objects before being discarded, and as many as 1,400 block outlines could be drawn every frame.

## Changes

- Replaced the per-pixel RGB path builder with eight fixed edge/corner fills per glow layer. With the existing three layers, that is 24 GUI fill calls per decorated element, with no temporary path list or point arrays.
- Paused client module tick processing while the Apex configuration menu is open and restored temporary overrides until it closes.
- Skipped world overlay rendering and Block ESP scanning while the menu covers the world.
- Capped retained Block ESP outlines at 256 and block tracers at the existing 96.
- Capped block-section scanning at 12 sections per in-game tick, regardless of rendered FPS.
- Throttled nearest-target queue publication/sorting to every 24 scanned sections or scan completion.
- Avoided creating `BlockPos` and `BlockMark` objects for candidates that cannot enter the nearest-results queue.
- Allowed an in-progress scan to tolerate 32 blocks of movement before restart to avoid perpetual invalidation during normal movement.
- Bumped mod/build artifact version to 0.6.8-alpha.

## Local verification

Passed:

- `fabric.mod.json` JSON parsing.
- POM XML parsing (not used by the active Fabric Gradle workflow).
- All 13 resource YAML files plus the GitHub Actions workflow YAML parsed.
- Gradle workflow artifact name matches `mod_version=0.6.8-alpha`.
- GUI RGB helper static invariant: exactly eight fill calls per glow layer and no per-point path allocations.
- Renderer static invariants: tick-based scan budget, menu skip, 256 target cap, and throttled publishing.
- Java brace-balance checks for all three edited Java files.
- ZIP integrity check.

Not run:

- Full Gradle/Fabric compile: Gradle is not installed in this environment.
- Live Minecraft 1.21.11 runtime or FPS comparison: no game client is available here.

## Test in game

Build with the included GitHub Actions workflow and install `build/libs/apex-client-0.6.8-alpha.jar`. Remove any older Apex Client JAR before launching. Compare the same world/settings. Open and close the GUI with Block ESP off first; then test Block ESP at 32 or 48 blocks before increasing its range. If the game still stutters with the GUI closed and all world-visual modules off, the remaining cause is outside the specific paths changed here and needs a log/profiling capture.
