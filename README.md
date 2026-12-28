# CullBoost 1.1.0 for Minecraft 26.3

Client-side Fabric mod targeting **Minecraft 26.3**, **Fabric Loader 0.19.5+**, and **Java 25**.

## Included

- Mod Menu settings pages for general controls, terrain visibility, chunk recovery, Sodium compatibility, and performance options.
- Configuration persistence in config/cullboost.properties, including hover descriptions for settings.
- Chunk-health diagnostic and recovery policy with bounded scanning, targeted-rebuild requests, retry limits, and a throttled full-reload fallback.
- Sodium-aware ownership policy that avoids duplicating Sodium 0.9.0+ terrain graph occlusion.
- Conservative optimization utilities for critical-object protection, particle admission budgets, index-width selection, opaque sort keys, bounded byte-array pooling, dirty-section coalescing, render-distance recommendations, benchmark comparisons, and worker budgeting.

## Minecraft 26.3 port

CullBoost is built against the 26.3 game libraries and the 26.3-compatible Mod Menu API. This port uses Fabric Loom 1.17.21 and Fabric Loader 0.19.5. Minecraft 26.3 changed parts of the rendering and window/input stack, including the move from GLFW to SDL; CullBoost intentionally does not inject into the window/context bootstrap or force a graphics API version.

## GPU / CPU behavior

Minecraft already uses the GPU for rasterization and shader execution. CPU work still includes world simulation, chunk building, scheduling, and draw submission. CullBoost does not force OpenGL 4.6 or move all Minecraft work from the CPU to the GPU. Its optional GPU visibility interface requires OpenGL 4.3+ and a registered backend; it falls back when a compatible backend is unavailable or dispatch fails.

## Renderer integration status

This release includes the configuration, compatibility, diagnostic, recovery-policy, and adapter-facing optimization components. The repository does not yet bundle a version-pinned live Vanilla/Sodium renderer adapter or a GL compute shader implementation. Renderer-dependent features therefore require a compatible adapter to connect real renderer data and consume the decisions. The chunk-health watchdog likewise needs a renderer adapter to supply live mesh diagnostics and execute rebuild requests. These limitations are kept explicit so settings are not mistaken for active renderer hooks.

## Safety and compatibility

Unknown or weak visibility evidence must render rather than risk missing terrain. Critical entities and particles bypass budgets. Dynamic render distance is advisory and does not silently change video settings. Translucent draw order must be preserved. CullBoost leaves Minecraft's graphics-context creation untouched.

## Installation

1. Install Minecraft 26.3 with Fabric Loader 0.19.5 or newer.
2. Place the CullBoost JAR in the instance's mods folder.
3. Install Mod Menu 21.0.3 or newer for the in-game configuration screen.

CullBoost is client-side. It is not an official Minecraft product and is not approved by or associated with Mojang or Microsoft.
