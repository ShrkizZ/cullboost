# CullBoost 2.0 Alpha 1

Client-side performance experiments for Minecraft 26.2 (Fabric).

## Build target

- Minecraft: 26.2
- Fabric Loader: 0.19.3+
- Fabric API: 0.161.2+26.2
- Java: 25
- Fabric Loom: 1.20.2

## Included in this alpha

- Conservative visibility checks for single-quad particles and block entities.
- A small centre-ray path for particles and a multi-point path for block entities.
- Camera-cell and world-aware visibility cache invalidation.
- Per-frame ray and block-check budgets. When a budget is exhausted, CullBoost fails open and renders the object rather than spending more CPU time or risking a false occlusion.
- A diagnostics HUD toggled with F8.
- A recoverable properties file at `config/cullboost.properties`.

## Diagnostics

Press **F8** in-game to show or hide the diagnostics HUD.

The HUD reports CullBoost's own visibility queries, cache hit rate, ray casts, block checks, culled targets and fail-open budget events. Its FPS and frame interval are client-side HUD sampling estimates, not GPU timings.

## Configuration

The config is generated on first launch:

```properties
enabled=true
visibilityCulling=true
particleVisibilityCulling=true
blockEntityVisibilityCulling=true
signTextDistanceCulling=true
debugHud=false
maxRaysPerFrame=256
maxBlockChecksPerFrame=4096
cacheTtlMs=180
maxCacheEntries=32768
alwaysShowDistance=8.0
maxCheckDistance=96.0
```

All numeric values are clamped to safe ranges when loaded.

## Compatibility notes

- The mod is client-only.
- No raw OpenGL calls are used; rendering integration goes through Fabric/Minecraft APIs.
- The current visibility implementation is render-thread-only. Worker-thread world access is intentionally not attempted.
- With Sodium or another renderer installed, validate the mixins in-game before drawing performance conclusions. This alpha does not hook Sodium's chunk compiler.

## Not implemented yet

The following roadmap items are not claimed as completed features in this alpha:

- Chunk rebuild request coalescing / stale compile rejection.
- Predictive chunk scheduling.
- Shared immutable section visibility snapshots.
- Screen-space particle importance budgets.
- Static block-entity render-state caching.
- GPU timing and an automatic CPU/GPU bottleneck classifier.

These need renderer-specific integration and benchmark evidence before being enabled.
