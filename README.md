## 0.12.1 update notes

- Freelook now returns immediately to the player's current facing direction when released. The delayed pullback animation and its settings are removed.
- Adds a separate CameraTweaks-inspired Freecam with its own camera position and rotation, WASD/Space/Shift flight, Sprint boost, configurable movement speed, and a key to hand movement back to the player.
- Freecam does not teleport the player while camera movement is selected. It hides the first-person hand and restores player input when switched off or interrupted.
- Freecam, Freelook, Snaplook, and cinematic playback have explicit priority and cleanup behavior.

## 0.12.0 update notes

- Bumps the client release and Fabric mod metadata to **0.12.0**.
- Refines Freelook with separate hold and toggle inputs: Left Alt holds Freelook, while Right Control latches it on or off. Snaplook remains separate on Right Alt.
- Keeps the player's body direction independent from the detached camera while Freelook is active.
- Adds a configurable horizontal shoulder-angle limit (100 degrees by default, adjustable from 30 to 180 degrees), normal vertical pitch limits, and optional smooth return to the player's facing direction (0.20 seconds by default).
- Adds settings in **Motion & UI** for the Freelook toggle key, horizontal look limit, and smooth-return behaviour/duration. The keys remain independently rebindable and conflict-protected.

## 0.11.0 update notes

The 0.11.0 UI update replaces the visible radial/top-tab navigation with a shared sidebar layout, keeps the existing HUD, viewmodel, motion, tools, and performance pages, and introduces the unified Soft Dark/Soft Light surfaces. It also adds independently editable, live Primary and Secondary colors plus the shared continuously moving slider reflection. These UI changes do not remove or replace the existing HUD modules or their settings. The rest of the documented feature set includes persistent Fullbright, zoom/cinematic camera tools, HUD and armor customization, configurable food/saturation outlines, Crystal Optimizer controls and server opt-out handling, and screenshot/optional Flashback integration.

## Development and release notes

A successful compile or CI build confirms that the source builds in that environment; it does not replace in-game testing. Before calling a build release-ready, test menu navigation, HUD rendering, camera modes, zoom, first-person rendering, Fullbright, the food/saturation overlay, Crystal Optimizer behaviour on supported servers, and the graphics APIs/mod combinations in the intended modpack.

### Documentation rule

The README is part of each Apex update. For every future feature addition, behaviour change, or bug fix, update this file in the same change set with the new version, a concise update note, affected controls/settings, and any compatibility or installation changes. Keep the documentation aligned with what the code actually implements.
