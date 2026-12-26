# APEX — Visual Client

**Current version: 0.13.0-alpha.8**  
Minecraft **1.21.11** · Fabric · Java **21**

Apex is a visual-first Fabric client with customizable HUDs, first-person presentation, camera tools, in-chat search, extended chat history, and client-side quality-of-life features. Its interface and render-facing features are designed to use Minecraft's GUI/rendering APIs rather than relying on a single custom shader backend.

Some features, such as the Crystal Optimizer, interact with local client prediction. The server remains authoritative, and compatible servers can opt out of that feature.

## Install

### Required

- Minecraft Java Edition **1.21.11**
- Java **21**
- Fabric Loader **0.20.1**
- Fabric API **0.141.7+1.21.11**

### Install the client

1. Install Fabric for Minecraft 1.21.11 and launch it once.
2. Download the **Apex 0.13.0-alpha.8** JAR from the repository's successful GitHub Actions build artifact, or build it yourself using the instructions below.
3. Open the Minecraft mods folder:
   - Press `Win + R`
   - Enter `%appdata%\\.minecraft\\mods`
   - Press Enter.
4. Put the Apex JAR in the `mods` folder.
5. Make sure Fabric API for 1.21.11 is also in `mods`.
6. Launch Minecraft using the Fabric 1.21.11 profile.

Remove older Apex JARs from the folder before installing a newer build. Do not put the source ZIP or test reports in the mods folder.

## Open the HUD canvas and feature GUI

Press **Right Shift** to open the live HUD canvas directly. Drag an on-screen HUD element to reposition it, then drag its lower-right corner handle to resize it. The canvas keeps the real Minecraft scene visible and shows the configured HUD elements rather than a list of fake preview controls.

Use the **OPEN GUI** button in the bottom-right corner to open the full Apex feature/settings GUI. Closing that GUI returns to the same canvas; pressing **Right Shift** again exits the canvas. The HUD page has an **OPEN MODULE BROWSER** action for searching, favoriting, enabling/disabling, and opening settings for all **49 HUD entries**: 38 core widgets, 9 armor/equipment slots, the food preview, and the scoreboard. The five legacy input entries are surfaced individually but route into the combined Input HUD inspector; their key, mouse, click, and CPS switches remain independently configurable. Normal, spectral, and tipped arrow slots now have independent visibility settings. The separate Performance page and Tools → Profiles keep their performance controls and profile import/export for sharing configurations.

## Appearance presets

The original 0.9.7 interface design is retained with ten currently selectable Apex appearance presets: **Petal, Midnight, Crimson Edge, Teal Glass, Blue Glass, Porcelain, Slate, Elevation, Northern Glow,** and **Frosted Mist**. Retired palette slots remain reserved internally so older saved configurations can be normalized safely. These are descriptive names for Apex's own palette and surface treatments, not claims of exact implementations of third-party design systems.

## Main features

### HUD and interface

- Configurable HUD elements, including FPS, coordinates, ping, world time, biome, CPS, and input/keystroke indicators.
- The Compass HUD is a continuously scrolling heading strip: its compass ticks and cardinal labels slide horizontally as the player turns while the center marker stays fixed. It follows the player's body yaw, not a detached Freelook camera.
- HUD elements can be independently positioned and scaled; in the canvas, click an element to select it, drag to move, and drag its lower-right corner handle to resize. Supported widgets have individual colors, opacity, background, and dynamic-color settings.
- Dawn-style HUD visuals are enabled by default: text-based widgets use compact translucent charcoal cards, a subtle light rim, and clean light text. Armor Status uses a grouped translucent panel around the equipment icons and durability values. Toggle **Dawn-style HUD cards** on the HUD page to switch back to the prior appearance; specialized widgets retain their own layouts.
- Armor HUD for equipment and selected inventory items, with durability indicators and editable layout.
- Scoreboard HUD positioning and scale controls.
- Food preview based on the food component of the item currently held.
- Saturation is drawn as a thin outline around the food icons. It does not tint or cover the middle of the food bar. The saturation/food preview color is configurable.
- Custom crosshair options and an editable first-person viewmodel for main hand and off hand.
- The main menu uses a unified Soft UI sidebar with Soft Dark and Soft Light surface modes; the older radial navigation and theme grid are no longer the active menu.
- The Style page has independent Primary and Secondary color editors with a saturation/brightness field, hue strip, editable hexadecimal value, RGB sliders, live/saved previews, and separate reset actions.
- Primary and Secondary colors update shared UI accents live and are saved in `config/apex-visuals.json`; changing the surface mode does not overwrite either custom color.
- All sliders use the shared reflective track treatment. The accent-tinted highlight loops from end to end, follows the global UI animation speed, and becomes stationary when Reduced Motion is enabled.
- Material, color, spacing, and motion settings are configurable through the Apex interface.
- Custom text HUD modules can be created from supported text templates.

HUD configuration and other client settings are saved in `config/apex-visuals.json`. Reusable visual profiles are stored in `config/apex-presets/`.

### Snaplook and Freelook

These are separate camera modes and are designed not to override each other.

| Feature | Default key | Behaviour |
|---|---|---|
| **Snaplook** | Right Alt | Temporarily switches to third-person while normal mouse movement can still turn the player's head/body. Releasing the key restores the previous perspective. |
| **Freelook (hold)** | Left Alt | Detaches camera yaw and pitch from the player's body rotation while held. |
| **Freelook (toggle)** | Right Control | Latches the detached camera on; press it again to return. Left Alt remains available as the normal hold input. |

Freelook automatically switches to **third-person back** while active. The camera orbits independently through a full **360 degrees**, including behind the player; there is no shoulder arc or horizontal yaw limit. Mouse movement changes only the camera yaw and pitch. The player's body direction and facing stay fixed while you look around, so looking behind you does not turn your character. Vertical camera pitch remains clamped to the normal range.

When Freelook is released or toggled off, the camera immediately returns to the player's current facing direction and Apex restores the perspective that was active before Freelook started (unless you manually changed perspective while it was active). There is no easing or delayed pullback. The separate Freelook hold key and toggle key are both rebindable in **Motion & UI**.

Snaplook waits while Freelook is active; Freelook does not start while Snaplook is active. Freecam takes priority over both manual camera modes, and cinematic camera playback takes priority over Freecam. Opening a menu, losing window focus, disabling a camera mode, respawning, disconnecting, or starting a higher-priority camera mode safely resets the active camera state.

### Freecam

- Press **H** to toggle an independent free-flight camera.
- Use **WASD** to fly, **Space** to rise, and **Shift** to descend. Hold **Sprint** for a faster movement boost.
- Press **J** to switch between controlling the free camera and handing movement back to the player. In camera-control mode, Apex isolates the player's movement input. In player-control mode, the camera stays parked while the player's normal movement is restored.
- Freecam speed is configurable in **Motion & UI** (10 blocks per second by default).
- The camera has its own position and rotation. It does not teleport or reposition the player while camera-control mode is selected, and it hides the first-person hand while active.
- Freecam, Freelook, and Snaplook remain separate modes. Freecam takes priority and is reset on menus, focus loss, respawn, disconnect, or cinematic playback.

### Zoom and cinematic camera

- Hold **C** for smooth zoom.
- Zoom strength, smoothing, and zoom sensitivity are configurable.
- Cinematic camera tools can record and play back camera-angle paths.
- Optional camera smoothing and FOV treatment are available.

### Fullbright

- Press **G** to toggle Apex Fullbright.
- It is a client-side lightmap override, not a potion effect.
- It does not change the saved gamma setting or modify server state.

### Crystal Optimizer

- Optional client-side crystal-removal prediction.
- After a qualifying crystal hit, Apex can hide the crystal locally while the server's removal update is pending, reducing the chance that the client treats that crystal as still occupying the placement area.
- Server acknowledgement releases the local prediction early; a short client-side timeout is the fallback.
- Compatible servers can opt out, and Apex acknowledges that opt-out.
- The optimizer does not add auto-aim, auto-clicking, or automated attacks.
- The feature can be disabled in Apex settings.

The Crystal Optimizer implementation is adapted from Marlow's Crystal Optimizer under the MIT License. See [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md) and the included license at `src/main/resources/assets/apex/licenses/Marlows-Crystal-Optimizer-MIT.txt`.

### First-person presentation

- Swing intensity and related first-person presentation settings are configurable.
- Floating theme ornaments are decorative GUI elements that orbit the outside frame; Reduced Motion pauses their movement.

### Performance and renderer notes

- Includes a dependency-free **FPS Boost Profile** for Minecraft 1.21.11. It reduces expensive graphics options, lowers weather radius and cloud range, prioritizes nearby chunk updates, and disables chunk fade.
- The profile saves the current vanilla video settings before applying and offers a restore action to put those settings back. It does not install optimization mods or alter server/gameplay rules.
- Individual controls expose the 1.21.11 See-Through Leaves, Improved Transparency, Vignette, Weather Effect Radius, Texture Filtering, Anisotropy, Chunk Fade Time, and chunk-update priority options.
- The profile disables higher-cost transparency and texture filtering, but the visual trade-offs are intentional and reversible. Lower mipmap levels can reduce texture-memory use but may make distant surfaces look less smooth.
- Minecraft 1.21.11 already moved animated atlas sprites from per-tick CPU updates to GPU-based shaders; Apex leaves that vanilla implementation intact.

### Performance and renderer notes

- Performance controls expose Minecraft graphics options such as render distance, simulation distance, entity distance, FPS cap, VSync, clouds, particles, shadows, and ambient occlusion.
- Apex can detect selected optimization mods already loaded in the instance.
- Optional adaptive render distance can adjust the vanilla render-distance setting toward a configured FPS target.
- The GUI uses Minecraft GUI primitives rather than the removed Apex custom fragment-shader glass pipeline. This avoids depending on that custom shader path, but does not guarantee compatibility with every third-party renderer or mod combination.
- Apex's temporal world motion blur uses Minecraft's persistent post-processing targets. It is automatically disabled and saved OFF when VulkanMod is detected, preventing the unvalidated custom post-chain from running on the Vulkan renderer. Motion blur remains opt-in on the standard renderer.

Actual FPS gains depend on hardware, drivers, shaders, resource packs, and other installed mods. Renderer compatibility and performance should be tested in the user's actual modpack before treating a build as release-certified.

### Screenshots and Apex Rehearse

- Press Minecraft's normal **F2** key, Apex's **F6** key, or **Tools → TAKE SCREENSHOT** to save a screenshot through Minecraft's normal screenshot writer.
- After a successful save, Apex adds a clickable **Screenshot Taken! [Copy]** message to the in-game chat. Click **[Copy]** only when you want the image placed on your operating-system clipboard; then use **Ctrl+V** in Discord, Paint or another application that accepts pasted images.
- Each **[Copy]** action refers to its own saved PNG, so you can return to an earlier screenshot message and copy that specific image later. If the screenshot file has been deleted, Apex reports that it cannot be copied.
- Clicking **[Copy]** runs an Apex-local action. The action is intercepted on the client before it can be sent to a multiplayer server. Clipboard copying uses Windows PowerShell/WinForms in a dedicated STA process on Windows; other desktop platforms retain the AWT path.
- **Apex Rehearse** is integrated under **Tools**. Open the **REHEARSE** button to browse Flashback recordings. Existing APXR files remain accessible from **LEGACY APXR** when Flashback is available.
- **F10** starts or finishes a Flashback recording; **F8** pauses or resumes it. F7 is left untouched for other mods or Minecraft controls. Attempting to use Rehearse without Flashback shows a compact three-second notice; the Rehearse library does not open in an unavailable state.
- Rehearse requires the separately installed, compatible Flashback mod. Flashback is not bundled or redistributed. If it is missing or its public API is incompatible, only Rehearse is disabled; the rest of Apex remains usable.
- The Apex-owned Rehearse library indexes Flashback's native .zip archives, validates metadata and referenced chunk entries without extracting or rewriting the archives, and supports search, sort, rename, delete-with-confirmation, folder access and opening a replay through Flashback's own replay-world loader. Apex renames the archive filename without rewriting the Flashback archive's contents.
- Medal-style last-N-seconds clips are not enabled yet. Flashback's currently verified public API does not expose timestamp-range replay extraction, so Apex does not label a complete session recording as an instant clip.
- Existing APXR v1/v2 recordings are preserved. Choose **LEGACY APXR** in the Rehearse library to access the older Apex preview/editor. Apex no longer includes the APXR capture writer.
- Rehearse checks Flashback presence and verifies the public methods it calls before enabling recording or playback. Flashback remains optional and is never bundled. If its API is unavailable or incompatible, only Rehearse is disabled; Apex does not start another recorder.
- ReplayMod is not selected as a recording backend. Flashback is the sole Rehearse engine.
- Flashback archives are stored in `.minecraft/flashback/replays/`. Existing APXR recordings remain in `.minecraft/apex-rehearse/replays/`.
- The legacy **APXR v2** reader supports older Apex recordings. It understands the versioned header, JSON session metadata (Minecraft/Apex/Java versions, dimension and loaded-mod fingerprint), and zlib-compressed typed records; it also reads APXR v1. Records include timestamped player/entity transform frames, independent camera position and rotation, time/weather samples, timestamped loaded-chunk block-state snapshots, client-applied block changes, level events and basic player interactions.
- Capture is bounded for lower-end PCs: by default it samples once per tick, tracks up to 192 nearby entities within 96 blocks, snapshots one already-loaded nearby chunk per tick in a 48-block-high band, uses a bounded write queue, and compresses/files on a dedicated daemon thread. Sessions automatically stop at 15 minutes and when the client disconnects.
- **Legacy APXR library:** scans previously finalized APXR files, shows title/date/duration/file size/backend/status, searches names/backend, sorts by newest/oldest/name/duration, and supports rename, delete-with-confirmation and duplicate. The library recognizes unfinished and corrupt files without trying to load them.
- **Legacy APXR playback preview:** loads existing APXR streams asynchronously, interpolates recorded player/entity transforms, replays captured chunk snapshots and block changes at the selected timestamp, and supports play/pause, scrubbing, seeking, speed changes and replay event inspection through the decoded model.
- **Detached preview camera:** mouse-drag look, WASD movement, wheel dolly/focus distance, Q/E roll, +/- FOV, [/] movement speed, comma/period sensitivity, R resets to the recorded camera, and the camera-mode button toggles a player-anchored third-person orbit. Camera motion changes only the replay preview; it does not move or rotate the live player.
- **Legacy Video Studio:** open a loaded APXR replay and press EDIT STUDIO. It creates or opens a separate .apexedit.json project under .minecraft/apex-rehearse/replays/projects/; source APXR files remain read-only.
- **Camera keyframe timeline:** add, delete, duplicate, drag and retime camera keyframes; update a key from the current detached camera; cycle Linear, Smooth, Ease In, Ease Out, Ease In/Out and Custom Bezier interpolation. The custom-curve control provides a quick editable Bezier shape. Camera playback is separate from recorded-gameplay playback.
- **Video clip editing:** trim clip in/out points at the playhead, split, duplicate, swap order with adjacent clips, move clips between three video tracks, delete, and combine adjacent source-contiguous clips on the same track. Timeline zoom, horizontal scroll, snap-to-100-ms, timestamp entry, scrubbing, speed control and Ctrl+Z/Ctrl+Y undo/redo are available. Clips are non-destructive references to the selected APXR source.
- **Preview grading and framing:** brightness, contrast, saturation, exposure, color temperature, vignette, preview-local edge contrast, FOV and Original/16:9/9:16/1:1/4:3 framing are adjustable and saved in the project.
- **Titles and overlays:** add and edit title text, position it, cycle colors, select None/Fade/Slide animation, and toggle watermark positioning. Text is rendered with Minecraft's bundled font.
- **Audio tracks:** import WAV, AIFF or AU files supported by Java Sound; place and sync tracks, trim in/out, adjust volume, mute/unmute, and preview them while game playback is running. Audio references are saved in the project sidecar.
- **Automated model tests:** the Gradle `test` task runs JUnit regression coverage for keyframe interpolation/easing and shortest-path yaw, clip split/combine, undo/redo, sidecar round-tripping, and preservation of original recording bytes. These tests do not replace in-game recording/playback validation, which has not yet been completed.
- The editing preview is an editor-space reconstruction; grading, title overlays and camera framing are preview settings, not a rendered movie. Multiple video tracks can contain segments of the selected APXR source, but importing a second APXR source into the same project, arbitrary external fonts, precise pixel-level sharpening, advanced transitions/effects, and final MP4/video export are not implemented. Java Sound support and available audio devices/codecs vary by operating system. The preview remains a simplified voxel reconstruction rather than Minecraft's complete world renderer.
- The current preview is an original lightweight voxel reconstruction with entity position markers, not a full Minecraft renderer. Exact entity models/animations, block-entity NBT, complete inventory/container state, network packet streams, all particles/sounds and every animation channel are not captured. A recording only contains loaded nearby chunk bands that were sampled while recording; it cannot reconstruct chunks the client never loaded. Thumbnail generation, folder organization, a visual import picker, ReplayMod playback, full 3D Minecraft entity rendering and video/audio export remain unfinished.

## Default keybinds

| Key | Action |
|---|---|
| Right Shift | Open/close the live HUD canvas |
| Right Alt | Hold Snaplook |
| Left Alt | Hold Freelook |
| Right Control | Toggle Freelook |
| H | Toggle Freecam |
| J | Switch between camera and player movement |
| C | Hold to zoom |
| G | Toggle Fullbright |
| F2 | Save screenshot and show **Screenshot Taken! [Copy]** in chat |
| F6 | Apex screenshot shortcut; shows the same chat **[Copy]** action |
| F10 | Start/finish Flashback Rehearse recording (requires compatible Flashback) |
| F8 | Pause/resume the active Rehearse recording |

Keys can be changed from Apex settings where supported, or from Minecraft's Controls menu for registered key mappings.

## Build from source

### Requirements

- Java 21
- Gradle 9.9.3

From the repository root:

```bash
gradle clean build --no-daemon --stacktrace
```

The remapped runtime JAR is produced under `build/libs/` as `apex-0.13.0-alpha.8.jar`. The GitHub Actions workflow also builds the client and uploads an artifact named **Apex 0.13.0-alpha.8** when the build succeeds.

## Compatibility

| Component | Version |
|---|---|
| Minecraft | 1.21.11 |
| Fabric Loader | 0.20.1 |
| Fabric API | 0.141.7+1.21.11 |
| Java | 21 |

Apex is a client-side Fabric mod. Flashback is a separately installed optional integration and the sole backend for Rehearse; without a compatible Flashback installation, Rehearse is disabled while the rest of Apex remains usable. Existing APXR files remain available through the legacy viewer. VulkanMod and other renderer combinations should be tested with the exact versions used by the player; Apex does not bundle, patch, or replace those renderers.

## 0.12.16 update notes

- Changes Right Shift to open the live HUD canvas first instead of opening the settings menu.
- Starts the canvas in clean edit mode with the game scene visible. Enabled HUD modules can be selected and dragged; the selected widget has a lower-right resize handle that changes its actual per-widget scale. The grouped Armor HUD can also be moved and resized from its lower-right handle.
- Adds a bottom-right **OPEN GUI** action. It opens the full Apex feature/settings GUI and returns to the same canvas when closed. Right Shift from that GUI returns to its parent canvas instead of stacking another editor.
- Adds a direct **OPEN MODULE BROWSER** action at the top of the HUD page. The existing module browser retains search, categories, favorites, per-module enable/disable switches, and per-module settings.
- Keeps Performance controls on the Performance page and profile save/load/import/export on Tools → Profiles.
- Applies Dawn-inspired HUD visuals: compact translucent dark cards and light text for standard text widgets, plus a grouped dark panel for the Armor Status item/durability HUD. The **Dawn-style HUD cards** option is saved in config and can be disabled.
- Bumps the configuration schema to version 17 and updates the build version to 0.12.16.

## 0.12.15 update notes

- Fixes the Compass HUD so it scrolls horizontally with the player's live heading instead of leaving compass marks in fixed positions.
- Places north/east/south/west and intercardinal labels at their world bearings relative to the player, with intermediate degree ticks and a fixed center marker.
- Converts Minecraft yaw to a normalized compass bearing (north 0°, east 90°, south 180°, west 270°) for the compass degree readout.
- Updates the documented current version and build artifact name to 0.12.15.

## 0.12.15 update notes

- Refines the Compass HUD into a compact, softly framed navigation strip with improved spacing, contrast, and clearer cardinal labels.
- Adds a small fixed red arrow pointer at the center; the compass scale and world-direction labels continue sliding beneath it as the player turns.
- Uses a zero-padded three-digit heading readout for a cleaner, consistent display.
- Updates the documented current version and build artifact name to 0.12.15.

## 0.12.7 update notes

- Changes screenshot copying from automatic-on-capture to an explicit clickable chat action: **Screenshot Taken! [Copy]**.
- F2, F6, and the Tools screenshot button now save through Minecraft's native screenshot writer and display the Copy action only after a successful save.
- Clicking **[Copy]** reads that screenshot's saved PNG and places its image on the operating-system clipboard; each chat action keeps the filename of its own screenshot.
- Intercepts the `apexcopy` click command locally before it can be sent to a multiplayer server.
- Keeps the Windows PowerShell/WinForms STA clipboard helper and updates the Tools button/status wording to reflect optional copying.

## 0.12.6 update notes

- Fixes Windows screenshot clipboard copying by using the built-in PowerShell/WinForms image clipboard API on a dedicated STA thread/process instead of relying on Java AWT's Windows image clipboard bridge.
- Adds retries for a temporarily busy Windows clipboard and cleans up the temporary PNG after the clipboard helper exits.
- Shows the underlying clipboard error detail in Apex's chat/status message instead of only reporting `IllegalStateException`.
- Keeps Minecraft F2, Apex F6, and the Tools-page screenshot button on the same vanilla screenshot-save pipeline.

## 0.12.5 update notes

- Corrects Freelook to automatically enter third-person back while active, then return to the player's original perspective when it ends.
- Fixes the camera mixin so Freelook's independent yaw and pitch actually drive the third-person camera orbit.
- Removes the incorrect shoulder-arc / horizontal yaw limiter. Freelook can now rotate continuously through 360 degrees without changing the player's body direction.
- Removes the old yaw-limit controls and stale saved settings; increments the Apex config schema.

## 0.12.4 update notes

- Reworks screenshot capture around Minecraft's native `Screenshot.grab` save pipeline instead of Apex writing its own PNG.
- Hooks the vanilla screenshot callback so **F2** screenshots are saved normally and their captured pixels are copied to the desktop image clipboard.
- Keeps the Apex **F6** shortcut and Tools-page capture button, both using the same vanilla save path. Adds a clipboard status message and retries when the desktop clipboard is temporarily busy.
- Updates the documented and packaged version to 0.12.4.

## 0.12.3 update notes

- Fixes the startup crash in `CameraFreelookMixin`: the camera setup injection now uses Minecraft 1.21.11's `Level` parameter type instead of `BlockGetter`, matching the actual method descriptor.
- Keeps Freecam, Freelook, Snaplook, and cinematic camera behaviour unchanged; this is a mixin-signature compatibility fix.
- Corrects the installation and build-artifact version references to 0.12.3.

## 0.12.2 update notes

- Adds a dependency-free FPS Boost Profile tuned for Minecraft 1.21.11, with a reversible snapshot of the player's previous video settings.
- Targets the 1.21.11 graphics-cost controls: See-Through Leaves, Improved Transparency, Weather Effect Radius, Texture Filtering, anisotropy, Chunk Fade Time, and cloud/mipmap settings.
- Prioritizes nearby chunk updates and applies conservative render, simulation, entity, particle, and visual settings while the profile is active.
- Adds individual Performance-page controls for the new 1.21.11 graphics options.
- Keeps vanilla GPU sprite animation unchanged; 1.21.11 already moved those atlas animations away from per-tick CPU processing.

## 0.12.1 update notes

- Freelook now returns immediately to the player's current facing direction when released. The delayed pullback animation and its settings are removed.
- Adds a separate CameraTweaks-inspired Freecam with its own camera position and rotation, WASD/Space/Shift flight, Sprint boost, configurable movement speed, and a key to hand movement back to the player.
- Freecam does not teleport the player while camera movement is selected. It hides the first-person hand and restores player input when switched off or interrupted.
- Freecam, Freelook, Snaplook, and cinematic playback have explicit priority and cleanup behavior.

## 0.12.0 update notes

- Bumps the client release and Fabric mod metadata to **0.12.0**.
- Refines Freelook with separate hold and toggle inputs: Left Alt holds Freelook, while Right Control latches it on or off. Snaplook remains separate on Right Alt.
- Keeps the player's body direction independent from the detached camera while Freelook is active.
- Adds settings in **Motion & UI** for the Freelook toggle key; the keys remain independently rebindable and conflict-protected.

## 0.11.0 update notes

The 0.11.0 UI update replaces the visible radial/top-tab navigation with a shared sidebar layout, keeps the existing HUD, viewmodel, motion, tools, and performance pages, and introduces the unified Soft Dark/Soft Light surfaces. It also adds independently editable, live Primary and Secondary colors plus the shared continuously moving slider reflection. These UI changes do not remove or replace the existing HUD modules or their settings. The rest of the documented feature set includes persistent Fullbright, zoom/cinematic camera tools, HUD and armor customization, configurable food/saturation outlines, Crystal Optimizer controls and server opt-out handling, and the Flashback-only Rehearse integration.

## Development and release notes

A successful compile or CI build confirms that the source builds in that environment; it does not replace in-game testing. Before calling a build release-ready, test menu navigation, HUD rendering, camera modes, zoom, first-person rendering, Fullbright, the food/saturation overlay, Crystal Optimizer behaviour on supported servers, and the graphics APIs/mod combinations in the intended modpack.

### Documentation rule

The README is part of each Apex update. For every future feature addition, behaviour change, or bug fix, update this file in the same change set with the new version, a concise update note, affected controls/settings, and any compatibility or installation changes. Keep the documentation aligned with what the code actually implements.


#### Screenshot UV0 crash correction (1.21.11)
- Apex continues to capture the already-rendered main render target through Minecraft's native `Screenshot.grab` API. The F2 redirect only routes the native callback through Apex's filename/notification flow; F6 and the Tools action use the same native capture/write path. Apex does not rebuild the world or render an extra scene to take a screenshot.
- The screenshot-triggered preview path was the incompatible operation: `ApexScreenshotGallery.drawThumbnail` submitted a solid rectangle with `GuiGraphics.fill(RenderPipelines.GUI_TEXTURED, ...)`. A solid fill does not provide texture coordinates, while `GUI_TEXTURED` requires UV0. The gallery preview is also drawn by the screenshot toast immediately after a successful capture, which explains why taking a screenshot exposed the error.
- The preview now uses Minecraft's `GuiGraphics.blit(RenderPipelines.GUI_TEXTURED, ...)` textured-quad API with the full dynamic texture dimensions. This generates the proper UV mapping instead of supplying dummy coordinates. The original captured framebuffer and saved PNG are unchanged.
- The save notification now exposes an actual clickable `[Copy]` action associated with that screenshot filename. Clipboard copying remains an explicit background operation that reads the saved PNG; capture no longer automatically copies the image.
- The crash report file itself was not present as an attachment in the source context inspected for this change. The offending Apex source call is identified from the screenshot callback → gallery refresh/toast → textured thumbnail path. Runtime confirmation, including VulkanMod 0.6.8 + Not Enough Vulkan, is still required before claiming the crash is resolved on that configuration.

### Temporal motion blur
- The **Motion & UI** page includes an opt-in **World motion blur** toggle and **Motion blur strength** slider. It is disabled by default and does not require another mod.
- Apex blends the current world frame with a persistent previous-frame render target through Minecraft's post-processing pipeline. It runs after the world render and before HUD/GUI rendering, so chat, the Apex HUD and screen UI remain sharp.
- The effect uses the active main render target and Minecraft's graphics resource abstractions rather than an OpenGL-only framebuffer path. It clears frame history after disabling, changing worlds/dimensions, opening a screen, pausing, or resizing the render target. Settings are saved in `config/apex-visuals.json`.
- Motion blur adds a full-screen post-processing pass plus a persistent history target and scratch target. Leave it disabled on systems where the extra GPU bandwidth is not worthwhile. VulkanMod compatibility is intended through Minecraft's graphics abstraction, but still needs confirmation in an in-game Vulkan runtime test.
