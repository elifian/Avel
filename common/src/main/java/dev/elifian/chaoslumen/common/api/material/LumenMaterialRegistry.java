package dev.elifian.chaoslumen.common.api.material;

import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/**
 * Maps mod content to ids from the active pack's material files. Explicit assignments beat treat*Like references,
 * which beat pack entries; unresolved queries return -1.
 */
@ChaosApi.Since("0.1.0")
public interface LumenMaterialRegistry {
    /** Treats block like reference (same pack id, e.g. a modded leaf like oak leaves). */
    void treatBlockLike(Block block, Block reference);

    /** Pins every state of block to packId. */
    void assignBlockId(Block block, int packId);

    /** Pins one block state to packId; wins over .assignBlockId for that state. */
    void assignBlockStateId(BlockState state, int packId);

    /** Removes every explicit or inherited assignment for a block and its states. */
    void forgetBlock(Block block);

    /** Treats item like reference. */
    void treatItemLike(Item item, Item reference);

    /** Pins item to packId. */
    void assignItemId(Item item, int packId);

    /** Treats entity type type like reference. */
    void treatEntityLike(EntityType<?> type, EntityType<?> reference);

    /** Pins entity type type to packId. */
    void assignEntityId(EntityType<?> type, int packId);

    /** Resolved pack id for the default state of block; -1 when unassigned. */
    int blockId(Block block);

    /** Resolved pack id for a block state (state filters and tags applied); -1 when unassigned. */
    int blockStateId(BlockState state);

    /** Resolved pack id for an item; -1 when unassigned. */
    int itemId(Item item);

    /** Resolved pack id for an entity type; -1 when unassigned. */
    int entityId(EntityType<?> type);

    /**
     * Gives a fluid the reference fluid's material id, chunk layer, and camera-medium behavior. This lets a custom
     * fluid use a pack's water or lava rendering without editing the pack. An explicit fluid id takes precedence.
     * Changing the mapping rebuilds terrain meshes.
     */
    void treatFluidLike(Fluid fluid, Fluid reference);

    /** Assigns one pack id to every state of a fluid, including fluids without their own block. */
    void assignFluidId(Fluid fluid, int packId);

    /** Removes .treatFluidLike and .assignFluidId for fluid. */
    void forgetFluid(Fluid fluid);

    /** Resolved terrain pack id of a fluid state, as written for its quads; -1 when unassigned. */
    int fluidId(FluidState state);

    /**
     * Makes every state of a block emissive. Terrain meshes are rebuilt. The palette preserves up to fifteen distinct
     * block emissions; later values reuse the nearest existing entry.
     */
    void setEmission(Block block, LumenEmission emission);

    /** Makes item emissive wherever it is rendered (hand, ground, frames, GUI-in-world). */
    void setEmission(Item item, LumenEmission emission);

    /** Makes every entity of type emissive; per-object effects can add to it. */
    void setEmission(EntityType<?> type, LumenEmission emission);

    /**
     * Makes everything drawn with renderType emissive (for example a mod's glow layer), whichever entity,
     * block entity or item draws it.
     */
    void setEmission(RenderType renderType, LumenEmission emission);

    /** Emission set for block, LumenEmission.NONE when none. */
    LumenEmission emission(Block block);

    /** Emission set for item, LumenEmission.NONE when none. */
    LumenEmission emission(Item item);

    /** Emission set for entity type type, LumenEmission.NONE when none. */
    LumenEmission emission(EntityType<?> type);

    /** Emission set for renderType, LumenEmission.NONE when none. */
    LumenEmission emission(RenderType renderType);
}
