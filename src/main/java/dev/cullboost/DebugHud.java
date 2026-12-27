package dev.cullboost;

import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;

import java.util.Locale;

public final class DebugHud {
    private static final int WHITE = 0xFFFFFFFF;
    private static final int MUTED = 0xFFB8C5D6;
    private static final Identifier ELEMENT_ID =
            Identifier.fromNamespaceAndPath("cullboost", "diagnostics");

    private DebugHud() {
    }

    public static void register() {
        // addLast has no inherited hide-GUI condition, so finishFrame still
        // runs when the overlay is hidden and resets the per-frame budgets.
        HudElementRegistry.addLast(ELEMENT_ID, (graphics, deltaTracker) -> {
            PerformanceStats.Snapshot snapshot = Visibility.finishFrame();

            if (!CullBoostConfig.debugHud) return;

            Minecraft minecraft = Minecraft.getInstance();
            if (minecraft.level == null || minecraft.options.hideGui) return;

            int x = 8;
            int y = 8;
            graphics.text(minecraft.font, "CullBoost 2.0 ALPHA", x, y, WHITE);
            y += 12;
            graphics.text(minecraft.font,
                    String.format(Locale.ROOT, "Client FPS: %.0f  Frame: %.2f ms",
                            snapshot.clientFps(), snapshot.lastFrameMs()), x, y, WHITE);
            y += 12;
            graphics.text(minecraft.font,
                    String.format(Locale.ROOT, "Visibility: %d queries  %.0f%% cache hits",
                            snapshot.queries(), snapshot.cacheHitPercent()), x, y, MUTED);
            y += 12;
            graphics.text(minecraft.font,
                    String.format(Locale.ROOT, "Rays: %d/%d  Block checks: %d/%d",
                            snapshot.rays(), snapshot.maxRays(),
                            snapshot.blockChecks(), snapshot.maxBlockChecks()), x, y, MUTED);
            y += 12;
            graphics.text(minecraft.font,
                    String.format(Locale.ROOT, "Occluded: %d  Budget fail-open: %d",
                            snapshot.culled(), snapshot.budgetFallbacks()), x, y, MUTED);
            y += 12;
            graphics.text(minecraft.font,
                    "F8: hide diagnostics  |  config/cullboost.properties", x, y, MUTED);
        });
    }
}
