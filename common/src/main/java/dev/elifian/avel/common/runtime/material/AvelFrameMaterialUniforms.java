package dev.elifian.avel.common.runtime.material;

import dev.elifian.avel.common.api.material.AvelEmission;
import dev.elifian.avel.common.mixin.render.client.pipeline.GameRendererAccessor;
import dev.elifian.avel.common.runtime.material.id.AvelDrawIds;
import dev.elifian.avel.common.runtime.material.id.AvelHeldBlocks;
import dev.elifian.avel.common.runtime.uniform.AvelFrameLayout;
import dev.elifian.avel.common.runtime.uniform.AvelFrameWriter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class AvelFrameMaterialUniforms {
    private static final int NO_LIGHT = 0;
    private static final int NO_SELECTED_BLOCK_ID = 0;
    private static final float NO_SELECTION_POSITION = -256.0f;
    private static final double BLOCK_CENTER_OFFSET = 0.5;
    private static final int EMISSION_PALETTE = AvelFrameLayout.offset("avelEmissionPalette");
    private static final float UNUSED = 0.0f;

    private AvelFrameMaterialUniforms() {
    }

    public static void writeClearedDrawIds(AvelFrameWriter frame) {
        frame.integer("entityId", AvelDrawIds.NO_ID);
        frame.integer("blockEntityId", AvelDrawIds.NO_ID);
        frame.integer("currentRenderedItemId", AvelDrawIds.NO_ID);
        frame.vec4("avelDrawEmission", UNUSED, UNUSED, UNUSED, UNUSED);
        frame.vec3("avelEntityMotion", 0.0f, 0.0f, 0.0f);
        frame.vec4("avelObjectGlow", UNUSED, UNUSED, UNUSED, UNUSED);
        frame.vec4("avelObjectOutline", UNUSED, UNUSED, UNUSED, UNUSED);
        frame.vec4("avelObjectDissolve", UNUSED, UNUSED, UNUSED, UNUSED);
        frame.vec4("avelObjectDissolveEdge", UNUSED, UNUSED, UNUSED, UNUSED);
    }

    public static void writeEmissionPalette(AvelFrameWriter frame, AvelEmissionPalette palette) {
        for (int index = 0; index < AvelFrameLayout.EMISSION_PALETTE_SIZE; index++) {
            AvelEmission entry = palette.entry(index);
            frame.vec4At(EMISSION_PALETTE + index * AvelFrameLayout.VEC4_ARRAY_STRIDE, entry.strength(),
                    entry.brightnessThreshold(), UNUSED, UNUSED);
        }
    }

    public static void writeHeldItems(AvelFrameWriter frame, AvelMaterialRegistryImpl materials,
            boolean mainHandCarriesBrighterLight) {
        LocalPlayer player = Minecraft.getInstance().player;
        HeldItem mainHand = player == null ? HeldItem.EMPTY_HAND : HeldItem.of(player.getMainHandItem(), materials);
        HeldItem offHand = player == null ? HeldItem.EMPTY_HAND : HeldItem.of(player.getOffhandItem(), materials);
        int mainHandLight = mainHand.blockLightValue();
        if (mainHandCarriesBrighterLight) {
            mainHandLight = Math.max(mainHandLight, offHand.blockLightValue());
        }
        frame.integer("heldItemId", mainHand.itemId());
        frame.integer("heldItemId2", offHand.itemId());
        frame.integer("heldBlockLightValue", mainHandLight);
        frame.integer("heldBlockLightValue2", offHand.blockLightValue());
    }

    public static void writeSelectedBlock(AvelFrameWriter frame, AvelMaterialRegistryImpl materials) {
        Minecraft minecraft = Minecraft.getInstance();
        BlockPos outlinedBlock = outlinedBlockPosition(minecraft);
        if (outlinedBlock == null) {
            frame.integer("currentSelectedBlockId", NO_SELECTED_BLOCK_ID);
            frame.vec3("currentSelectedBlockPos", NO_SELECTION_POSITION, NO_SELECTION_POSITION,
                    NO_SELECTION_POSITION);
            return;
        }
        Vec3 camera = minecraft.gameRenderer.getMainCamera().getPosition();
        frame.integer("currentSelectedBlockId", selectedBlockId(minecraft.level, outlinedBlock, materials));
        frame.vec3("currentSelectedBlockPos",
                (float) (outlinedBlock.getX() + BLOCK_CENTER_OFFSET - camera.x),
                (float) (outlinedBlock.getY() + BLOCK_CENTER_OFFSET - camera.y),
                (float) (outlinedBlock.getZ() + BLOCK_CENTER_OFFSET - camera.z));
    }

    private static BlockPos outlinedBlockPosition(Minecraft minecraft) {
        if (minecraft.level == null) {
            return null;
        }
        if (!(minecraft.hitResult instanceof BlockHitResult hit) || hit.getType() != HitResult.Type.BLOCK) {
            return null;
        }
        boolean isOutlineShown = ((GameRendererAccessor) minecraft.gameRenderer).avel$shouldRenderBlockOutline();
        return isOutlineShown ? hit.getBlockPos() : null;
    }

    private static int selectedBlockId(ClientLevel level, BlockPos position, AvelMaterialRegistryImpl materials) {
        BlockState state = level.getBlockState(position);
        if (state.isAir() || !level.getWorldBorder().isWithinBounds(position)) {
            return NO_SELECTED_BLOCK_ID;
        }
        return materials.blockStateId(state);
    }

    private record HeldItem(int itemId, int blockLightValue) {
        static final HeldItem EMPTY_HAND = new HeldItem(AvelMaterialRegistryImpl.UNASSIGNED, NO_LIGHT);

        static HeldItem of(ItemStack stack, AvelMaterialRegistryImpl materials) {
            return new HeldItem(materials.itemId(stack.getItem()), heldBlockLightEmission(stack));
        }

        private static int heldBlockLightEmission(ItemStack stack) {
            BlockState state = AvelHeldBlocks.placedState(stack);
            return state == null ? NO_LIGHT : state.getLightEmission();
        }
    }
}
