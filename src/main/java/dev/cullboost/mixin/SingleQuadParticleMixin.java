package dev.cullboost.mixin;

import dev.cullboost.Visibility;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(SingleQuadParticle.class)
public class SingleQuadParticleMixin {
    @Inject(method = "extract", at = @At("HEAD"), cancellable = true)
    private void cullboost$hidden(CallbackInfo ci) {
        Vec3 c = ((Particle) (Object) this).getBoundingBox().getCenter();
        if (!Visibility.isVisible((int) Math.floor(c.x), (int) Math.floor(c.y), (int) Math.floor(c.z))) {
            ci.cancel();
        }
    }
}
