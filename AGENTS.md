# Apex Client — Development Instructions

## Project identity
- This repository is Apex Client, a Fabric client mod for Minecraft Java 1.21.11.
- Use Java 21 and Gradle with Fabric Loom. Do not use Maven to build the client.
- Main package: com.apex.client. This is separate from the Paper-based Apex AC plugin; never mix their source, dependencies, or package names.

## Source-of-truth rules
- Always inspect the latest target branch before editing.
- Preserve existing user changes and unrelated files.
- Make focused changes; avoid replacing whole classes/configuration without necessity.
- Check the Minecraft 1.21.11 mappings and existing project patterns before changing rendering or GUI APIs.
- Never claim something is fixed or tested unless the corresponding test actually passed.

## Build and verification
- Required command: gradle clean build --no-daemon --stacktrace
- Use Java 21.
- Prefer a development branch and pull request; do not force-push or rewrite main.
- After a code change, run the Gradle build through GitHub Actions and inspect its result.
- A successful compile is not proof of in-game behavior. Clearly distinguish compilation, automated tests, and in-game verification.

## Rendering and performance
- Keep the custom GUI blur-free.
- Use the correct 1.21.11 vertex format and populate all required vertex elements for line rendering, including line width when the selected pipeline requires it.
- Validate the world-render event stage, buffer lifetime/flush behavior, camera-relative transforms, depth test, and module enable-state gating.
- Keep render work bounded and avoid per-frame expensive allocations or world scans.
- ESP/block scans must use loaded chunks only and must never force-load chunks.

## GUI direction
- Use a compact searchable categorized dropdown/accordion module browser.
- Retain the dark navy theme and animated RGB accents.
- RGB borders/glow must follow rounded panel/card geometry, including corners; do not draw square frames around rounded panels.
- Keep controls, labels, spacing, scrolling, and category expansion readable and consistent.
- Avoid blur and excessive glow.

## Feature correctness
- Module toggles must connect to actual implementations; no placeholder toggles.
- Tracers must draw visible lines when enabled and valid targets exist. Verify target collection, render callback, vertex format, buffer flush, camera origin, and depth behavior.
- Block tracers must clearly document their dependency on Block ESP selections/settings.
- Client-side movement/combat/reach effects remain subject to server authority; do not promise server-side effects from client-only code.

## Completion checklist
1. Inspect relevant source and current branch state.
2. Identify the root cause before editing.
3. Make the smallest complete fix.
4. Add/update tests where practical.
5. Run Gradle build and inspect CI result.
6. Review the diff for accidental changes.
7. Report changed files, exact build/test status, and remaining in-game checks.
