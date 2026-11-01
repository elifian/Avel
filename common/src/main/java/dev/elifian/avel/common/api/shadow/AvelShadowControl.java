package dev.elifian.avel.common.api.shadow;

import dev.elifian.chaoslib.common.api.ChaosApi;
import java.util.function.Predicate;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
//#if MC >= 26.3
//$$ import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
//#endif

/**
 * Overrides shadow casting for entities, block entities, and render types. The latest decision wins per target and
 * applies from the next shadow pass.
 */
@ChaosApi.Since("0.1.0")
public interface AvelShadowControl {
    void setCastsShadow(String owner, EntityType<?> type, boolean castsShadow);

    void setCastsShadow(String owner, BlockEntityType<?> type, boolean castsShadow);

    void setCastsShadow(String owner, RenderType renderType, boolean castsShadow);

    /**
     * Decides per entity before type decisions; EntityDecision.FOLLOW_TYPE leaves the entity to them. One filter
     * per owner (setting another replaces it); filters of different owners are asked newest first.
     */
    void setEntityFilter(String owner, EntityFilter filter);

    void clear(String owner);

    /** Whether entity casts a shadow; packDefault is the pack's own choice for it. */
    boolean castsShadow(Entity entity, boolean packDefault);

    /** Whether blockEntity casts a shadow; packDefault is the pack's own choice for it. */
    boolean castsShadow(BlockEntity blockEntity, boolean packDefault);

    boolean castsShadow(RenderType renderType);

    boolean hasForcedCasters();

    enum EntityDecision {
        CAST,
        SKIP,
        FOLLOW_TYPE
    }

    @FunctionalInterface
    interface EntityFilter {
        EntityDecision decide(Entity entity);

        static EntityFilter castingWhen(Predicate<Entity> predicate) {
            return entity -> predicate.test(entity) ? EntityDecision.CAST : EntityDecision.FOLLOW_TYPE;
        }

        /** Filter skipping entities matching predicate, following types otherwise. */
        static EntityFilter skippingWhen(Predicate<Entity> predicate) {
            return entity -> predicate.test(entity) ? EntityDecision.SKIP : EntityDecision.FOLLOW_TYPE;
        }
    }

//#if MC >= 26.3
    //$$ /**
     //$$ * Forces geometry of an entity or block entity render type to cast or not cast shadows; false drops those
     //$$ * buffers from the shadow pass (e.g. an energy shield layer), true only lets them through objects that cast.
     //$$ * Terrain layers are switched through the ChunkSectionLayer overload.
     //$$ */
//$$
    //$$ /**
     //$$ * Switches a whole terrain layer; SOLID, CUTOUT and TRANSLUCENT are the layers Minecraft draws. With
     //$$ * Sodium/Embeddium the opaque layers are drawn together and only dropped when all of them are false.
     //$$ */
    //$$ @ChaosApi.Since("0.1.0")
    //$$ void setCastsShadow(String owner, ChunkSectionLayer layer, boolean castsShadow);
//$$
    //$$ @ChaosApi.Since("0.1.0")
    //$$ boolean castsShadow(ChunkSectionLayer layer);
//#else
    /**
     * Forces geometry of an entity or block entity render type to cast or not cast shadows; false drops those
     * buffers from the shadow pass (e.g. an energy shield layer), true only lets them through objects that cast.
     * The terrain layers RenderType.solid(), cutout(), cutoutMipped() and translucent() switch the whole terrain
     * layer (with Sodium/Embeddium the three opaque layers are drawn together and only dropped when all three are false).
     */
//#endif
}
