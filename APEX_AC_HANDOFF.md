# APEX AC — Project Handoff (0.5.0-alpha)

This file is the concise continuation brief for another AI/developer. The full implementation and phase documents are included in this project.

## Fixed targets

- Minecraft Java Edition 1.21.11
- Paper 1.21.11
- Java 21
- Maven
- Server RAM allocation: 11 GB total (not a plugin-only budget)
- Group/artifact/version: `com.apexac:apex-ac:0.5.0-alpha`

## Current source state

- Phase 1 foundation: source present (four batches); real Maven/Paper runtime acceptance pending.
- Phase 2 engine: Batches 5–9 source components present (movement, combat, optional PacketEvents, violation/evidence, check framework/API); real compile/runtime verification pending.
- Phase 3 checks: deliberately partial. Seven concrete registered checks are `reach`, `autoclicker`, `noswing`, `multiaura`, `wallhit`, `packet-sanity`, and `timer`. All are disabled by default. The rest are deferred, not fake implementations.
- Phase 4 admin/integrations: alerts, commands, SQLite, Discord webhook adapter, punishment dispatcher and public API source present. Automatic mitigation is not wired. Punishments are disabled by default and command list is empty.
- Phase 5: Java 21 pure-core compilation/smoke testing, POM XML parsing, YAML parsing and consistency checks passed. Maven/JUnit, real Paper runtime, integration, performance and false-positive testing remain pending.

## First task when resuming

Run this from the project root with JDK 21 and network access:

```bash
mvn --batch-mode -U clean verify
```

Fix the actual compiler/test errors before adding more checks. Do not claim the build passed unless the command completes successfully.

## Non-negotiable engineering rules

1. Preserve the `com.apexac` package and inspect the current source before modifying it.
2. Do not invent Paper or PacketEvents APIs; use exact 1.21.11 documentation/artifacts.
3. Do not register empty or placeholder checks.
4. Do not enable checks, automatic setbacks, packet cancellation or punishments by default.
5. Treat `Player.isOnGround()` as client-reported/untrusted telemetry, not ground truth.
6. Account for latency, TPS drops, teleports, knockback, collisions, attributes, effects, fluids, mounts and world changes.
7. Keep player histories, evidence, packet queues and database queues bounded.
8. Keep Bukkit operations on the primary thread; keep JDBC and HTTP I/O off it.
9. Return complete files and exact paths; update `PROJECT_STATUS.md`, phase status docs and `docs/PHASE_COMPLETION_MATRIX.md`.
10. Work one batch at a time and report actual test results. False-positive control matters more than finishing a checklist quickly.

## Concrete checks presently registered

- `reach`: conservative server-confirmed hit distance heuristic; not a lag-compensated rewind simulator.
- `autoclicker`: experimental attack cadence review heuristic; packet jitter affects it.
- `packet-sanity`: narrow invalid movement packet-value check; PacketEvents required.

All seven remain disabled by default. See `docs/IMPLEMENTED_CHECKS.md` and `docs/DEFERRED_CHECKS.md`.

## Authoritative progress files

- `PROJECT_STATUS.md`
- `PHASE1_STATUS.md` through `PHASE5_STATUS.md`
- `docs/PHASE_COMPLETION_MATRIX.md`
- `docs/VALIDATION_REPORT.md`
- `docs/AI_HANDOFF.md`
- `README.md`
