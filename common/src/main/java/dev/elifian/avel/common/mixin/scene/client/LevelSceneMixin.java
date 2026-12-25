package dev.elifian.avel.common.mixin.scene.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.elifian.avel.common.world.hook.AvelSceneHooks;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Level.class)
public abstract class LevelSceneMixin {
    @ModifyReturnValue(method = "getRainLevel", at = @At("RETURN"))
    private float avel$overrideClientRainStrength(float strength) {
        return this.avel$isClientLevel() ? AvelSceneHooks.rainStrength(strength) : strength;
    }

    @ModifyReturnValue(method = "getThunderLevel", at = @At("RETURN"))
    private float avel$overrideClientThunderStrength(float strength) {
        return this.avel$isClientLevel() ? AvelSceneHooks.thunderStrength(strength) : strength;
    }

    private boolean avel$isClientLevel() {
        return ((Level) (Object) this).isClientSide();
    }
}
