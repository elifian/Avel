//#file-if MC < 26.3
package dev.elifian.avel.common.mixin.render.client.geometry;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.runtime.material.id.AvelMaterialIds;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemRenderer.class)
public abstract class ItemRendererMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void avel$tagDrawsWithRenderedItem(ItemStack stack, ItemDisplayContext displayContext,
            boolean leftHand, PoseStack poseStack, MultiBufferSource buffers, int packedLight, int packedOverlay,
            BakedModel model, CallbackInfo ci) {
        AvelMaterialIds.beginItem(stack);
    }

    @Inject(method = "render", at = @At("RETURN"))
    private void avel$untagRenderedItem(CallbackInfo ci) {
        AvelMaterialIds.endItem();
    }
}
