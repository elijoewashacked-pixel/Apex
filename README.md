# APEX Visual Client 0.9.7

Apex is a **visual-first Fabric client** for Minecraft Java 1.21.11, with an optional crystal-removal prediction feature for supported PvP servers.

The project focuses on interface design, HUD personalization, material themes, first-person presentation, and practical client-side performance controls. The crystal optimizer is narrowly scoped to local entity cleanup after a successful hit; it does not automate aiming, clicking, or attacks.

## Current visual systems

- **Selectable navigation layouts:** switch between a horizontal Studio tab bar and the six-section GTA-style radial wheel from Motion settings. The radial wheel has click-locked selection, independent hover feedback, cached item icons and geometry; both layouts use the same HUD/theme/viewmodel/performance pages.
- **Material presets:** Satin Acrylic, Frosted Glass, Translucent Glass, Neumorphism, Skeuomorphic, Flat, Material, Clay, Aurora, and Holographic treatments, with independent accent and secondary color palettes. All APEX material surfaces use backend-neutral GUI drawing; none require custom framebuffer sampling or APEX fragment shaders.
- **Self cosmetic aura:** optional, depth-tested dual rings and orbit sparks around the local player only; disabled by default.
- **HUD editor:** toggle the HUD, remove its background entirely, enable animated two-color transitions, configure fade in/out, show FPS, coordinates, network ping, world time, and biome, and adjust scale and full-screen position with sliders or a live drag-and-drop preview with edge/center snapping. During editing, enabled widgets appear at their actual game positions and the selected disabled widget gets a dim editor-only preview. The HUD clamps its scaled bounds to the screen, and its settings list scrolls on shorter displays. The editor has separate **PvP HUD** and **Quality of Life** sections. PvP widgets include left/right CPS, press-reactive WASD/mouse/modifier keystrokes, and an attack-cooldown meter; QoL widgets include direction and per-piece armor durability alongside FPS, coordinates, ping, world time, and biome. CPS click flashes and pressed-key colors use each widget's theme/custom color and its dynamic-color toggle. Widgets remain independently draggable, resizable, recolorable, and saved in presets. The dedicated editor hides vanilla HUD overlays while retaining Apex's draggable telemetry elements, then restores the previous Hide GUI state on exit.

- **Clean HUD edges:** no shared border is drawn around every HUD element. Neon glow remains available for text, while purpose-built widgets such as keystrokes keep their own individual keycap styling.
- **Frosted HUD overlays:** each telemetry widget can use its own translucent overlay with a soft top sheen, bright upper rim, faint lower rim, and theme-colored side accent. The widget's individual background-opacity control drives the effect; no legacy active-module list is imported.

- **Cinematic hold zoom:** the C-key zoom uses a two-stage interpolation model inspired by Zoomify: client ticks advance previous/current transition states, and Minecraft's render-tick progress interpolates between them for each rendered FOV frame. Quintic smootherstep easing and logarithmic magnification interpolation preserve a soft, proportional zoom. Zoom-in and zoom-out have separate tuned durations; the standard Minecraft FOV pipeline keeps the effect renderer-independent.
- **Custom crosshair:** optional vanilla-crosshair replacement with dot, plus, ring, and square styles; size, gap, stroke thickness, opacity, and theme accent color are adjustable. It is disabled by default.
- **Crystal Optimizer Studio:** optional client-side crystal cleanup prediction based on Marlow's Crystal Optimizer. After a hit that passes the attack-damage and world-border checks, the crystal is hidden locally so the next placement is not blocked while waiting for the server's removal update. Server block-sequence acknowledgements release the local tombstone early; a 30-client-tick timeout is the fallback. Compatible servers can opt Apex out for the connection, and Apex acknowledges the opt-out. The optional Keep Broken Crystal Visible setting leaves the entity rendered while still allowing local targeting/placement cleanup. No auto-aim, auto-clicking, or automated attacks are added. See [third-party notices](THIRD_PARTY_NOTICES.md) and the included MIT license.
- **Live viewmodel studio:** the viewmodel page retains a larger, clipped 3D player-skin portrait that cannot overlap its controls and adds an **EDIT LIVE** action. The dedicated transparent editor overlays the actual first-person world render, temporarily suppresses the Apex telemetry HUD and crosshair, and exposes separate main-hand and off-hand X/Y/Z, rotation, and scale controls plus shared swing intensity. Adjustments apply live and are saved on slider release or when the editor closes. The editor temporarily sets Hide GUI off so GameRenderer continues drawing the first-person hand/item, while a Gui render mixin hides the 2D vanilla HUD only. The player's previous Hide GUI state is restored when the editor closes.
- **Shield re-use response:** shortens Minecraft's four-tick right-click re-use delay to one tick only when a shield has actually started being used. Ordinary block placement and other item interactions retain vanilla timing; the server-side shield-disable cooldown and food-use duration are unchanged.
- **Motion & UI controls:** animation speed, reduced-motion mode, interface animation toggle, swing intensity, menu background blur, shared UI surface opacity, corner roundness, and a Lightweight UI mode that skips decorative shadows and reduces selected animation work.
- **Performance studio:** detects optional optimization mods already loaded in the instance, including VulkanMod, displays a 30-second in-world FPS history plus current/average/low FPS and derived frame-time readings, and provides editable render-distance, simulation-distance, entity-distance, FPS-cap, VSync, cloud-quality, particle-density, entity-shadow, and ambient-occlusion settings. The controls scroll inside their own panel, and unchanged control widgets are cached rather than rebuilt every frame.
- **Third-person Freelook:** hold a configurable key (Left Alt by default) to orbit the camera without changing the player's body direction. Toggle the feature and rebind the key from Right Shift → Motion & UI; the key choice is saved in `config/apex-visuals.json`.
- **Armor HUD:** editable equipment row for helmet, chestplate, leggings, and boots. Open **HUD → EDIT ARMOR HUD** to drag it anywhere, set X/Y, scale, slot spacing, durability bars, slot backgrounds, and background opacity. Settings persist in `config/apex-visuals.json`. The live editor also includes quick switches for the full APEX HUD and armor HUD, so visibility can be changed without leaving the editor.
- **Vulkan-friendly GUI:** APEX's GUI surfaces no longer depend on the removed custom Liquid Glass shader pipeline. This avoids that renderer compatibility path altogether; it does not claim to modify or optimize VulkanMod itself.
- **Connection (experimental):** an opt-in, read-only Sodium/VulkanMod detector in the Performance page. It reports which mods and versions are loaded. This first milestone does not bridge renderer backends or claim Vulkan+Sodium rendering; the switch can be left OFF with no diagnostics running.
- **Adaptive render distance:** optional controller which slowly adjusts vanilla render distance toward a target FPS using a minimum/maximum range and cooldown. Disabled by default.
- **One-click profiles:** Competitive, Balanced, and Visuals profiles adjust vanilla graphics options including render/simulation distance, entity distance, FPS cap, VSync, clouds, particles, shadows, and ambient occlusion. Competitive also disables menu blur, UI animation, and the cosmetic aura to reduce extra render work. They are starting points, not guaranteed FPS results; actual gains depend on hardware, drivers, shaders, resource packs, and the rest of the mod set.
- **Persistent preferences:** Apex visuals save to `config/apex-visuals.json`; three reusable visual presets are stored under `config/apex-presets/`; vanilla graphics options save to Minecraft's `options.txt`.

The former shader-backed Liquid Glass renderer and its fragment shaders have been removed. Satin Acrylic and the other translucent surfaces use Minecraft GUI primitives; Minecraft's own menu blur remains optional. The optional self aura draws two depth-tested cosmetic rings and orbit sparks around only the local player.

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
- VulkanMod: use VulkanMod without Sodium; Sodium's Fabric metadata rejects VulkanMod before APEX loads. APEX does not bundle or patch either renderer.
- Fabric Loader / Fabric API: versions pinned in `gradle.properties`
- Java: 21

## Design references

The interface takes UX inspiration from open-source Minecraft projects such as [NexUI](https://github.com/bitzzdev/NexUI) and [Huddable](https://github.com/Toakan-Network/Huddable): design studios, theme systems, draggable HUD placement, and snap guides. The performance work is informed by the general rendering-efficiency goals of [ImmediatelyFast](https://github.com/RaphiMC/ImmediatelyFast). These are references for ideas only; Apex does not copy their source code or bundle their implementations.

## Design notes

- No bottom-right floating action button is included.
- The HUD defaults to text-only with no background.
- The radial selector is a navigation interface for visual settings, not a gameplay inventory.
- Apex does not bundle unrelated optimizer mods; it includes the adapted Marlow crystal-cleanup implementation under its MIT license.
- In-game rendering, the first-person mixin, and actual performance gains still need manual testing in a Minecraft instance before release.


## Third-person Freelook and Fullbright

- **Third-person Freelook** holds an independent camera yaw and pitch while the player entity keeps its actual facing direction. The independent angles are supplied during vanilla camera setup so the third-person camera orbits around the player rather than rotating in place.
- **Fullbright** is an APEX-owned client-side lightmap override. While enabled, the world lightmap receives a white ambient contribution. It does not grant a potion effect, modify the server, overwrite the user's saved gamma setting, or turn off when chat and other screens open.
- Both features are client-side and can be disabled in APEX settings. Fullbright also has a default G keybind that can be changed in Minecraft's Controls menu.
