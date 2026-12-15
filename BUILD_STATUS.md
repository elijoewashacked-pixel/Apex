# Build Status — Apex Client 0.6.8-alpha

- Minecraft: 1.21.11
- Java target: 21
- Fabric Loader / API / Loom: versions pinned in `gradle.properties` and `build.gradle`

## 0.6.8 performance changes

- GUI RGB outlines now use eight bounded fills per glow layer instead of allocating a per-pixel point path on every rendered frame.
- Module tick work is paused while the configuration GUI is open; temporary overrides are restored until the menu closes.
- World ESP and Block ESP scanning are skipped while the configuration GUI is open.
- Block ESP retains at most 256 targets and scans at most 12 chunk sections per game tick, independent of client FPS.
- Nearest-target results are published/sorted every 24 scanned sections or at scan completion.
- Rejected Block ESP candidates no longer allocate temporary `BlockPos` / `BlockMark` objects.
- In-progress scans tolerate up to 32 blocks of horizontal movement before restarting.

## Checks performed in this environment

- Static source invariants for the low-allocation GUI border: passed.
- Static source invariants for tick-based Block ESP budgeting and GUI pause behavior: passed.
- Java source brace-balance checks for the three edited source files: passed.
- `fabric.mod.json` parsing: passed.
- POM XML parsing: passed (the active Fabric build remains Gradle).
- Gradle workflow artifact/version consistency: passed.
- YAML resource parsing: passed.
- Full Gradle/Fabric build: not run; Gradle is not installed in this environment.
- In-game FPS and runtime verification: not run; no live Minecraft client is available here.

Run the included GitHub Actions workflow. Expected artifact: `build/libs/apex-client-0.6.8-alpha.jar`.
