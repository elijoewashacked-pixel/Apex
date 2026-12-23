# Apex Client 0.9.2-alpha

A visual-only Fabric client for Minecraft Java 1.21.11 (Java 21).

## Scope

Apex is limited to interface customization, HUD presentation, screenshots and local performance tools. It does not include movement exploits, combat automation, reach modification, packet/knockback manipulation, entity or block ESP, tracers, container highlighting, or X-ray.

## Features

- Three selectable interface themes: Kawaii, Gothic, and Apex Triumph.
- Responsive 760×470 configuration interface with scaled pointer and drag handling.
- HUD customization, draggable placement, animation controls, and HUD appearance sharing.
- Performance Monitor with FPS and frame-time telemetry.
- Adaptive workload and low-impact overlay rendering controls.
- Local Fullbright display preference.
- Right Shift opens the Apex interface.

## Build

Use Java 21 and run:

```bash
gradle clean build --no-daemon
```

The runtime JAR is produced in `build/libs`. The GitHub Actions workflow builds and uploads the remapped runtime JAR.

## Safety and compatibility

The runtime registers only the menu key and the local display preference. No gameplay movement, combat, interaction, targeting, or world-information overlay hooks are installed. Server-side gameplay remains controlled by the server.
