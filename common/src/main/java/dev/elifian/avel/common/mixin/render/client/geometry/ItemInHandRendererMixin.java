package dev.elifian.avel.common.mixin.render.client.geometry;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.world.render.AvelHandItems;
import dev.elifian.avel.common.world.render.AvelHandMotion;
import dev.elifian.avel.common.world.render.AvelHandRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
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
//$$ import org.spongepowered.asm.mixin.injection.ModifyArg;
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
//#if MC < 26.3
    private static final String RENDER_RIGHT_HAND = "Lnet/minecraft/client/renderer/entity/player/PlayerRenderer;renderRightHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;)V";
    private static final String RENDER_LEFT_HAND = "Lnet/minecraft/client/renderer/entity/player/PlayerRenderer;renderLeftHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/client/player/AbstractClientPlayer;)V";

//#endif
//#if MC >= 26.3
    //$$ @Inject(method = "submitArmWithItem", at = @At("HEAD"), cancellable = true)
    //$$ private void avel$replaceOrSkipArm(PlayerRenderState playerState, FirstPersonHandsAndItemsRenderState state, float partialTicks, float xRot, InteractionHand hand, float attack, ItemStack heldItem, float inverseArmHeight, PoseStack poseStack, MultiBufferSource submitNodeCollector, int lightCoords, CallbackInfo ci) {
        //$$ AvelHandRenderer.beginArm(hand, heldItem);
        //$$ if (AvelHandRenderer.shouldSkipArm(heldItem) || AvelHandItems.replacesVanillaArm(Minecraft.getInstance().player, hand, heldItem, poseStack, submitNodeCollector, lightCoords, partialTicks, attack, inverseArmHeight)) {
            //$$ ci.cancel();
        //$$ }
    //$$ }
//$$
    //$$ @ModifyArg(method = "submitArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/item/ItemStackRenderState;submit(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;III)V"), index = 1)
    //$$ private MultiBufferSource avel$submitItemLeaf(PoseStack poseStack, MultiBufferSource collector, int lightCoords, int overlayCoords, int outlineColor) {
        //$$ return AvelHandRenderer.leafSubmits(collector, poseStack, AvelHandMotion.Leaf.ITEM);
    //$$ }
//$$
    //$$ @ModifyArg(method = "renderPlayerArm", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;renderPlayerHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/HumanoidArm;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;)V"), index = 1)
    //$$ private MultiBufferSource avel$submitArmLeaf(PoseStack poseStack, MultiBufferSource collector, int lightCoords, HumanoidArm side, PlayerRenderState playerState) {
        //$$ return AvelHandRenderer.leafSubmits(collector, poseStack, AvelHandMotion.Leaf.ARM);
    //$$ }
//$$
    //$$ @ModifyArg(method = "renderMapHand", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;renderPlayerHand(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/HumanoidArm;Lnet/minecraft/client/renderer/state/level/PlayerRenderState;)V"), index = 1)
    //$$ private MultiBufferSource avel$submitMapArmLeaf(PoseStack poseStack, MultiBufferSource collector, int lightCoords, HumanoidArm side, PlayerRenderState playerState) {
        //$$ return AvelHandRenderer.leafSubmits(collector, poseStack, AvelHandMotion.Leaf.MAP_ARM);
    //$$ }
//$$
    //$$ @ModifyArg(method = {"renderOneHandedMap", "renderTwoHandedMap"}, at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/FirstPersonHandsAndItemsRenderer;renderMap(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/item/ItemStack;ZLnet/minecraft/client/renderer/state/level/FirstPersonHandsAndItemsRenderState;)V"), index = 1)
    //$$ private MultiBufferSource avel$submitMapLeaf(PoseStack poseStack, MultiBufferSource collector, int lightCoords, ItemStack map, boolean isTwoHanded, FirstPersonHandsAndItemsRenderState state) {
        //$$ return AvelHandRenderer.leafSubmits(collector, poseStack, AvelHandMotion.Leaf.MAP);
    //$$ }
//#else
    @Inject(method = "renderArmWithItem", at = @At("HEAD"), cancellable = true)
    private void avel$replaceOrSkipArm(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swingProgress, ItemStack heldItem, float equippedProgress, PoseStack poseStack, MultiBufferSource buffers, int packedLight, CallbackInfo ci) {
        AvelHandRenderer.beginArm(hand, heldItem);
        boolean isArmReplaced = AvelHandItems.replacesVanillaArm(player, hand, heldItem, poseStack, buffers, packedLight, partialTick, swingProgress, equippedProgress);
        if (isArmReplaced || AvelHandRenderer.shouldSkipArm(heldItem)) ci.cancel();
    }

    // Leaves are taken where their model draws, after the arm's own swing and equip transforms.
    @Inject(method = "renderArmWithItem", at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/ItemInHandRenderer;renderItem(Lnet/minecraft/world/entity/LivingEntity;Lnet/minecraft/world/item/ItemStack;Lnet/minecraft/world/item/ItemDisplayContext;ZLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;I)V"))
    private void avel$beginItemLeaf(AbstractClientPlayer player, float partialTick, float pitch, InteractionHand hand, float swingProgress, ItemStack heldItem, float equippedProgress, PoseStack poseStack, MultiBufferSource buffers, int packedLight, CallbackInfo ci) {
        AvelHandRenderer.beginLeaf(poseStack, AvelHandMotion.Leaf.ITEM);
    }

    @Inject(method = "renderPlayerArm", at = {@At(value = "INVOKE", target = RENDER_RIGHT_HAND), @At(value = "INVOKE", target = RENDER_LEFT_HAND)})
    private void avel$beginArmLeaf(PoseStack poseStack, MultiBufferSource buffers, int packedLight, float equippedProgress, float swingProgress, HumanoidArm side, CallbackInfo ci) {
        AvelHandRenderer.beginLeaf(poseStack, AvelHandMotion.Leaf.ARM);
    }

    @Inject(method = "renderMapHand", at = {@At(value = "INVOKE", target = RENDER_RIGHT_HAND), @At(value = "INVOKE", target = RENDER_LEFT_HAND)})
    private void avel$beginMapArmLeaf(PoseStack poseStack, MultiBufferSource buffers, int packedLight, HumanoidArm side, CallbackInfo ci) {
        AvelHandRenderer.beginLeaf(poseStack, AvelHandMotion.Leaf.MAP_ARM);
    }

    @Inject(method = "renderMap", at = @At("HEAD"))
    private void avel$beginMapLeaf(PoseStack poseStack, MultiBufferSource buffers, int packedLight, ItemStack map, CallbackInfo ci) {
        AvelHandRenderer.beginLeaf(poseStack, AvelHandMotion.Leaf.MAP);
    }
//#endif
}
