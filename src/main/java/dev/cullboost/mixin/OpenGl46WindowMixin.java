package dev.cullboost.mixin;

import dev.cullboost.OpenGlBootstrapConfig;
import com.mojang.blaze3d.platform.Window;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

/**
 * Requests a modern context before Minecraft creates its GLFW window.
 * The override is configurable because unsupported drivers may reject the request.
 */
@Mixin(Window.class)
public abstract class OpenGl46WindowMixin {
    @Redirect(
            method = "<init>",
            at = @At(
                    value = "INVOKE",
                    target = "Lorg/lwjgl/glfw/GLFW;glfwWindowHint(II)V",
                    remap = false
            )
    )
    private void cullboost$overrideContextVersion(int hint, int value) {
        if (OpenGlBootstrapConfig.forceOpenGl46()) {
            if (hint == GLFW.GLFW_CONTEXT_VERSION_MAJOR) {
                value = 4;
            } else if (hint == GLFW.GLFW_CONTEXT_VERSION_MINOR) {
                value = OpenGlBootstrapConfig.isMacOs() ? 1 : 6;
            }
        }
        GLFW.glfwWindowHint(hint, value);
    }
}
