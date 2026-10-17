package dev.elifian.avel.common.mixin.entity.client;

import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EnderDragonRenderer.class)
public abstract class EnderDragonRendererMixin {
    @Inject(method = "renderCrystalBeams", at = @At("HEAD"))
    private static void avel$beginBeam(CallbackInfo ci) {
        AvelMaterialIds.beginCrystalBeam();
    }

    @Inject(method = "renderCrystalBeams", at = @At("RETURN"))
    private static void avel$endBeam(CallbackInfo ci) {
        AvelMaterialIds.endSpecialEntity();
    }
}
