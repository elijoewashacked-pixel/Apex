# APEX Visual Client 0.7.0-alpha

Apex is a **visual-only Fabric client** for Minecraft Java 1.21.11.

The project focuses on interface design, HUD personalization, material themes, first-person presentation, and practical client-side performance controls. Gameplay automation and gameplay-manipulation modules are intentionally not part of this project.

## Current visual systems

- **Radial studio navigation:** a six-section circular menu with animated selection, Minecraft item-texture icons, and geometry cached once instead of recalculated on every frame. The full studio scales proportionally on smaller GUI canvases, with pointer hit-testing scaled to match.
- **Material presets:** Liquid Glass-inspired, Frosted Glass, Glassmorphism, Neumorphism, Skeuomorphic, Flat, Material, Clay, Aurora, and Holographic treatments, with independent accent and secondary color palettes.
- **Glass performance switch:** enable the Minecraft background-blur pass for the glass look, or disable it to reduce the menu's GPU cost.
- **HUD editor:** toggle the HUD, remove its background entirely, enable animated two-color transitions, configure fade in/out, show FPS, coordinates, network ping, world time, and biome, and adjust scale and full-screen position with sliders or a live drag-and-drop preview with edge/center snapping. The HUD clamps its scaled bounds to the screen, and its settings list scrolls on shorter displays.
- **Custom crosshair:** optional vanilla-crosshair replacement with dot, plus, ring, and square styles; size, gap, stroke thickness, opacity, and theme accent color are adjustable. It is disabled by default.
- **3D player preview:** the viewmodel page renders the current player model and held item as a live 3D reference. The X/Y/Z, rotation, scale, and front/back swing controls affect the actual first-person hand/item in-game; the preview is not an isolated first-person arm renderer.
- **Motion controls:** animation speed, reduced-motion mode, interface animation toggle, and swing intensity.
- **Performance studio:** detects optional optimization mods already loaded in the instance, including VulkanMod, displays a 30-second in-world FPS history with current/average/low readings, and provides editable render-distance, simulation-distance, entity-distance, FPS-cap, VSync, cloud-quality, particle-density, entity-shadow, and ambient-occlusion settings. The controls scroll inside their own panel, and unchanged control widgets are cached rather than rebuilt every frame.
- **Adaptive render distance:** optional controller which slowly adjusts vanilla render distance toward a target FPS using a minimum/maximum range and cooldown. Disabled by default.
- **One-click profiles:** Max FPS, Balanced, and Visuals profiles adjust vanilla graphics options including FPS cap, VSync, clouds, and particles. They are starting points, not guaranteed FPS results; actual gains depend on hardware, drivers, shaders, resource packs, and the rest of the mod set.
- **Persistent preferences:** Apex visuals save to `config/apex-visuals.json`; three reusable visual presets are stored under `config/apex-presets/`; vanilla graphics options save to Minecraft's `options.txt`.

The material presets use Minecraft's background-blur pass with layered translucent surfaces, edge highlights, and accent lighting. They do not claim custom per-panel refraction or physically simulated glass.

## Open the studio

Press **Right Shift** in-game.

## Build

Requirements: Java 21 and Gradle 9.9.3.

```bash
gradle clean build --no-daemon
```

The runtime JAR is produced under `build/libs/`. GitHub Actions also uploads the runtime JAR as an artifact.

## Compatibility

- Minecraft: 1.21.11
- Fabric Loader / Fabric API: versions pinned in `gradle.properties`
- Java: 21

## Design references

The interface takes UX inspiration from open-source Minecraft projects such as [NexUI](https://github.com/bitzzdev/NexUI) and [Huddable](https://github.com/Toakan-Network/Huddable): design studios, theme systems, draggable HUD placement, and snap guides. The performance work is informed by the general rendering-efficiency goals of [ImmediatelyFast](https://github.com/RaphiMC/ImmediatelyFast). These are references for ideas only; Apex does not copy their source code or bundle their implementations.

## Design notes

- No bottom-right floating action button is included.
- The HUD defaults to text-only with no background.
- The radial selector is a navigation interface for visual settings, not a gameplay inventory.
- Apex does not bundle optional optimizer mods; it only detects compatible mods already loaded by Fabric.
- In-game rendering, the first-person mixin, and actual performance gains still need manual testing in a Minecraft instance before release.
