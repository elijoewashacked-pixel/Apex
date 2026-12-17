# APEX Visual Client 0.7.0-alpha

Apex is now a **visual-only Fabric client** for Minecraft Java 1.21.11.

The project is focused on interface design, HUD personalization, material themes, animation, and first-person presentation. Gameplay automation and gameplay-manipulation modules are not part of this project.

## Current visual systems

- **Radial studio navigation:** a six-section circular menu with animated selection and Minecraft item-texture icons.
- **Material presets:** Liquid Glass-inspired, Frosted Glass, Glassmorphism, Neumorphism, Skeuomorphic, Flat, Material, Clay, Aurora, and Holographic treatments.
- **HUD editor:** toggle the HUD, remove its background entirely, enable animated two-color transitions, configure fade in/out, show FPS and coordinates, and adjust scale and position.
- **Viewmodel controls:** live first-person X/Y/Z offsets, rotation, scale, and a forward/back swing animation.
- **Motion controls:** animation speed and reduced-motion options.
- **Persistent settings:** visual preferences save to \`config/apex-visuals.json\`.

The material presets use Minecraft's screen-background blur pass with layered translucent surfaces, edge highlights, and accent lighting. They do not claim custom per-panel refraction or physically simulated glass.

## Open the studio

Press **Right Shift** in-game.

## Build

Requirements: Java 21 and Gradle 9.9.3.

\`\`\`bash
gradle clean build --no-daemon
\`\`\`

The runtime JAR is produced under \`build/libs/\`. GitHub Actions also uploads the runtime JAR as an artifact.

## Compatibility

- Minecraft: 1.21.11
- Fabric Loader / Fabric API: versions pinned in \`gradle.properties\`
- Java: 21

## Design notes

- No bottom-right floating action button is included.
- The HUD defaults to text-only with no background.
- Viewmodel sliders affect the actual first-person hand/item transform while in-game; the editor displays the currently held item as a quick visual reference.
- The radial selector is a navigation interface for visual settings, not a gameplay inventory.
