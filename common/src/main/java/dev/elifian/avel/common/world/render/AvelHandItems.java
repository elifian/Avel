package dev.elifian.avel.common.world.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.api.hand.AvelHandItemRenderer;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.scene.AvelHandControlImpl;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

public final class AvelHandItems {
    private AvelHandItems() {
    }

    public static boolean replacesVanillaArm(AbstractClientPlayer player, InteractionHand hand, ItemStack heldItem, PoseStack poseStack, MultiBufferSource buffers, int packedLight, float partialTick, float swingProgress, float equipProgress) {
        AvelHandControlImpl hands = AvelRuntimeManager.get().hands();
        if (hands.isHidden(hand)) return true;
        AvelHandItemRenderer renderer = heldItem.isEmpty() || !hands.hasItemRenderers() ? null : hands.itemRenderer(heldItem.getItem());
        if (renderer == null) return false;
        HandItemContext context = new HandItemContext(player, hand, heldItem, poseStack, buffers, packedLight, partialTick, swingProgress, equipProgress, drawsOpaqueGeometry(), drawsTranslucentGeometry());
        return renderSafely(renderer, context);
    }

    private static boolean drawsOpaqueGeometry() {
//#if MC >= 26.3
        //$$ return true;
//#else
        return AvelHandRenderer.drawsOpaqueGeometry();
//#endif
    }

    private static boolean drawsTranslucentGeometry() {
//#if MC >= 26.3
        //$$ return true;
//#else
        return AvelHandRenderer.drawsTranslucentGeometry();
//#endif
    }

    private static boolean renderSafely(AvelHandItemRenderer renderer, HandItemContext context) {
        context.poseStack().pushPose();
        try {
            return renderer.render(context);
        } catch (RuntimeException failure) {
            Avel.LOGGER.error("Hand item renderer for {} failed", context.stack(), failure);
            return false;
        } finally {
            context.poseStack().popPose();
        }
    }

    private record HandItemContext(AbstractClientPlayer player, InteractionHand hand, ItemStack stack, PoseStack poseStack, MultiBufferSource buffers, int packedLight, float partialTick, float swingProgress, float equipProgress, boolean drawsOpaque, boolean drawsTranslucent) implements AvelHandItemRenderer.Context {
    }
}
