# Apex Client 0.9.7-alpha

A visual-only Fabric client for Minecraft Java 1.21.11, built for Java 21.

## Design goals

Apex focuses on a polished, responsive interface and lightweight client-side presentation tools. It does not include movement exploits, combat automation, reach changes, packet or knockback manipulation, ESP, tracers, container highlighting, or X-ray.

## Interface

- Live theme previews: every theme card displays its own colors, border, shadow and corner treatment before selection.

- Thirteen distinct appearance presets: Kawaii, Gothic, Apex Triumph, Liquid Glass, Glassmorphism, Neumorphic, Skeuomorphic, Flat/Solid, Material, Claymorphic, Aurora, Holographic, and Frosted Glass.
- Theme-specific surface radii and border treatments, plus independently adjustable primary and secondary accent colors.
- Responsive 760×470 logical interface with scaled pointer coordinates and proportional control layout.
- HUD Editor opens directly from Right Shift and includes drag positioning, style, animation, visibility, scale, brightness and monitor controls, plus HUD appearance sharing.
- Legacy active-module and performance overlays are hidden by default on upgrade; both remain optional and can be re-enabled.
- HUD widgets for current FPS, block coordinates, facing direction, connection ping, and live keystrokes.
- Active-module HUD controls for alphabetical sorting, compact spacing, row backgrounds, text shadow, and visible-entry limits.
- Performance panel with rolling FPS, frame-time, 1% low approximation, worst-frame, and stutter telemetry.

## Performance and F3

Apex uses precomputed module views and fixed-size telemetry buffers to avoid avoidable per-frame list and sample allocations. Adaptive Workload, Low-Impact Rendering, and HUD Animation Throttling adjust only Apex-owned HUD animation cadence; they do not change Minecraft simulation, player input, networking, world rendering, or another mod's work.

When the Minecraft F3 debug overlay is open, Apex skips its own HUD drawing and resets its frame-time baseline so the debug overlay interval is not counted as an Apex frame hitch. This removes Apex HUD overhead while F3 is open; it cannot eliminate the cost of Minecraft's own debug overlay or other mods' debug renderers.

## Compatibility

- Minecraft 1.21.11
- Fabric Loader 0.20.1 or newer compatible loader
- Fabric API for 1.21.11
- Java 21

Apex uses Fabric APIs for HUD registration and does not inject into third-party renderer internals. This is intended to reduce conflicts with other client mods and renderers, but it is not a guarantee that every mod combination or graphics driver is compatible. Test new combinations in a separate instance before relying on them.

## Build

Use Java 21 and run:

```bash
gradle clean build --no-daemon
```

The runtime JAR is produced in `build/libs`. GitHub Actions builds and uploads the remapped runtime JAR for each branch update.

## 0.9.6-alpha

- Added live preview swatches and theme-specific corner treatments to the appearance library.
