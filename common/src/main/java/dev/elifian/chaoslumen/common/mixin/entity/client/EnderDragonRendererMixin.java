package dev.elifian.chaoslumen.common.mixin.entity.client;

import dev.elifian.chaoslumen.common.runtime.material.id.LumenMaterialIds;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EnderDragonRenderer.class)
public abstract class EnderDragonRendererMixin {
    @Inject(method = "renderCrystalBeams", at = @At("HEAD"))
    private static void chaoslumen$beginBeam(CallbackInfo ci) {
        LumenMaterialIds.beginCrystalBeam();
    }

    @Inject(method = "renderCrystalBeams", at = @At("RETURN"))
    private static void chaoslumen$endBeam(CallbackInfo ci) {
        LumenMaterialIds.endSpecialEntity();
    }
}
