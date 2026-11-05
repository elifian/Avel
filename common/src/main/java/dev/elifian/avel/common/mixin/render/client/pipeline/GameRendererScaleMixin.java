//#file-if MC >= 1.21.1 && MC < 26.3
package dev.elifian.avel.common.mixin.render.client.pipeline;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import dev.elifian.avel.common.runtime.frame.AvelWorldScaler;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(GameRenderer.class)
public abstract class GameRendererScaleMixin {
    @WrapOperation(method = "render", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GameRenderer;renderLevel(Lnet/minecraft/client/DeltaTracker;)V"))
    private void avel$scaleWorld(GameRenderer renderer, DeltaTracker deltaTracker, Operation<Void> original) {
        Minecraft minecraft = Minecraft.getInstance();
        AvelWorldScaler scaler = AvelWorldScaler.get();
        scaler.begin(minecraft);
        try {
            original.call(renderer, deltaTracker);
        } finally {
            scaler.end(minecraft);
        }
    }
}
