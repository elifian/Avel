package dev.elifian.chaoslumen.common.mixin.entity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenMaterialIds;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HorseArmorLayer;
import net.minecraft.world.entity.animal.horse.Horse;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HorseArmorLayer.class)
public abstract class HorseArmorLayerMixin {
    private static final String RENDER = "render(Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/animal/horse/Horse;"
            + "FFFFFF)V";

    @Inject(method = RENDER, at = @At("HEAD"))
    private void chaoslumen$beginArmor(PoseStack poseStack, MultiBufferSource buffers, int light, Horse horse,
            float limbSwing, float limbSwingAmount, float partialTick, float ageInTicks, float headYaw, float headPitch,
            CallbackInfo ci) {
//#if MC >= 1.21.1
        LumenMaterialIds.beginHorseArmor(horse.getBodyArmorItem());
//#else
        //$$ LumenMaterialIds.beginHorseArmor(horse.getArmor());
//#endif
    }

    @Inject(method = RENDER, at = @At("RETURN"))
    private void chaoslumen$endArmor(CallbackInfo ci) {
        LumenMaterialIds.endItem();
    }
}
