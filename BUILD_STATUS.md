# APEX Visual Client — Build Status

- Target Minecraft: 1.21.11
- Java: 21
- Current version: 0.7.0-alpha
- Working branch: `third-person-freelook-fullbright`
- The `main` branch is not modified by this work.

## Implemented source features

- Six-section visual studio with GTA-style radial navigation or Studio tabs.
- Ten backend-neutral material themes, independent accent and secondary palettes, plus optional Minecraft menu background blur.
- Shader-backed Liquid Glass was removed: its renderer class, three fragment shaders, and panel capture path are no longer used. The former first theme is now Satin Acrylic; the other translucent themes use ordinary Minecraft GUI drawing.
- Shared GUI appearance controls for surface opacity and corner roundness.
- Lightweight UI mode that skips decorative shadows, reduces selected animation work, and suppresses menu blur.
- HUD editor with independently configurable FPS, coordinates, ping, world time, and biome widgets; drag placement, alignment snapping, scale, opacity, color, and per-widget background options.
- Editable armor HUD with draggable placement, X/Y position, scale, slot spacing, optional durability bars, slot backgrounds, and background opacity; quick switches for the full APEX HUD and armor HUD remain available inside the editor.
- Live viewmodel editor with main-hand/off-hand position and rotation settings, scale, and swing intensity.
- Optional cosmetic aura; its vanilla render-pipeline accessor remains registered for the aura only, not for Liquid Glass.
- Third-person Freelook and Fullbright source implementations.
- Performance page with Competitive, Balanced, and Visuals graphics profiles; adaptive render distance; optimization-mod detection; 30-second FPS history; and current/average/low FPS plus derived frame-time readings.
- Contrast diagnostic caching, precomputed rounded-corner masks, and Lightweight UI rendering reductions.

## CI and release verification

Always check the GitHub Actions run for the exact latest branch commit before using an artifact. A successful compile/JAR packaging run does not replace in-game smoke tests or measured performance comparisons.

## Still requires manual Minecraft testing

- Third-person camera orbit and independent player-body direction.
- Fullbright lightmap behavior across worlds, menus, and different lighting conditions.
- UI appearance, mouse hit-testing, and HUD/viewmodel editor interaction at multiple GUI scales.
- VulkanMod compatibility and FPS/frame-time comparisons on a representative mod set.
- Confirmation that visual profiles behave sensibly across different display refresh rates and hardware.

APEX does not promise a specific FPS increase. Results depend on the GPU, CPU, driver, display cap, resource packs, shaders, world, and other installed mods.
