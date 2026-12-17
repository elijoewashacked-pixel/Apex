# Apex Visual Client — Build Status

- Target Minecraft: 1.21.11
- Java: 21
- Current version: 0.7.0-alpha
- Gradle/Loom versions: pinned in the root build files

## Implemented in the visual-client conversion branch

- Replaced the old gameplay module tick controller with a visual-only menu keybind and HUD registration.
- Added a radial six-section navigation menu with animated hover selection and item-texture icons.
- Added material preset selection.
- Added persistent HUD settings for background visibility, dynamic two-color color transitions, fade transitions, FPS/coordinates visibility, opacity, scale, and position.
- Added first-person viewmodel position, rotation, and scale transforms.
- Replaced the vanilla swing transform with a compact forward/back motion controlled by swing intensity.
- Removed old gameplay-module registries, combat/movement logic, ESP renderers, and unrelated anti-cheat/server-plugin source from the build branch.
- Removed the old gameplay-module mixin registrations.

## Verification status

- Source changes have been committed to the \`visual-client-redesign\` branch.
- Full Gradle build: first CI attempt exposed 1.21.11 GUI matrix API incompatibilities; those calls have been corrected and a fresh CI run is being triggered.
- In-game rendering, visual polish, and performance verification: pending.
- Per-panel refraction and a dedicated 3D viewmodel preview are not implemented in this pass; the viewmodel transforms themselves apply in-game, and the editor shows a held-item reference preview.

Do not treat this alpha as release-ready until the CI build and an in-game test pass.
