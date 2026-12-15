# Build Status — Apex Client 0.4.0-alpha

- Minecraft: 1.21.11
- Java target: 21
- Fabric Loader: 0.18.1
- Fabric API: 0.141.1+1.21.11
- Fabric Loom: 1.14.10

## Checks performed in this environment

- Java 21 compilation against temporary API stubs: passed. This checks Java syntax and internal source consistency, but is not a real Fabric/Minecraft compile.
- `fabric.mod.json` parsing: passed.
- Workflow YAML parsing: passed.
- Gradle version and artifact-name consistency: passed.
- Synthetic test UI and command references removed from active source: passed.
- Full Gradle build: not run; Gradle is not installed in this environment.
- In-game runtime test: not run.

Run `gradle --no-daemon clean build` through the included GitHub Actions workflow. Expected remapped artifact: `build/libs/apex-0.4.0-alpha.jar`.
