package dev.elifian.chaoslumen.common.runtime.material;

import dev.elifian.chaoslumen.common.api.material.LumenEmission;
import dev.elifian.chaoslumen.common.mixin.render.client.pipeline.GameRendererAccessor;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenDrawIds;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenHeldBlocks;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameLayout;
import dev.elifian.chaoslumen.common.runtime.uniform.LumenFrameWriter;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

public final class LumenFrameMaterialUniforms {
    private static final int NO_LIGHT = 0;
    private static final int NO_SELECTED_BLOCK_ID = 0;
    private static final float NO_SELECTION_POSITION = -256.0f;
    private static final double BLOCK_CENTER_OFFSET = 0.5;
    private static final int EMISSION_PALETTE = LumenFrameLayout.offset("lumenEmissionPalette");
    private static final float UNUSED = 0.0f;

    private LumenFrameMaterialUniforms() {
    }

    public static void writeClearedDrawIds(LumenFrameWriter frame) {
        frame.integer("entityId", LumenDrawIds.NO_ID);
        frame.integer("blockEntityId", LumenDrawIds.NO_ID);
        frame.integer("currentRenderedItemId", LumenDrawIds.NO_ID);
        frame.vec4("lumenDrawEmission", UNUSED, UNUSED, UNUSED, UNUSED);
        frame.vec3("lumenEntityMotion", 0.0f, 0.0f, 0.0f);
        frame.vec4("lumenObjectGlow", UNUSED, UNUSED, UNUSED, UNUSED);
        frame.vec4("lumenObjectOutline", UNUSED, UNUSED, UNUSED, UNUSED);
        frame.vec4("lumenObjectDissolve", UNUSED, UNUSED, UNUSED, UNUSED);
        frame.vec4("lumenObjectDissolveEdge", UNUSED, UNUSED, UNUSED, UNUSED);
    }

    public static void writeEmissionPalette(LumenFrameWriter frame, LumenEmissionPalette palette) {
        for (int index = 0; index < LumenFrameLayout.EMISSION_PALETTE_SIZE; index++) {
            LumenEmission entry = palette.entry(index);
            frame.vec4At(EMISSION_PALETTE + index * LumenFrameLayout.VEC4_ARRAY_STRIDE, entry.strength(),
                    entry.brightnessThreshold(), UNUSED, UNUSED);
        }
    }

    public static void writeHeldItems(LumenFrameWriter frame, LumenMaterialRegistryImpl materials,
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

    public static void writeSelectedBlock(LumenFrameWriter frame, LumenMaterialRegistryImpl materials) {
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
        boolean isOutlineShown = ((GameRendererAccessor) minecraft.gameRenderer).chaoslumen$shouldRenderBlockOutline();
        return isOutlineShown ? hit.getBlockPos() : null;
    }

    private static int selectedBlockId(ClientLevel level, BlockPos position, LumenMaterialRegistryImpl materials) {
        BlockState state = level.getBlockState(position);
        if (state.isAir() || !level.getWorldBorder().isWithinBounds(position)) {
            return NO_SELECTED_BLOCK_ID;
        }
        return materials.blockStateId(state);
    }

    private record HeldItem(int itemId, int blockLightValue) {
        static final HeldItem EMPTY_HAND = new HeldItem(LumenMaterialRegistryImpl.UNASSIGNED, NO_LIGHT);

        static HeldItem of(ItemStack stack, LumenMaterialRegistryImpl materials) {
            return new HeldItem(materials.itemId(stack.getItem()), heldBlockLightEmission(stack));
        }

        private static int heldBlockLightEmission(ItemStack stack) {
            BlockState state = LumenHeldBlocks.placedState(stack);
            return state == null ? NO_LIGHT : state.getLightEmission();
        }
    }
}
