package dev.elifian.avel.common.mixin.compat.distanthorizons.access;

import com.seibel.distanthorizons.core.render.QuadTree.LodQuadTree;
import java.util.Set;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Section positions Distant Horizons has not generated yet: waiting for a generator, or generating. Concurrent sets. */
@Mixin(value = LodQuadTree.class, remap = false)
public interface LodQuadTreeAccessor {
    @Accessor(value = "missingGenerationPosSet", remap = false)
    Set<Long> avel$missingGenerationPositions();

    @Accessor(value = "queuedGenerationPosSet", remap = false)
    Set<Long> avel$queuedGenerationPositions();
}
