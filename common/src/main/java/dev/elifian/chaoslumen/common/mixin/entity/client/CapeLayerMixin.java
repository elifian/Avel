package dev.elifian.chaoslumen.common.mixin.entity.client;

import dev.elifian.chaoslumen.common.runtime.material.id.LumenMaterialIds;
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
    private void chaoslumen$beginCape(CallbackInfo ci) {
        LumenMaterialIds.beginCape();
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void chaoslumen$endCape(CallbackInfo ci) {
        LumenMaterialIds.endItem();
    }
}
