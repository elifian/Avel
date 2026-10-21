//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.scene.client;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import dev.elifian.avel.common.world.hook.AvelSceneHooks;
import net.minecraft.client.renderer.fog.FogData;
import net.minecraft.client.renderer.fog.FogRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(FogRenderer.class)
public abstract class FogDataSceneMixin {
    @ModifyReturnValue(method = "setupFog", at = @At("RETURN"))
    private FogData avel$overrideSceneFog(FogData fog) {
        AvelSceneHooks.overrideFog(fog);
        return fog;
    }
}
