package dev.elifian.chaoslumen.common.mixin.scene.client;

import dev.elifian.chaoslumen.common.world.hook.LumenSceneHooks;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DimensionSpecialEffects.class)
public abstract class DimensionSpecialEffectsSceneMixin {
    @Inject(method = "getCloudHeight", at = @At("RETURN"), cancellable = true)
    private void chaoslumen$overrideCloudHeight(CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(LumenSceneHooks.cloudHeight(cir.getReturnValueF()));
    }
}
