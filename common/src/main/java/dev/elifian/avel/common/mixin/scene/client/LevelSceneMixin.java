package dev.elifian.avel.common.mixin.scene.client;

import dev.elifian.avel.common.world.hook.AvelSceneHooks;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class LevelSceneMixin {
    @Inject(method = "getRainLevel", at = @At("RETURN"), cancellable = true)
    private void avel$overrideClientRainStrength(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (this.avel$isClientLevel()) {
            cir.setReturnValue(AvelSceneHooks.rainStrength(cir.getReturnValueF()));
        }
    }

    @Inject(method = "getThunderLevel", at = @At("RETURN"), cancellable = true)
    private void avel$overrideClientThunderStrength(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (this.avel$isClientLevel()) {
            cir.setReturnValue(AvelSceneHooks.thunderStrength(cir.getReturnValueF()));
        }
    }

    private boolean avel$isClientLevel() {
        return ((Level) (Object) this).isClientSide;
    }
}
