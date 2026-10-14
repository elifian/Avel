package dev.elifian.chaoslumen.common.api.chunk;

import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.core.SectionPos;

/**
 * Supplies transforms for level sections drawn by Minecraft's, Sodium's or Embeddium's terrain renderer while a pack is
 * active. Providers run on the render thread in registration order, once per drawn section and pass, so keep them to
 * a map lookup. Under Sodium a region holding transformed sections is drawn in several batches.
 */
@FunctionalInterface
@ChaosApi.Since("0.1.0")
public interface LumenChunkSectionTransformProvider {
    /** Current transform, or null for a stationary section. */
    LumenChunkTransform transform(SectionPos section);
}
