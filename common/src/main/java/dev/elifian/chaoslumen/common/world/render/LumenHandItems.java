package dev.elifian.chaoslumen.common.world.render;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.hand.LumenHandItemRenderer;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.control.scene.LumenHandControlImpl;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

public final class LumenHandItems {
    private LumenHandItems() {
    }

    public static boolean replacesVanillaArm(AbstractClientPlayer player, InteractionHand hand, ItemStack heldItem,
            PoseStack poseStack, MultiBufferSource buffers, int packedLight, float partialTick, float swingProgress,
            float equipProgress) {
        LumenHandControlImpl hands = LumenRuntimeManager.get().hands();
        if (hands.isHidden(hand)) {
            return true;
        }
        LumenHandItemRenderer renderer = heldItem.isEmpty() || !hands.hasItemRenderers()
                ? null : hands.itemRenderer(heldItem.getItem());
        if (renderer == null) {
            return false;
        }
        HandItemContext context = new HandItemContext(player, hand, heldItem, poseStack, buffers, packedLight,
                partialTick, swingProgress, equipProgress, LumenHandRenderer.drawsOpaqueGeometry(),
                LumenHandRenderer.drawsTranslucentGeometry());
        return renderSafely(renderer, context);
    }

    private static boolean renderSafely(LumenHandItemRenderer renderer, HandItemContext context) {
        context.poseStack().pushPose();
        try {
            return renderer.render(context);
        } catch (RuntimeException failure) {
            ChaosLumen.LOGGER.error("Hand item renderer for {} failed", context.stack(), failure);
            return false;
        } finally {
            context.poseStack().popPose();
        }
    }

    private record HandItemContext(AbstractClientPlayer player, InteractionHand hand, ItemStack stack,
            PoseStack poseStack, MultiBufferSource buffers, int packedLight, float partialTick, float swingProgress,
            float equipProgress, boolean drawsOpaque,
            boolean drawsTranslucent) implements LumenHandItemRenderer.Context {
    }
}
