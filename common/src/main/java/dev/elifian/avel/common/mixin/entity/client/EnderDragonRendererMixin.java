package dev.elifian.avel.common.mixin.entity.client;

import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import net.minecraft.client.renderer.entity.EnderDragonRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EnderDragonRenderer.class)
public abstract class EnderDragonRendererMixin {
//#if MC >= 26.3
    //$$ private static final String CRYSTAL_BEAMS = "submitCrystalBeams";
//#else
    private static final String CRYSTAL_BEAMS = "renderCrystalBeams";
//#endif

    @Inject(method = CRYSTAL_BEAMS, at = @At("HEAD"))
    private static void avel$beginBeam(CallbackInfo ci) {
        AvelMaterialIds.beginCrystalBeam();
    }

    @Inject(method = CRYSTAL_BEAMS, at = @At("RETURN"))
    private static void avel$endBeam(CallbackInfo ci) {
        AvelMaterialIds.endSpecialEntity();
    }
}
