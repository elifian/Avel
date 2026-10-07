package dev.elifian.chaoslumen.common.api.chunk;

import net.minecraft.core.SectionPos;

/**
 * Moves real level sections that Minecraft draws as terrain: a physics mod that lifts a group of sections returns
 * their transform here instead of drawing them itself. Every terrain draw of a section by Minecraft's own section
 * renderer asks the providers in registration order and uses the first non-null answer, in the gbuffers and in the
 * shadow pass. Sodium/Embeddium batch a whole region into one draw and are not split per section: with them, moved
 * sections draw at their stored position.
 *
 * <p>Runs on the render thread for every drawn section of every terrain layer, so answer from a lookup prepared
 * beforehand and return {@code null} quickly for sections that do not move. The transform's vertex positions are those
 * of the terrain draw, relative to the camera: use {@link LumenChunkTransform#moving}. Shadow culling still uses the
 * section's stored position.</p>
 */
@FunctionalInterface
public interface LumenChunkSectionTransformProvider {
    /** Transform of {@code section} this frame, or {@code null} when it does not move. */
    LumenChunkTransform transform(SectionPos section);
}
