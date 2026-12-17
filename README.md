# Apex Visuals 1.0.0-alpha

A visual-only Fabric client for Minecraft Java 1.21.11, built with Java 21.

Apex focuses on presentation and personalization. It does not include combat automation, movement manipulation, player or entity tracking, ESP, x-ray, reach modification, or other gameplay-advantage systems.

## Visual Studio

Open the Apex interface with **Right Shift**. The visual studio includes:

- A GTA-inspired selection-style home screen with animated hover elevation and highlighted cards.
- Ten visual design presets: Liquid Glass, Glassmorphism, Neumorphism, Skeuomorphism, Flat Design, Material Design, Claymorphism, Aurora UI, Holographic UI, and Frosted Glass UI.
- A live theme preview with accent swatches and controls for surface opacity, frosted sheen, corner radius, selection glow, motion speed, spacing, UI scale, border weight, icon scale, and shadow depth.
- Theme profile save, duplicate, rename, import, and export. Theme JSON is copied to and read from the clipboard.
- Independent informational HUD widgets for FPS, ping, coordinates, estimated server TPS, direction, keystrokes, and armor. Use **F8** to edit HUD placement in-world.
- Main-hand and offhand viewmodel placement, scale, rotation, forward/back swing travel, swing speed, and slow swing.
- Presentation preferences for reduced motion, animated backdrop, and menu vignette.

Visual settings are stored in `config/apex-client.json`. Existing HUD and viewmodel values are migrated where possible; legacy module toggles are intentionally not restored.

## Repository scope

The active source tree contains only the visual client. Duplicate client copies and the unused Paper anti-cheat resources and tests have been removed; the project no longer carries the old anti-cheat-specific Gradle test exclusion.

## Design and rendering notes

The frosted-glass controls render translucent surfaces and highlights using the existing Minecraft GUI pipeline. They do not claim to run a Gaussian or post-processing blur shader. This avoids the previous global-blur crash path.

The HUD TPS value is an estimate based on server time-update packets. It displays `--` until enough timing data has been observed; it is not a server-provided MSPT metric.

The swing travel effect adds a smooth forward/back translation to the local first-person item presentation. It does not alter attack cooldowns, inputs, packets, or server combat behavior.

## Build

Use the repository's GitHub Actions Gradle workflow to build the Fabric mod. The output JAR is intended for Minecraft 1.21.11 with Java 21.


## Radial inventory and HUD controls

- Press **V** to open the GTA-inspired nine-slot radial hotbar. Move the cursor to a slot and click to select it, or use **1–9** for direct selection. The wheel displays the actual contents and stack counts of the player's hotbar.
- Open Apex with **Right Shift** and choose **HUD** to configure each widget independently: background on/off, static or animated theme colour, fade-in/fade-out, and a custom colour swatch. **F8** enters the in-world drag editor.
- The **View** page now includes a responsive first-person placement guide with the current main-hand/offhand item. The guide responds to position, rotation, depth, and scale sliders while you tune the live in-game viewmodel.
