package dev.elifian.chaoslumen.common.api.shadow;

import java.util.function.Predicate;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;

/**
 * Which objects cast shadows in the pack's shadow map, independent of the pack's {@code shadowEntities} /
 * {@code shadowBlockEntities} switches: a mod can keep contraptions, ships or machines casting shadows on a pack that
 * turns entity shadows off, or drop shadows of holograms, particles drawn as entities or glow layers.
 *
 * <p>Decisions are per owner; for one object type the most recently set decision of any owner wins, and
 * {@link #clear(String)} removes all of an owner's decisions. Objects without a decision follow the pack. Phase
 * renderers opt in with {@code LumenPhaseRenderer.Registration.castingShadow()}. Render thread only; applies from the
 * next shadow pass.</p>
 */
public interface LumenShadowControl {
    /** Forces entities of {@code type} to cast ({@code true}) or not cast ({@code false}) shadows. */
    void setCastsShadow(String owner, EntityType<?> type, boolean castsShadow);

    /** Forces block entities of {@code type} (their renderers) to cast or not cast shadows. */
    void setCastsShadow(String owner, BlockEntityType<?> type, boolean castsShadow);

    /**
     * Forces geometry of an entity or block entity render type to cast or not cast shadows; {@code false} drops those
     * buffers from the shadow pass (e.g. an energy shield layer), {@code true} only lets them through objects that cast.
     * The terrain layers {@code RenderType.solid()}, {@code cutout()}, {@code cutoutMipped()} and
     * {@code translucent()} switch the whole terrain layer (with Sodium/Embeddium the three opaque layers are drawn
     * together and only dropped when all three are {@code false}).
     */
    void setCastsShadow(String owner, RenderType renderType, boolean castsShadow);

    /**
     * Decides per entity before type decisions; {@link EntityDecision#FOLLOW_TYPE} leaves the entity to them. One filter
     * per owner (setting another replaces it); filters of different owners are asked newest first.
     */
    void setEntityFilter(String owner, EntityFilter filter);

    /** Removes every decision and filter of {@code owner}. */
    void clear(String owner);

    /** Whether {@code entity} casts a shadow; {@code packDefault} is the pack's own choice for it. */
    boolean castsShadow(Entity entity, boolean packDefault);

    /** Whether {@code blockEntity} casts a shadow; {@code packDefault} is the pack's own choice for it. */
    boolean castsShadow(BlockEntity blockEntity, boolean packDefault);

    /** Whether geometry of {@code renderType} is kept in the shadow pass. */
    boolean castsShadow(RenderType renderType);

    /** Whether any decision forces some entity or block entity to cast although the pack skips that category. */
    boolean hasForcedCasters();

    /** Per-entity shadow decision of an {@link EntityFilter}. */
    enum EntityDecision {
        /** The entity casts a shadow. */
        CAST,
        /** The entity casts no shadow. */
        SKIP,
        /** Type decisions and the pack decide. */
        FOLLOW_TYPE
    }

    /** Per-entity shadow decision, e.g. only ships near the player or only invisible-flagged mobs. */
    @FunctionalInterface
    interface EntityFilter {
        /** Decision for {@code entity}; called once per entity and shadow pass. */
        EntityDecision decide(Entity entity);

        /** Filter casting for entities matching {@code predicate}, following types otherwise. */
        static EntityFilter castingWhen(Predicate<Entity> predicate) {
            return entity -> predicate.test(entity) ? EntityDecision.CAST : EntityDecision.FOLLOW_TYPE;
        }

        /** Filter skipping entities matching {@code predicate}, following types otherwise. */
        static EntityFilter skippingWhen(Predicate<Entity> predicate) {
            return entity -> predicate.test(entity) ? EntityDecision.SKIP : EntityDecision.FOLLOW_TYPE;
        }
    }
}
