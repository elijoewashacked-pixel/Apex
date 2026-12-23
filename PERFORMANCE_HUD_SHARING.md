# Apex 0.7.0-alpha — Performance and HUD Sharing

## Performance category
- Adaptive Workload uses a smoothed frame-time estimate to change Apex's block-overlay scan budget, retained block-target cap, and tracer cap.
- Overlay Culling bounds the range of Apex entity ESP/tracers.
- Low-Impact Rendering applies stricter limits to Apex-owned overlay work.
- HUD Animation Throttling limits active-module transition updates to about 30 updates per second; the HUD is still drawn at Minecraft's normal render cadence.
- Performance Monitor displays smoothed FPS, frame time, and Java heap usage.
- Block Scan Optimizer keeps scanning tick-based and bounded. It uses already-loaded client chunks and does not force chunk loads.

## Adjustable values
The Performance tab controls block sections scanned per tick, retained block outlines, block tracer count, and entity overlay range. Settings are saved in config/apex-client.json.

## HUD sharing
The Customize tab exports a clipboard code with the APEXHUD1 prefix and a timestamped .apexhud file in config/apex/hud-shares. Import reads a valid clipboard share first, otherwise the newest .apexhud file in that folder. The format includes HUD visibility, style, accent, animations, X/Y position, and scale. Gameplay module toggles and other config values are excluded. Imported values are validated, version-checked, and clamped.

## Scope and limitations
These optimizations reduce Apex-owned overlay work; they are not a replacement for Minecraft renderer optimizations, Sodium, GPU drivers, or JVM tuning. The current client does not own a particle engine, font renderer, shader-reload pipeline, lightmap pipeline, or native direct-memory allocator, so those Dawn-specific implementation details were not copied as fake settings. Full CI compilation and in-game FPS testing are still required before calling this build stable.


## HUD editor
- The Customize tab includes a draggable HUD-position preview. Dragging it updates the actual HUD X/Y coordinates and saves them on release; the existing quick-step controls remain available for smaller adjustments.

## Frame-pacing telemetry (0.8.0-alpha)
- The Performance tab now shows average FPS, an approximate rolling 1% low, worst observed frame time, and stutters (frames at or above 50 ms) counted over the previous minute.
- The Performance Monitor HUD uses a two-line, width-clamped display and refreshes its formatted text twice per second to avoid formatting strings on every rendered frame.
- Adaptive Workload considers the lower of average FPS and the rolling 1% low when choosing Apex's bounded overlay workload. It still does not change Minecraft's core renderer or guarantee a whole-game FPS increase.
