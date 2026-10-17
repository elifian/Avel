package dev.elifian.avel.common.mixin.entity.client;

import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import net.minecraft.client.renderer.entity.layers.CapeLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(CapeLayer.class)
public abstract class CapeLayerMixin {
    private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;"
            + "FFFFFF)V";

    @Inject(method = RENDER, at = @At("HEAD"))
    private void avel$beginCape(CallbackInfo ci) {
        AvelMaterialIds.beginCape();
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void avel$endCape(CallbackInfo ci) {
        AvelMaterialIds.endItem();
    }
}
