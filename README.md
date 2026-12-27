# CullBoost v1.0 Alpha 2

A client-side Fabric terrain-visibility engine prototype with configurable settings, chunk-mesh health diagnostics, and Sodium-aware feature ownership.

## Build target
- Minecraft 26.2
- Fabric Loader 0.19.3+
- Java 25
- Fabric Loom 1.20.2
- Optional Mods Menu API: 20.0.5 (not a runtime dependency)

## Configuration
Install Mod Menu to get the CullBoost settings button in the Mods screen. Settings are also saved to config/cullboost.properties.

The menu controls the master switch, terrain visibility systems, adaptive culling, debug data, Sodium compatibility, and the chunk-health watchdog. Recovery controls include:
- scan interval and number of loaded sections checked per scan;
- automatic targeted chunk rebuilds;
- per-chunk rebuild cooldown and retry count;
- optional F3+A-equivalent full reload fallback, with a configurable global cooldown.

The watchdog checks renderer-provided mesh diagnostics: missing or empty meshes for non-empty sections, stale geometry revisions, invalid indices, non-finite vertex data, and explicit renderer-reported visual mismatches. It scans loaded sections in bounded batches and repairs the affected section first. A full reload is requested only after repeat failures and only when its fallback setting is enabled.

It cannot reliably detect arbitrary visual glitches from the screen image alone. A renderer adapter must supply trustworthy diagnostics and execute rebuild requests on the correct client/render thread. The watchdog does not invoke F3+A by synthesizing a keypress.

## Sodium compatibility
Sodium 0.9.0+ for Minecraft 26.2 includes asynchronous graph occlusion culling. When auto compatibility is enabled, CullBoost delegates hierarchical terrain graph culling and chunk occlusion-mask traversal to Sodium so both mods do not do the same terrain-occlusion work twice.

This is an ownership hand-off inside CullBoost. It does not modify Sodium's private configuration or force-disable Sodium options. Features which are not equivalent to Sodium's graph occlusion remain controlled by their own CullBoost settings. The stored CullBoost preferences are preserved and become active again if Sodium is removed or automatic compatibility is turned off.

## Renderer integration status
This alpha adds the config UI, configuration persistence, the watchdog scheduler, diagnostics model, repair/escalation policy, and a version-aware Sodium ownership policy.

It still does not ship a live Vanilla or Sodium renderer adapter. Therefore, chunk diagnostics are not yet collected and automatic chunk repairs do not run in-game until an adapter registers and calls the watchdog tick hook. The adapter must:
1. publish immutable section snapshots and camera/frame data;
2. provide conservative occlusion evidence and consume visibility decisions before terrain draw submission;
3. return stable loaded-chunk diagnostic snapshots;
4. request targeted rebuilds on its render thread and provide an all-chunks reload callback;
5. connect cave portals only after verifying a real opening.

This separation avoids shipping unstable mixins or pretending that an engine-only prototype can see into every renderer.

## Safety and performance
Unknown or weak occlusion evidence always renders. Diagnostics are sliced across client ticks, per-chunk repairs are rate-limited, and full reloads are globally throttled. OpenGL capability selection remains the active renderer's responsibility; CullBoost does not force an OpenGL version or claim GPU acceleration without a measured adapter implementation.

## Build
Run Gradle build with Java 25. The output JAR is under build/libs/.
