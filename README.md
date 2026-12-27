# CullBoost v1.0 Alpha 5 (preview)

Client-side Fabric optimization framework targeting Minecraft 26.2, Fabric Loader 0.19.3+, Java 25.

## What this preview adds
- Performance settings page for entity budget, particle budget, dynamic render-distance guidance, compact-mesh hints, incremental dirty-section queues, opaque draw batching, automatic benchmark collection, and optional GPU visibility.
- Conservative utility implementations in OptimizationSuite: critical-object protection, per-frame particle admission, index-width selection, opaque sort keys, bounded byte-array pooling, dirty-section coalescing, render-distance recommendations, benchmark comparison, and adaptive worker budgeting.
- GPU visibility backend SPI gated to OpenGL 4.3+ and the context thread. It falls back when no compatible backend exists or dispatch fails.
- Version bumped to Alpha 5. Existing chunk-health and Sodium ownership policies are retained.

## GPU / CPU reality
Minecraft already uses the GPU for rasterization and shader execution. CPU work includes world simulation, chunk building, scheduling, and draw submission. CullBoost cannot move all Minecraft work from CPU to GPU. GPU compute is an optional path for suitable visibility calculations only. No OpenGL version is forced and no GL context is created by CullBoost.

## Critical integration limitation
This is an adapter-driven preview, not a finished production renderer replacement. The repository does not yet include a live, version-pinned Vanilla or Sodium renderer adapter. Therefore renderer-dependent settings are dormant until an adapter publishes real section/entity/particle data and consumes the decisions. The new GPU interface is an SPI; there is not yet a bundled GL compute shader implementation or a live terrain submission hook. No FPS gain is claimed until measured in-game.

A real adapter must:
1. publish immutable terrain snapshots and camera state;
2. feed conservative current-frame visibility data to the culling engine;
3. consume entity/particle budget decisions in the correct render passes;
4. submit opaque draw batches without reordering translucent geometry;
5. connect GPU compute only on the render/context thread and retain a CPU fallback;
6. provide per-feature before/after timings for the benchmark controller;
7. provide chunk diagnostics and schedule repairs on the client/render thread.

## Safety
Unknown visibility always renders. Critical entities/particles bypass budgets. Dynamic render distance is advisory and does not change video settings automatically. Sodium's own terrain graph occlusion is not duplicated. Do not treat this alpha as an official release; test it in a copied instance and report logs/crashes/performance measurements.
