package dev.elifian.avel.common.mixin.render.client.geometry;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.world.render.AvelHandItems;
import dev.elifian.avel.common.world.render.AvelHandRenderer;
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
    private void avel$replaceOrSkipArm(AbstractClientPlayer player, float partialTick, float pitch,
            InteractionHand hand, float swingProgress, ItemStack heldItem, float equippedProgress, PoseStack poseStack,
            MultiBufferSource buffers, int packedLight, CallbackInfo ci) {
        if (AvelHandItems.replacesVanillaArm(player, hand, heldItem, poseStack, buffers, packedLight, partialTick,
                swingProgress, equippedProgress) || AvelHandRenderer.shouldSkipArm(heldItem)) {
            ci.cancel();
        }
    }
}
