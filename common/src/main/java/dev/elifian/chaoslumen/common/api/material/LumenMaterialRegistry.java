package dev.elifian.chaoslumen.common.api.material;

import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.FluidState;

/**
 * Lets mods place their content into the active pack's material ids ({@code block.properties},
 * {@code item.properties}, {@code entity.properties} semantics) without editing the pack. These ids reach the pack
 * as {@code mc_Entity.x} on terrain and as the {@code entityId}, {@code blockEntityId},
 * {@code currentRenderedItemId}, {@code heldItemId}/{@code heldItemId2} and {@code currentSelectedBlockId} uniforms.
 *
 * <p>Resolution precedence, highest first:
 * <ol>
 *   <li>an explicit state id ({@link #assignBlockStateId});</li>
 *   <li>an explicit block/item/entity id ({@link #assignBlockId}, {@link #assignItemId},
 *       {@link #assignEntityId});</li>
 *   <li>a {@code treat*Like} reference, resolved recursively (up to 8 hops) through the same rules; for blocks the
 *       state is carried over by property name, so a modded double plant with {@code half=lower} matches the
 *       reference's {@code half=lower} entry;</li>
 *   <li>the pack's own entries in file order: plain block entries ({@code name}, {@code ns:name},
 *       {@code name:prop=value[,value…]}) before tag entries ({@code %ns:tag[:prop=value]}), the first match
 *       winning.</li>
 * </ol>
 *
 * <p>Every query returns {@code -1} when nothing assigns an id ({@code 0} is a legal pack id). Assignments may be
 * made at any time; terrain meshes are rebuilt automatically when they change ids of the active pack.
 */
public interface LumenMaterialRegistry {
    /** Treats {@code block} like {@code reference} (same pack id, e.g. a modded leaf like oak leaves). */
    void treatBlockLike(Block block, Block reference);

    /** Pins every state of {@code block} to {@code packId}. */
    void assignBlockId(Block block, int packId);

    /** Pins one block state to {@code packId}; wins over {@link #assignBlockId} for that state. */
    void assignBlockStateId(BlockState state, int packId);

    /**
     * Removes every assignment made for {@code block} and its states ({@link #treatBlockLike}, {@link #assignBlockId},
     * {@link #assignBlockStateId}); the pack's own entries apply again.
     */
    void forgetBlock(Block block);

    /** Treats {@code item} like {@code reference}. */
    void treatItemLike(Item item, Item reference);

    /** Pins {@code item} to {@code packId}. */
    void assignItemId(Item item, int packId);

    /** Treats entity type {@code type} like {@code reference}. */
    void treatEntityLike(EntityType<?> type, EntityType<?> reference);

    /** Pins entity type {@code type} to {@code packId}. */
    void assignEntityId(EntityType<?> type, int packId);

    /** Resolved pack id for the default state of {@code block}; {@code -1} when unassigned. */
    int blockId(Block block);

    /** Resolved pack id for a block state (state filters and tags applied); {@code -1} when unassigned. */
    int blockStateId(BlockState state);

    /** Resolved pack id for an item; {@code -1} when unassigned. */
    int itemId(Item item);

    /** Resolved pack id for an entity type; {@code -1} when unassigned. */
    int entityId(EntityType<?> type);

    /**
     * Renders {@code fluid} as the {@code reference} fluid's family on any pack, e.g. a modded oil or molten metal like
     * {@code Fluids.LAVA} and a modded coolant like {@code Fluids.WATER}: its terrain quads carry the reference's pack id
     * ({@code mc_Entity.x}, source and flowing states matched by level) so the pack applies its water waves, reflections
     * and refraction or its lava glow. While a pack is active the fluid is also meshed in the reference's chunk layer
     * (translucent like water) and a camera inside it reports the reference's {@code isEyeInWater} (1 water, 2 lava).
     * Wins over the pack's entries for the fluid's block; {@link #assignFluidId} wins over it. Terrain meshes are
     * rebuilt.
     */
    void treatFluidLike(Fluid fluid, Fluid reference);

    /**
     * Pins the terrain pack id of every state of {@code fluid}, also for fluids that have no block of their own (where
     * {@link #assignBlockId} cannot reach them).
     */
    void assignFluidId(Fluid fluid, int packId);

    /** Removes {@link #treatFluidLike} and {@link #assignFluidId} for {@code fluid}. */
    void forgetFluid(Fluid fluid);

    /** Resolved terrain pack id of a fluid state, as written for its quads; {@code -1} when unassigned. */
    int fluidId(FluidState state);

    /**
     * Makes every state of {@code block} emissive on any pack ({@link LumenEmission#NONE} removes it). Terrain meshes
     * are rebuilt; up to 15 distinct block emissions are kept exactly, further ones reuse the closest.
     */
    void setEmission(Block block, LumenEmission emission);

    /** Makes {@code item} emissive wherever it is rendered (hand, ground, frames, GUI-in-world). */
    void setEmission(Item item, LumenEmission emission);

    /** Makes every entity of {@code type} emissive; per-object effects can add to it. */
    void setEmission(EntityType<?> type, LumenEmission emission);

    /**
     * Makes everything drawn with {@code renderType} emissive (for example a mod's glow layer), whichever entity,
     * block entity or item draws it.
     */
    void setEmission(RenderType renderType, LumenEmission emission);

    /** Emission set for {@code block}, {@link LumenEmission#NONE} when none. */
    LumenEmission emission(Block block);

    /** Emission set for {@code item}, {@link LumenEmission#NONE} when none. */
    LumenEmission emission(Item item);

    /** Emission set for entity type {@code type}, {@link LumenEmission#NONE} when none. */
    LumenEmission emission(EntityType<?> type);

    /** Emission set for {@code renderType}, {@link LumenEmission#NONE} when none. */
    LumenEmission emission(RenderType renderType);
}
