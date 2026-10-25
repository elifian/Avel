//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.entity.client;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.HumanoidArmorLayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.armortrim.ArmorTrim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HumanoidArmorLayer.class)
public abstract class HumanoidArmorLayerMixin {
    @Inject(method = "renderArmorPiece", at = @At("HEAD"))
    private void avel$beginArmor(PoseStack poseStack, MultiBufferSource buffers, LivingEntity wearer, EquipmentSlot slot, int light, HumanoidModel<?> model, CallbackInfo ci) {
        AvelMaterialIds.beginArmor(wearer, slot);
    }

    @Inject(method = "renderArmorPiece", at = @At("RETURN"))
    private void avel$endArmor(CallbackInfo ci) {
        AvelMaterialIds.endItem();
    }

    @Inject(method = "renderTrim", at = @At("HEAD"))
    private void avel$beginTrim(CallbackInfo ci, @Local(argsOnly = true) ArmorTrim trim) {
        AvelMaterialIds.beginTrim(trim);
    }

    @Inject(method = "renderTrim", at = @At("RETURN"))
    private void avel$endTrim(CallbackInfo ci) {
        AvelMaterialIds.endItem();
    }
}
