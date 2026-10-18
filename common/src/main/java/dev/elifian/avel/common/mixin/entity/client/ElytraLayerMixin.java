//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.entity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.ElytraLayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ElytraLayer.class)
public abstract class ElytraLayerMixin {
    private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;" + "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/LivingEntity;FFFFFF)V";

    @Inject(method = RENDER, at = @At("HEAD"))
    private void avel$beginElytra(PoseStack poseStack, MultiBufferSource buffers, int light, LivingEntity wearer,
            float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float headYaw, float headPitch,
            CallbackInfo ci) {
        AvelMaterialIds.beginElytra(wearer);
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void avel$endElytra(CallbackInfo ci) {
        AvelMaterialIds.endItem();
    }
}
