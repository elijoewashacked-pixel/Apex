# Apex Visual Client — Build Status

- Target Minecraft: 1.21.11
- Java: 21
- Current version: 0.7.0-alpha
- Gradle/Loom versions: pinned in the root build files
- Working branch: `visual-client-redesign` (the `main` branch is untouched)

## Implemented

- Converted the branch to a visual-only client and removed the old gameplay/anti-cheat implementation from this build branch.
- Six-section circular navigation with precomputed scanline and border geometry, click-only page selection, non-shifting hover feedback, animated page transitions, cached icon ItemStacks, and proportional full-screen scaling with matching mouse hit-testing for high GUI scales.
- Ten material themes, independent accent/secondary color palettes, smoked translucent glass surfaces with layered rims and highlights, frosted styling across controls/theme/preset/performance cards, and an optional Minecraft background-blur pass.
- Customizable FPS/coordinate/ping/world-time/biome HUD with text-only default, optional per-element background panel, dynamic two-color fade, visibility fade, shared opacity, and independent per-element X/Y/scale settings; each element is clamped to the visible screen.
- Optional theme-colored custom crosshair with dot, plus, ring, and square styles, adjustable size/gap/thickness/opacity, cached ring geometry, and HUD-editor preview; vanilla crosshair is replaced only while this option is enabled.
- HUD FPS, coordinates, ping, world-time, and biome text sampling is throttled to 10 updates per second rather than formatting values every rendered frame; text shadows follow the HUD's fade transition.
- Settings controls are cached until the selected page or a setting changes; preset-file existence and FPS history statistics are cached instead of recalculated on every GUI frame.
- Radial icons, center-disc spans, and rounded-corner insets are precomputed to reduce repeated menu rendering math.
- Draggable settings sliders and a live HUD canvas that lets users drag the HUD element into position with edge/center snapping; the HUD settings list scrolls independently on shorter displays, and preferences are written when the interaction finishes rather than on every drag event.
- Independent main-hand and off-hand first-person position/rotation/scale transforms, configurable forward/back swing animation, and a dedicated transparent live editor overlay with immediate controls and temporary Apex HUD/crosshair suppression.
- Live 3D player/held-item reference preview on the viewmodel page.
- Performance panel detects Sodium, Lithium, FerriteCore, ImmediatelyFast, EntityCulling, ModernFix, Dynamic FPS, and VulkanMod when installed; it also plots a rolling 30-second in-world FPS history and reports current, average, and low samples. History is reset on disconnect to avoid carrying stale readings into a new world. The monitor pauses sampling while menus are open so the dashboard does not measure its own UI cost.
- Performance controls adjust vanilla render distance, simulation distance, entity distance scaling, FPS cap, VSync, cloud quality, particle density, entity shadows, and ambient occlusion; the performance panel scrolls within a clipped viewport.
- One-click Max FPS, Balanced, and Visuals profiles also set FPS cap, VSync, cloud quality, particle density, entity shadows, and ambient occlusion.
- Three persistent visual preset slots with save/load controls.
- Optional adaptive render-distance controller with target FPS, minimum/maximum bounds, sustained-load thresholds, and cooldown. Off by default.
- All old gameplay-module registries, combat/movement logic, ESP renderers, and anti-cheat/server-plugin source removed from this branch.

## CI verification

- GitHub Actions run `#148` passed for commit `1755c97f69d24dae8a5c52152cb09582f0e22af3`; Java 21 Gradle compilation, runtime JAR packaging, and artifact upload succeeded.
- Verified artifact: `ApexClient-0.7.0-alpha`, 71,448 bytes, SHA-256 `8d7df33eb41767f10bd20bedc7affc51ca3e6c849f6787355bf0a9b9806e5c0f`.

- GitHub Actions run `#146` passed for commit `82d919311725e0d90fc02884094528859fb3ce32`; Gradle compilation, runtime JAR packaging, and artifact upload all succeeded.
- Verified artifact: `ApexClient-0.7.0-alpha`, 60,482 bytes, SHA-256 `1e6de3803a100187c1e7f7dddaa6a14c69a7972ed247fab0cbc93689385fca18`.
- Run `#145` also passed for the proportional full-screen scaling and pointer hit-testing update. Runs `#137`–`#146` passed for the recent HUD, crosshair, and responsive UI work.
- CI validates compilation and JAR packaging; it does not replace in-game smoke testing or measured performance comparisons.

## Still pending before release

- In-game check of screen layout at multiple GUI scales and aspect ratios.
- In-game verification of the viewmodel mixin and 3D player preview.
- Manual performance comparison on target hardware and a representative mod set.
- Localized per-panel refraction is not implemented; the UI uses Minecraft's built-in scene blur plus translucent layered glass surfaces. In-game interaction/rendering smoke tests remain required.

Do not treat this alpha as release-ready until CI and in-game testing pass.
