package dev.elifian.chaoslumen.common.api.hand;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * Draws a held item (and its arm) in first person instead of vanilla. While a pack is active the geometry written to
 * Context.buffers() is shaded by the pack's hand programs (gbuffers_hand / gbuffers_hand_water)
 * like vanilla's held items.
 */
@FunctionalInterface
public interface LumenHandItemRenderer {
    /**
     * Draws the item of context; returns false to let vanilla draw this hand instead. Called once per
     * hand pass: with a pack the opaque and translucent parts are drawn in separate passes
     * (Context.drawsOpaque(), Context.drawsTranslucent()), without one both flags are true.
     */
    boolean render(Context context);

    /** Inputs of one first-person item draw. */
    interface Context {
        /** Player holding the item. */
        AbstractClientPlayer player();

        /** Hand holding the item. */
        InteractionHand hand();

        /** Item stack in the hand. */
        ItemStack stack();

        /** Camera-relative pose with view bobbing and hand scale applied; push before transforming. */
        PoseStack poseStack();

        /** Buffers of the hand pass; geometry must be written here to reach the pack's hand programs. */
        MultiBufferSource buffers();

        /** Packed light at the player. */
        int packedLight();

        /** Frame partial tick. */
        float partialTick();

        /** Attack swing progress 0..1. */
        float swingProgress();

        /** Equip animation progress, 0 = fully raised. */
        float equipProgress();

        boolean drawsOpaque();

        boolean drawsTranslucent();
    }
}
