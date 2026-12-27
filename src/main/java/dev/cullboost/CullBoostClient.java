package dev.cullboost;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import org.lwjgl.glfw.GLFW;

public final class CullBoostClient implements ClientModInitializer {
    private KeyMapping toggleDebugHud;

    @Override
    public void onInitializeClient() {
        CullBoostConfig.load();

        toggleDebugHud = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.cullboost.toggle_debug",
                InputConstants.Type.KEYSYM,
                GLFW.GLFW_KEY_F8,
                KeyMapping.Category.MISC
        ));

        DebugHud.register();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (toggleDebugHud.consumeClick()) {
                CullBoostConfig.debugHud = !CullBoostConfig.debugHud;
                CullBoostConfig.save();
            }
        });
    }
}
