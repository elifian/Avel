package dev.elifian.avel.common.mixin.render.client.geometry;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.world.render.AvelHandItems;
import dev.elifian.avel.common.world.render.AvelHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
//#if MC >= 26.3
//$$ import net.minecraft.client.Minecraft;
//$$ import net.minecraft.client.renderer.FirstPersonHandsAndItemsRenderer;
//$$ import net.minecraft.client.renderer.state.level.FirstPersonHandsAndItemsRenderState;
//$$ import net.minecraft.client.renderer.state.level.PlayerRenderState;
//#else
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.ItemInHandRenderer;
//#endif

//#if MC >= 26.3
//$$ @Mixin(FirstPersonHandsAndItemsRenderer.class)
//#else
@Mixin(ItemInHandRenderer.class)
//#endif
abstract class ItemInHandRendererMixin {
//#if MC >= 26.3
    //$$ @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    //$$ private void avel$replaceOrSkipArm(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partialTicks, float xRot, InteractionHand hand, float attack, ItemStack heldItem, float inverseArmHeight, PoseStack poseStack, MultiBufferSource submitNodeCollector, int lightCoords, CallbackInfo ci) {
        //$$ if (AvelHandRenderer.shouldSkipArm(heldItem) || AvelHandItems.replacesVanillaArm(Minecraft.getInstance().player, hand, heldItem, poseStack, submitNodeCollector, lightCoords, partialTicks, attack, inverseArmHeight)) {
            //$$ ci.cancel();
        //$$ }
    //$$ }
//#else
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void avel$replaceOrSkipArm(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swingProgress, ItemStack heldItem, float equippedProgress, PoseStack poseStack, MultiBufferSource buffers, int packedLight, CallbackInfo ci) {
        boolean isArmReplaced = AvelHandItems.replacesVanillaArm(player, hand, heldItem, poseStack, buffers, packedLight, partialTick, swingProgress, equippedProgress);
        if (isArmReplaced || AvelHandRenderer.shouldSkipArm(heldItem)) ci.cancel();
    }
//#endif
}
