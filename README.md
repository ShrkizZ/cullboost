# CullBoost v1.0

Client-side Fabric mod targeting Minecraft 26.2, Fabric Loader 0.19.3+, and Java 25.

## Included
- Mod Menu settings pages for general controls, terrain visibility, chunk recovery, Sodium compatibility, and performance options.
- Configuration persistence in config/cullboost.properties, including hover descriptions for settings.
- Chunk-health diagnostic and recovery policy with bounded scanning, targeted-rebuild requests, retry limits, and a throttled full-reload fallback.
- Sodium-aware ownership policy that avoids duplicating Sodium 0.9.0+ terrain graph occlusion.
- Conservative optimization utilities for critical-object protection, particle admission budgets, index-width selection, opaque sort keys, bounded byte-array pooling, dirty-section coalescing, render-distance recommendations, benchmark comparisons, and worker budgeting.

## GPU / CPU behavior
Minecraft already uses the GPU for rasterization and shader execution. CPU work still includes world simulation, chunk building, scheduling, and draw submission. CullBoost does not force OpenGL 4.6 or move all Minecraft work from the CPU to the GPU. Its optional GPU visibility interface requires OpenGL 4.3+ and a registered backend; it falls back when a compatible backend is unavailable or dispatch fails.

## Renderer integration status
This release includes the configuration, compatibility, diagnostic, recovery-policy, and adapter-facing optimization components. The repository does not yet bundle a version-pinned live Vanilla/Sodium renderer adapter or a GL compute shader implementation. Renderer-dependent features therefore require a compatible adapter to connect real renderer data and consume the decisions. The chunk-health watchdog likewise needs a renderer adapter to supply live mesh diagnostics and execute rebuild requests. These limitations are kept explicit so settings are not mistaken for active renderer hooks.

## Safety and compatibility
Unknown or weak visibility evidence must render rather than risk missing terrain. Critical entities and particles bypass budgets. Dynamic render distance is advisory and does not silently change video settings. Translucent draw order must be preserved. CullBoost leaves Minecraft's graphics-context creation untouched.
