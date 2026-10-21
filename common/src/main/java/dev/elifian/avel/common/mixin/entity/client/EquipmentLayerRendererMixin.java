//#file-if MC >= 26.3
package dev.elifian.avel.common.mixin.entity.client;

import com.llamalad7.mixinextras.sugar.Local;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import net.minecraft.client.renderer.entity.layers.EquipmentLayerRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.model.EquipmentClientInfo;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.trim.ArmorTrim;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EquipmentLayerRenderer.class)
public abstract class EquipmentLayerRendererMixin {
    private static final String RENDER_LAYERS = "renderLayers(Lnet/minecraft/client/resources/model/EquipmentClientInfo$LayerType;" + "Lnet/minecraft/resources/ResourceKey;Lnet/minecraft/client/model/Model;Ljava/lang/Object;" + "Lnet/minecraft/world/item/ItemStack;Lcom/mojang/blaze3d/vertex/PoseStack;" + "Lnet/minecraft/client/renderer/SubmitNodeCollector;ILnet/minecraft/resources/Identifier;II)V";
    private static final String ARMOR_TRIM_TYPE = "Lnet/minecraft/client/renderer/rendertype/RenderTypes;" + "armorTrim(Lnet/minecraft/resources/Identifier;Z)Lnet/minecraft/client/renderer/rendertype/RenderType;";
    private static final String SUBMIT_MODEL = "Lnet/minecraft/client/renderer/OrderedSubmitNodeCollector;" + "submitModel(Lnet/minecraft/client/model/Model;Ljava/lang/Object;" + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/rendertype/RenderType;IIILnet/" + "minecraft/client/renderer/texture/UvMapping;I)V";

    @Inject(method = RENDER_LAYERS, at = @At("HEAD"))
    private void avel$beginEquipment(CallbackInfo ci, @Local(argsOnly = true) EquipmentClientInfo.LayerType layerType, @Local(argsOnly = true) Object state, @Local(argsOnly = true) ItemStack equipment) {
        if (layerType == EquipmentClientInfo.LayerType.WINGS) {
            boolean hasCape = state instanceof AvatarRenderState player && player.skin.cape() != null && player.showCape;
            AvelMaterialIds.beginElytra(hasCape);
        } else {
            AvelMaterialIds.beginEquipment(equipment);
        }
    }

    @Inject(method = RENDER_LAYERS, at = @At(value = "INVOKE", target = ARMOR_TRIM_TYPE))
    private void avel$beginTrim(CallbackInfo ci, @Local ArmorTrim trim) {
        AvelMaterialIds.beginTrim(trim);
    }

    @Inject(method = RENDER_LAYERS, at = @At(value = "INVOKE", target = SUBMIT_MODEL, ordinal = 1, shift = At.Shift.AFTER))
    private void avel$endTrim(CallbackInfo ci) {
        AvelMaterialIds.endItem();
    }

    @Inject(method = RENDER_LAYERS, at = @At("RETURN"))
    private void avel$endEquipment(CallbackInfo ci) {
        AvelMaterialIds.endItem();
    }
}
