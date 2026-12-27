package dev.cullboost.mixin;

import com.llamalad7.mixinextras.sugar.Local;
import dev.cullboost.CullBoostConfig;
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

    @Inject(method = "tryExtractRenderState", at = @At("HEAD"), cancellable = true)
    private void cullboost$hidden(CallbackInfoReturnable<Object> cir,
                                  @Local(argsOnly = true) BlockEntity be) {
        if (!CullBoostConfig.enabled || !CullBoostConfig.blockEntityVisibilityCulling) return;
        if (be instanceof PistonMovingBlockEntity) return;

        var renderer = ((BlockEntityRenderDispatcher) (Object) this).getRenderer(be);
        if (renderer == null || renderer.shouldRenderOffScreen()) return;

        BlockPos position = be.getBlockPos();
        if (Visibility.isVisibleWide(position.getX(), position.getY(), position.getZ())) return;

        // Banners extend beyond the block that stores their block entity.
        if (be instanceof BannerBlockEntity
                && (Visibility.isVisibleWide(position.getX(), position.getY() + 1, position.getZ())
                || Visibility.isVisibleWide(position.getX(), position.getY() - 1, position.getZ()))) {
            return;
        }

        cir.setReturnValue(null);
    }

    @Inject(method = "tryExtractRenderState", at = @At("RETURN"))
    private void cullboost$signText(CallbackInfoReturnable<Object> cir,
                                    @Local(argsOnly = true) BlockEntity be) {
        if (!CullBoostConfig.enabled || !CullBoostConfig.signTextDistanceCulling) return;
        if (!(cir.getReturnValue() instanceof SignRenderState state)
                || !(be instanceof SignBlockEntity sign)) return;

        Minecraft minecraft = Minecraft.getInstance();
        Vec3 camera = minecraft.gameRenderer.mainCamera().position();
        if (Vec3.atCenterOf(be.getBlockPos()).distanceToSqr(camera)
                > SIGN_TEXT_RANGE * SIGN_TEXT_RANGE) {
            state.frontText = new SignText();
            state.backText = new SignText();
        } else if (minecraft.player != null && minecraft.options.getCameraType().isFirstPerson()) {
            if (sign.isFacingFrontText(minecraft.player)) state.backText = new SignText();
            else state.frontText = new SignText();
        }
    }
}
