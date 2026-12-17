# Apex Visual Client — Build Status

- Target Minecraft: 1.21.11
- Java: 21
- Current version: 0.7.0-alpha
- Gradle/Loom versions: pinned in the root build files
- Working branch: `visual-client-redesign` (the `main` branch is untouched)

## Implemented

- Converted the branch to a visual-only client and removed the old gameplay/anti-cheat implementation from this build branch.
- Six-section circular navigation with precomputed scanline and border geometry, accent gradients, and animated page transitions.
- Ten material themes, independent accent/secondary color palettes, animated hover feedback, and an optional Minecraft background-blur pass.
- Customizable FPS/coordinate HUD with text-only default, optional panel, dynamic two-color fade, visibility fade, opacity, scale, and X/Y positioning.
- HUD text sampling is throttled to 10 updates per second rather than formatting coordinates every rendered frame.
- Draggable settings sliders and a live HUD canvas that lets users drag the HUD element into position with edge/center snapping; preferences are written when the interaction finishes rather than on every drag event.
- First-person viewmodel position/rotation/scale transforms and configurable forward/back swing animation.
- Live 3D player/held-item reference preview on the viewmodel page.
- Performance panel detects Sodium, Lithium, FerriteCore, ImmediatelyFast, EntityCulling, ModernFix, and Dynamic FPS when installed; it also plots a rolling 30-second in-world FPS history and reports current, average, and low samples. The monitor pauses sampling while menus are open so the dashboard does not measure its own UI cost.
- Performance controls adjust vanilla render distance, simulation distance, entity distance scaling, entity shadows, and ambient occlusion.
- One-click Max FPS, Balanced, and Visuals profiles.
- Three persistent visual preset slots with save/load controls.
- Optional adaptive render-distance controller with target FPS, minimum/maximum bounds, sustained-load thresholds, and cooldown. Off by default.
- All old gameplay-module registries, combat/movement logic, ESP renderers, and anti-cheat/server-plugin source removed from this branch.

## CI verification

- GitHub Actions run `#102` passed for commit `6904620c18452e08ba3f69accc8cf34c3c5dbcb1`; the Gradle build, runtime JAR packaging, and artifact upload all completed successfully.
- Earlier runs `#94`–`#101` also passed, covering radial geometry caching, the 3D player preview, performance monitor, HUD layout editor, and adaptive render-distance controller.
- CI validates compilation and JAR packaging; it does not replace in-game smoke testing.

## Still pending before release

- In-game check of screen layout at multiple GUI scales and aspect ratios.
- In-game verification of the viewmodel mixin and 3D player preview.
- Manual performance comparison on target hardware and a representative mod set.
- A dedicated isolated first-person arm/item preview and true per-panel refraction are not implemented yet.

Do not treat this alpha as release-ready until CI and in-game testing pass.
