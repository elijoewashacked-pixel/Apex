# Apex Client 0.6.8-alpha — Performance Fix

## What changed

- Replaced the GUI RGB border's per-pixel path generation with eight bounded edge/corner fills per glow layer. The old code allocated a list and a large number of point arrays every frame for every decorated UI element.
- Paused module tick processing while the Apex configuration GUI is open and restored temporary client-side overrides until the menu closes.
- Skipped world ESP rendering and Block ESP section scanning while the Apex GUI is open.
- Reduced Block ESP retained marks from 800 to 256 and reduced section scanning from 64 sections per rendered frame to 12 sections per game tick, independent of rendered FPS.
- Throttled nearest-mark queue publication/sorting to every 24 scanned sections or scan completion.
- Avoided allocating BlockPos/BlockMark objects for candidates that cannot enter the bounded nearest-results queue.
- Allowed an in-progress scan to tolerate 32 blocks of movement before restarting, preventing repeated invalidation while the player is moving. Completed scans still refresh after 8 blocks of movement or the periodic refresh interval.
- Bumped the Fabric mod and CI artifact version to 0.6.8-alpha.

## Verification limits

This source patch was inspected and static consistency checks were run. A Gradle build and in-game FPS/MSPT comparison were not run in this environment because Gradle is not installed and no live Minecraft client is available. The included GitHub Actions workflow builds `apex-client-0.6.8-alpha.jar`.

## Suggested comparison

Compare the same world, render distance, FPS cap and enabled modules before/after. First test with Block ESP/Xray/Container ESP/Tracers off, then enable only Block ESP at 32 or 48 blocks, and increase the range gradually.
