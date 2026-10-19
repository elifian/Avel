//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.scene.client;

import dev.elifian.avel.common.world.hook.AvelSceneHooks;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(DimensionSpecialEffects.class)
public abstract class DimensionSpecialEffectsSceneMixin {
    @Inject(method = "getCloudHeight", at = @At("RETURN"), cancellable = true)
    private void avel$overrideCloudHeight(CallbackInfoReturnable<Float> cir) {
        cir.setReturnValue(AvelSceneHooks.cloudHeight(cir.getReturnValueF()));
    }
}
