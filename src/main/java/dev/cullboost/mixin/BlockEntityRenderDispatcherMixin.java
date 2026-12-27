package dev.cullboost.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.cullboost.Visibility;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderDispatcher;
import net.minecraft.client.renderer.blockentity.state.SignRenderState;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.piston.PistonMovingBlockEntity;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockEntityRenderDispatcher.class)
public class BlockEntityRenderDispatcherMixin {
    private static final double SIGN_TEXT_RANGE = 32;

    // Returning null means "don't draw this block entity this frame".
    @Inject(method = "tryExtractRenderState", at = @At("HEAD"), cancellable = true)
    private void cullboost$hidden(CallbackInfoReturnable<Object> cir,
                                  @Local(argsOnly = true) BlockEntity be) {
        if (be instanceof PistonMovingBlockEntity) return;
        var renderer = ((BlockEntityRenderDispatcher) (Object) this).getRenderer(be);
        // Beacon beams and similar stay visible from anywhere.
        if (renderer == null || renderer.shouldRenderOffScreen()) return;

        BlockPos p = be.getBlockPos();
        if (Visibility.isVisible(p.getX(), p.getY(), p.getZ())) return;
        // Banners stick out above or below their own block.
        if (be instanceof BannerBlockEntity
                && (Visibility.isVisible(p.getX(), p.getY() + 1, p.getZ())
                || Visibility.isVisible(p.getX(), p.getY() - 1, p.getZ()))) return;
        cir.setReturnValue(null);
    }

    @Inject(method = "tryExtractRenderState", at = @At("RETURN"))
    private void cullboost$signText(CallbackInfoReturnable<Object> cir,
                                    @Local(argsOnly = true) BlockEntity be) {
        if (!(cir.getReturnValue() instanceof SignRenderState state)
                || !(be instanceof SignBlockEntity sign)) return;

        Minecraft mc = Minecraft.getInstance();
        var cam = mc.gameRenderer.mainCamera().position();
        if (Vec3.atCenterOf(be.getBlockPos()).distanceToSqr(cam)
                > SIGN_TEXT_RANGE * SIGN_TEXT_RANGE) {
            state.frontText = new SignText();
            state.backText = new SignText();
        } else if (mc.player != null && mc.options.getCameraType().isFirstPerson()) {
            if (sign.isFacingFrontText(mc.player)) state.backText = new SignText();
            else state.frontText = new SignText();
        }
    }
}
