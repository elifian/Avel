package dev.elifian.chaoslumen.common.mixin.render.client.geometry;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.chaoslumen.common.world.render.LumenHandItems;
import dev.elifian.chaoslumen.common.world.render.LumenHandRenderer;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemInHandRenderer.class)
abstract class ItemInHandRendererMixin {
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void chaoslumen$replaceOrSkipArm(AbstractClientPlayer player, float partialTick, float pitch,
            InteractionHand hand, float swingProgress, ItemStack heldItem, float equippedProgress, PoseStack poseStack,
            MultiBufferSource buffers, int packedLight, CallbackInfo ci) {
        if (LumenHandItems.replacesVanillaArm(player, hand, heldItem, poseStack, buffers, packedLight, partialTick,
                swingProgress, equippedProgress) || LumenHandRenderer.shouldSkipArm(heldItem)) {
            ci.cancel();
        }
    }
}
