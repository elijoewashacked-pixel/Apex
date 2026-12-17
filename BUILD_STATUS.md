# Apex Visual Client — Build Status

- Target Minecraft: 1.21.11
- Java: 21
- Current version: 0.7.0-alpha
- Gradle/Loom versions: pinned in the root build files
- Working branch: `visual-client-redesign` (the `main` branch is untouched)

## Implemented

- Converted the branch to a visual-only client and removed the old gameplay/anti-cheat implementation from this build branch.
- Six-section circular navigation with precomputed scanline geometry to avoid per-frame radial trigonometry.
- Ten material themes, animated hover feedback, and an optional Minecraft background-blur pass.
- Customizable FPS/coordinate HUD with text-only default, optional panel, dynamic two-color fade, visibility fade, opacity, scale, and X/Y positioning.
- HUD text sampling is throttled to 10 updates per second rather than formatting coordinates every rendered frame.
- Draggable settings sliders and a live HUD canvas that lets users drag the HUD element into position; preferences are written when the interaction finishes rather than on every drag event.
- First-person viewmodel position/rotation/scale transforms and configurable forward/back swing animation.
- Live 3D player/held-item reference preview on the viewmodel page.
- Performance panel detects Sodium, Lithium, FerriteCore, ImmediatelyFast, EntityCulling, ModernFix, and Dynamic FPS when installed; it also plots a rolling 30-second FPS history and reports current, average, and low samples.
- Performance controls adjust vanilla render distance, simulation distance, entity distance scaling, entity shadows, and ambient occlusion.
- One-click Max FPS, Balanced, and Visuals profiles.
- Optional adaptive render-distance controller with target FPS, minimum/maximum bounds, sustained-load thresholds, and cooldown. Off by default.
- All old gameplay-module registries, combat/movement logic, ESP renderers, and anti-cheat/server-plugin source removed from this branch.

## CI verification

- GitHub Actions run `#90` completed successfully for source commit `eb0f1cae946bd90c2b8237fc98da62ba7e7201a5`.
- Run `#92` is testing the additional entity-shadow and ambient-occlusion controls.
- The next run will verify the latest viewmodel-preview and blur changes as well.
- CI validates compilation and JAR packaging; it does not replace in-game smoke testing.

## Still pending before release

- In-game check of screen layout at multiple GUI scales and aspect ratios.
- In-game verification of the viewmodel mixin and 3D player preview.
- Manual performance comparison on target hardware and a representative mod set.
- A dedicated isolated first-person arm/item preview and true per-panel refraction are not implemented yet.

Do not treat this alpha as release-ready until CI and in-game testing pass.
