package dev.elifian.chaoslumen.common.api.chunk;

import net.minecraft.core.SectionPos;

/**
 * Supplies transforms for level sections drawn by Minecraft's terrain renderer. Providers run on the render thread in
 * registration order; Sodium and Embeddium cannot apply per-section transforms inside their region batches.
 */
@FunctionalInterface
public interface LumenChunkSectionTransformProvider {
    /** Current transform, or null for a stationary section. */
    LumenChunkTransform transform(SectionPos section);
}
