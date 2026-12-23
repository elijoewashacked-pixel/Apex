# Apex Client 0.6.8-alpha

Fabric client project for Minecraft Java 1.21.11 (Java 21).

## 0.6.8 changes

- Replaced per-pixel animated RGB GUI borders with bounded edge/corner draws to eliminate thousands of transient point allocations per frame.
- Paused module processing while the configuration GUI is open and skipped world ESP scanning/rendering behind the menu.
- Reduced Block ESP's retained outline list to 256 targets and limited scanning to 12 sections per game tick, independent of rendered FPS.
- Throttled nearest-target sorting and avoided allocating rejected block candidates.
- Prevented in-progress Block ESP scans from repeatedly restarting during ordinary player movement.

## 0.6.7 changes

- Block ESP searches only loaded chunks and first checks each section palette for relevant block states before scanning positions. Results are published progressively, nearest-first, to reduce activation hitching.
- Block ESP range remains configurable up to 128 blocks. The client does not force-load chunks; the effective search area is limited by the chunks currently loaded by the game/server.
- Block outlines are capped to the nearest 256 matches; block tracers are capped to the nearest 96 targets to protect frame time.
- Block tracer lines use the current outline color (including Rainbow) and share a separate Block Lines toggle in the Block ESP tab. The main Tracers module in Visuals must also be enabled.
- The custom through-wall line pipeline is derived from Minecraft 1.21.11's vanilla line pipeline and changes only its depth-test behavior. Both endpoints still write the required line-width vertex element.
- Block ESP selection still lists all registered non-air blocks, including blocks supplied by loaded mods, with search, paging, and saved selections.
- GUI panels and controls have rounder corners and a damped spring click animation. Descriptions retain reserved space so they do not collide with module toggles.
- Freecam is retained: toggle the module or press F6; move with WASD, Space, and Shift; hold Sprint for a speed boost. The Freecam speed setting remains in Movement.
- The screen remains blur-free. The existing custom dark background and RGB GUI outlines remain.

## Installation / build

Use the GitHub patch ZIP as a root-level overlay, replacing files with matching paths and adding new files. Do not delete the rest of the repository. Run the GitHub Actions workflow and install the newly built `apex-client-0.6.8-alpha.jar`, removing any older Apex Client JAR from the mods folder first.

## Notes

- Block ESP scans loaded client chunks only. A 128-block setting cannot show targets in chunks the client has not received.
- Rendering is bounded to the nearest cached matches to avoid an uncontrolled number of outlines and lines.
- Multiplayer movement, combat, and interaction behavior remains subject to server authority and server validation.
- The project was source-checked and packaged in this workspace, but a full Gradle build and in-game test must still be run through GitHub Actions / Minecraft.


## 0.6.8 performance update

See `PERFORMANCE-FIX-0.6.8.md` for the GUI and Block ESP performance changes.


## UI themes (0.9.0-alpha)
Apex uses one consistent interface layout with three selectable visual themes in Customize:
- Kawaii: pink and white surfaces with Minecraft flower item decorations.
- Gothic: charcoal and black surfaces with Minecraft Wither skull, Wither rose, and soul-themed item decorations.
- Apex Triumph: red and black surfaces with Minecraft Nether Star and redstone item decorations.

The selected theme is saved in config/apex-client.json. The uploaded Apex logo is shown in the main interface header. Theme selection changes colors and decorative Minecraft item icons only; it does not alter module logic, keybinds, HUD share contents, or gameplay settings.


## Layout and clipping fixes (0.9.1-alpha)
- Scale the shared 760×470 interface canvas uniformly to fit shorter and narrower GUI resolutions.
- Convert pointer, click, drag and scroll coordinates through the same canvas transform to keep hitboxes aligned.
- Clamp the gameplay HUD to the visible screen and stop drawing rows before they cross the bottom edge.
- Hide the gameplay HUD while the Apex configuration window is open.
- Place the Performance Monitor in a free corner when it would overlap the active-module list.
