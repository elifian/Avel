package dev.elifian.chaoslumen.common.mixin.scene.client;

import dev.elifian.chaoslumen.common.world.hook.LumenSceneHooks;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Level.class)
public abstract class LevelSceneMixin {
    @Inject(method = "getRainLevel", at = @At("RETURN"), cancellable = true)
    private void chaoslumen$overrideClientRainStrength(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (this.chaoslumen$isClientLevel()) {
            cir.setReturnValue(LumenSceneHooks.rainStrength(cir.getReturnValueF()));
        }
    }

    @Inject(method = "getThunderLevel", at = @At("RETURN"), cancellable = true)
    private void chaoslumen$overrideClientThunderStrength(float partialTick, CallbackInfoReturnable<Float> cir) {
        if (this.chaoslumen$isClientLevel()) {
            cir.setReturnValue(LumenSceneHooks.thunderStrength(cir.getReturnValueF()));
        }
    }

    private boolean chaoslumen$isClientLevel() {
        return ((Level) (Object) this).isClientSide;
    }
}
