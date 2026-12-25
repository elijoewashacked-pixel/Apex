# APEX Visual Client — Build Status

- Target Minecraft: 1.21.11
- Java: 21
- Current version: 0.12.23
- Working branch: `feat/hud-49-classic-097-ui`
- The `main` branch is not modified by this work.

## Implemented source features

- Optional Tools-page chat search overlay and extended 500-entry chat history, each independently enabled and saved in the client config.

- Six-section visual studio with GTA-style radial navigation or Studio tabs.
- Ten backend-neutral material themes, independent accent and secondary palettes, plus optional Minecraft menu background blur.
- Shader-backed Liquid Glass was removed: its renderer class, three fragment shaders, and panel capture path are no longer used. The former first theme is now Satin Acrylic; the other translucent themes use ordinary Minecraft GUI drawing.
- Shared GUI appearance controls for surface opacity and corner roundness.
- Lightweight UI mode that skips decorative shadows, reduces selected animation work, and suppresses menu blur.
- HUD editor with separate PvP and Quality-of-Life sections. PvP widgets: left/right CPS, press-reactive keystrokes, and attack-cooldown meter. QoL widgets: direction and per-piece armor durability alongside FPS, coordinates, ping, world time, and biome. Every widget supports independent drag placement, snapping, scale, opacity, custom/theme color, dynamic color, and backgrounds.
- Redesigned live Armor HUD with vertical and horizontal layouts, left/right or above/below durability placement, current equipment and held-item textures, real remaining-durability numbers, smoothed bars, configurable sizing/spacing, auto warning colors, color palettes, optional offhand, independent equipment-row visibility, and direct editing/dragging.
- Compact PvP widgets following EvergreenHUD's modular approach: small left/right CPS chips, compact keystrokes without a large heading, and a reduced attack cooldown meter.
- Vanilla scoreboard editor scales and repositions the real live sidebar, with persistent X/Y offsets.
- Live viewmodel editor with main-hand/off-hand position and rotation settings, scale, and configurable front/back swing speed, duration, intensity, depth, pitch, easing, and transition speed.
- Dedicated Hit Color editor with enable toggle, RGB color, coverage/opacity/intensity, fade timings, transition smoothing, blend modes, real-time color preview, and isolated reset.
- Separate Hit Swing Animation editor with its own reset-to-original action. Hit tint is applied in the entity render pipeline and does not alter hit detection, damage, or hitboxes.
- Third-person Freelook and Fullbright source implementations.
- Performance page with Competitive, Balanced, and Visuals graphics profiles; Competitive also disables blur and UI animation and lowers render load. Includes adaptive render distance, optimization-mod detection, 30-second FPS history, and current/average/low FPS plus derived frame-time readings.
- Contrast diagnostic caching, precomputed rounded-corner masks, and Lightweight UI rendering reductions.

## CI and release verification

Always check the GitHub Actions run for the exact latest branch commit before using an artifact. A successful compile/JAR packaging run does not replace in-game smoke tests or measured performance comparisons.

## Still requires manual Minecraft testing

- Third-person camera orbit and independent player-body direction.
- Fullbright lightmap behavior across worlds, menus, and different lighting conditions.
- UI appearance, mouse hit-testing, armor layout rendering, real scoreboard dragging, hit-color effect and HUD/viewmodel editor interaction at multiple GUI scales.
- VulkanMod compatibility and FPS/frame-time comparisons on a representative mod set.
- Confirmation that visual profiles behave sensibly across different display refresh rates and hardware.

APEX does not promise a specific FPS increase. Results depend on the GPU, CPU, driver, display cap, resource packs, shaders, world, and other installed mods.
