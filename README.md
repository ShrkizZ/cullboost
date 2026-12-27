# CullBoost v1.0 Alpha 1

A clean restart focused on terrain visibility. This alpha replaces the previous particle/block-entity ray-culling prototype with a renderer-agnostic terrain-culling core.

## Build target
- Minecraft 26.2
- Fabric Loader 0.19.3+
- Java 25
- Fabric Loom 1.20.2

## New core systems
1. Hierarchical terrain culling: asynchronous BVH construction and frustum candidate queries over immutable section snapshots.
2. Chunk mesh occlusion masks: compact six-direction connectivity masks for conservative neighbor traversal.
3. Temporal culling: short-lived visibility reuse guarded by geometry revisions and frame age.
4. Predictive occlusion groundwork: camera velocity is tracked; prediction is a hint and never independently hides terrain.
5. Terrain change detection: dirty-section tracking invalidates temporal data for changed sections and adjacent sections.
6. Vegetation occlusion groups: spatial grouping of vegetation-only section snapshots.
7. Cave portal visibility: bounded graph traversal over adapter-confirmed cave portal connections.
8. Occlusion confidence: unknown, dirty, missing-oracle and unproven results fail open (render).
9. Adaptive culling: smoothed frame-time feedback adjusts culling strength with hysteresis.

Also included: an immutable renderer-adapter contract and basic counters for a future debug visualizer/profiler.

## Important status: engine prototype, not yet live renderer integration
This alpha contains the algorithm/data layer. It does not yet intercept Minecraft vanilla chunk draw submission or Sodium's renderer. A renderer adapter must publish immutable section snapshots, provide conservative occlusion evidence and camera/frame data, consume decisions before terrain draw submission, and connect cave portals only when an opening is verified.

Until an adapter is installed, the engine intentionally fails open and does not hide terrain. This is safer than pretending a generic mixin can correctly cull every renderer.

## OpenGL strategy
CullBoost does not force a context version. OpenGL capability selection belongs to the active renderer/context bootstrap. A future adapter may select optional GPU paths after querying actual capabilities: compute shaders (4.3+), persistent mapped buffers (4.4+), direct state access (4.5+), and OpenGL 4.6-only features only when reported by the driver. The CPU culling engine remains usable when these features are unavailable. GPU acceleration will not be claimed unless an adapter implements and measures it.

## Compatibility
- Client-only Fabric mod.
- No old particle culling, block-entity culling, sign-text culling, ray-casting cache, F8 HUD, or old properties config remains.
- No Sodium internals are accessed by the core. Sodium integration must be a separate, version-pinned adapter.
- Vanilla integration is also pending; this alpha currently provides the new engine foundation.

## Build
Run Gradle build with Java 25. The output JAR is under build/libs/.
