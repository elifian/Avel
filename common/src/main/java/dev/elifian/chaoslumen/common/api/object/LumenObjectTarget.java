package dev.elifian.chaoslumen.common.api.object;

import java.util.Objects;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * The object a {@link LumenObjectEffect} applies to: one entity (by UUID, so the effect survives the entity leaving
 * and re-entering view) or the block entity at one position of one dimension.
 */
public sealed interface LumenObjectTarget permits LumenObjectTarget.EntityTarget, LumenObjectTarget.BlockEntityTarget {
    /** Targets {@code entity}, including its equipment, held items and layers. */
    static EntityTarget entity(Entity entity) {
        return new EntityTarget(entity.getUUID());
    }

    /** Targets the block entity at {@code pos} in {@code level}, including the items it renders. */
    static BlockEntityTarget blockEntity(Level level, BlockPos pos) {
        return new BlockEntityTarget(level.dimension(), pos.immutable());
    }

    /** An entity identified by its UUID. */
    record EntityTarget(UUID entity) implements LumenObjectTarget {
        /** Rejects a missing UUID. */
        public EntityTarget {
            Objects.requireNonNull(entity, "entity");
        }
    }

    /** A block entity identified by its dimension and immutable position. */
    record BlockEntityTarget(ResourceKey<Level> dimension, BlockPos pos) implements LumenObjectTarget {
        /** Rejects a missing dimension or position and stores an immutable copy of {@code pos}. */
        public BlockEntityTarget {
            Objects.requireNonNull(dimension, "dimension");
            pos = Objects.requireNonNull(pos, "pos").immutable();
        }
    }
}
