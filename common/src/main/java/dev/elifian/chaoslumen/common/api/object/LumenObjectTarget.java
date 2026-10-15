package dev.elifian.chaoslumen.common.api.object;

import java.util.Objects;
import java.util.UUID;
import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;

/**
 * The object a LumenObjectEffect applies to: one entity (by UUID, so the effect survives the entity leaving
 * and re-entering view) or the block entity at one position of one dimension.
 */
@ChaosApi.Since("0.1.0")
public sealed interface LumenObjectTarget permits LumenObjectTarget.EntityTarget, LumenObjectTarget.BlockEntityTarget {
    /** Targets entity, including its equipment, held items and layers. */
    static EntityTarget entity(Entity entity) {
        return new EntityTarget(entity.getUUID());
    }

    /** Targets the block entity at pos in level, including the items it renders. */
    static BlockEntityTarget blockEntity(Level level, BlockPos pos) {
        return new BlockEntityTarget(level.dimension(), pos.immutable());
    }

    record EntityTarget(UUID entity) implements LumenObjectTarget {
        public EntityTarget {
            Objects.requireNonNull(entity, "entity");
        }
    }

    record BlockEntityTarget(ResourceKey<Level> dimension, BlockPos pos) implements LumenObjectTarget {
        public BlockEntityTarget {
            Objects.requireNonNull(dimension, "dimension");
            pos = Objects.requireNonNull(pos, "pos").immutable();
        }
    }
}
