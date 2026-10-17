package dev.elifian.avel.common.mixin.entity.client;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
//#if MC >= 1.21.1
import net.minecraft.core.Holder;
//#else
//$$ import net.minecraft.world.item.ArmorMaterial;
//#endif
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.Model;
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
//#if MC >= 1.21.1
    private static final String TRIM = "renderTrim(Lnet/minecraft/core/Holder;Lcom/mojang/blaze3d/vertex/PoseStack;"
            + "Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/item/armortrim/ArmorTrim;";
//#else
    //$$ private static final String TRIM = "renderTrim(Lnet/minecraft/world/item/ArmorMaterial;"
            //$$ + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I"
            //$$ + "Lnet/minecraft/world/item/armortrim/ArmorTrim;";
//#endif
    private static final String TRIM_HUMANOID = TRIM + "Lnet/minecraft/client/model/HumanoidModel;Z)V";
//#if MC >= 1.21.1
    private static final String TRIM_MODEL = TRIM + "Lnet/minecraft/client/model/Model;Z)V";
//#endif

    @Inject(method = "renderArmorPiece", at = @At("HEAD"))
    private void avel$beginArmor(PoseStack poseStack, MultiBufferSource buffers, LivingEntity wearer,
            EquipmentSlot slot, int light, HumanoidModel<?> model, CallbackInfo ci) {
        AvelMaterialIds.beginArmor(wearer, slot);
    }

    @Inject(method = "renderArmorPiece", at = @At("RETURN"))
    private void avel$endArmor(CallbackInfo ci) {
        AvelMaterialIds.endItem();
    }

    @Inject(method = TRIM_HUMANOID, at = @At("HEAD"), require = 0)
//#if MC >= 1.21.1
    private void avel$beginTrim(Holder<?> material, PoseStack poseStack, MultiBufferSource buffers, int light,
//#else
    //$$ private void avel$beginTrim(ArmorMaterial material, PoseStack poseStack, MultiBufferSource buffers,
            //$$ int light,
//#endif
            ArmorTrim trim, HumanoidModel<?> model, boolean inner, CallbackInfo ci) {
        AvelMaterialIds.beginTrim(trim);
    }

//#if MC >= 1.21.1
    @Inject(method = TRIM_MODEL, at = @At("HEAD"), require = 0)
    private void avel$beginPatchedTrim(Holder<?> material, PoseStack poseStack, MultiBufferSource buffers,
            int light, ArmorTrim trim, Model model, boolean inner, CallbackInfo ci) {
        AvelMaterialIds.beginTrim(trim);
    }

    @Inject(method = {TRIM_HUMANOID, TRIM_MODEL}, at = @At("RETURN"), require = 0)
    private void avel$endTrim(CallbackInfo ci) {
        AvelMaterialIds.endItem();
    }
//#else
    //$$ @Inject(method = TRIM_HUMANOID, at = @At("RETURN"), require = 0)
    //$$ private void avel$endTrim(CallbackInfo ci) {
        //$$ AvelMaterialIds.endItem();
    //$$ }
//#endif
}
