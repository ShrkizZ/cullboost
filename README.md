# CullBoost v1.0 Alpha 3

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
Unknown or weak occlusion evidence always renders. Diagnostics are sliced across client ticks, per-chunk repairs are rate-limited, and full reloads are globally throttled. OpenGL context creation can now request 4.6 (4.1 on macOS) through a startup Mixin. This is only a context request, not a driver upgrade; unsupported drivers may fail to create the window. GPU compute offload is not active until a live renderer adapter exists.



## Alpha 3: context and CPU scheduling
- All settings buttons have hover tooltips explaining their purpose, cost, limitations and restart requirements.
- CullBoost requests an OpenGL 4.6 context by default (4.1 on macOS). Disable **Force OpenGL 4.6** in Mod Menu before restarting if the game fails to create its window. The request only changes GLFW context hints; it cannot add support missing from the GPU or driver.
- The CullBoost BVH hierarchy builder now uses a configurable ForkJoin worker pool. **ALL** (the default) uses every logical processor visible to the JVM for parallelizable CullBoost work. This does not rewrite Minecraft's own chunk, render or server thread pools, and does not mean every game task can be run in parallel.
- The worker-pool size and OpenGL context request are read at startup, so restart Minecraft after changing them.

## GPU workload and limitations
Minecraft already uses the GPU for rasterization and shader work while the CPU handles world simulation, visibility scheduling, chunk preparation and draw submission. A mod cannot safely move arbitrary CPU tasks to the GPU just by increasing a "GPU usage" setting. CullBoost does not claim GPU compute acceleration yet: this repository still needs live Vanilla and Sodium renderer adapters to supply real section data and consume visibility results.

## Further optimization roadmap
Prioritized ideas for future renderer-backed releases:
1. **GPU visibility compute** — upload compact section bounds and masks, run frustum/occlusion tests in compute shaders when OpenGL 4.3+ is present, and keep a conservative CPU fallback.
2. **Persistent mapped upload buffers** — reduce chunk upload stalls with OpenGL 4.4+ buffer storage, capability-gated per driver.
3. **Multi-draw indirect and state sorting** — reduce CPU draw-call overhead by grouping compatible chunk meshes and material state, only when the renderer exposes safe batch boundaries.
4. **Incremental mesh updates** — rebuild only dirty mesh ranges and their border dependencies instead of recompiling an entire chunk.
5. **Visibility result latency hiding** — use asynchronous readback/fences and conservative previous-frame data without ever hiding geometry on an uncertain result.
6. **Entity and block-entity culling** — share frustum and occlusion data for entities, block entities and particles, with separate rules for translucent objects.
7. **GPU/CPU frame-time profiler** — measure render-thread time, worker time, GPU time and upload stalls independently; enable an optimization only when measurements show it helps.
8. **Adaptive worker budgeting** — reduce CullBoost worker concurrency while the render thread is overloaded, and raise it when background work is the bottleneck.

All GPU paths should be selected from actual context capabilities, never forced solely from a version string. Keep the fail-open rule: unknown visibility means render.
