package dev.elifian.chaoslumen.common.api.chunk;

/**
 * Model transforms for moving geometry: ships, contraptions and other blocks that move through the level. Pack
 * programs of every family (terrain, block, entities and the rest, gbuffers and shadow pass) see the geometry at its
 * transformed position and receive the previous frame's transform for motion vectors and TAA reprojection; see
 * {@link LumenChunkTransform} for the coordinate spaces and the GLSL members.
 *
 * <p>Mods that draw moving geometry themselves wrap the draw in a scope:</p>
 *
 * <pre>{@code
 * try (LumenChunkTransforms.Scope scope = api.chunkTransforms().push(LumenChunkTransform.alreadyMoved(model, previous))) {
 *     drawContraption(poseStack, buffers);
 *     buffers.endBatch();
 * }
 * }</pre>
 *
 * <p>The transform applies to draws issued while the scope is open; batched vertex buffers have to be flushed
 * inside it. Scopes nest, the innermost wins and replaces section transforms. Mods that move real level sections
 * register a {@link LumenChunkSectionTransformProvider} instead. All methods run on the render thread.</p>
 */
public interface LumenChunkTransforms {
    /** Applies {@code transform} to the draws issued until the returned scope is closed. */
    Scope push(LumenChunkTransform transform);

    /** Closes the innermost open scope; same as closing it. */
    void pop();

    /** Transform of the innermost open scope, or {@code null} outside any scope. */
    LumenChunkTransform current();

    /** Adds a provider asked for every drawn terrain section; providers are asked in registration order. */
    void register(LumenChunkSectionTransformProvider provider);

    /** Removes a provider added with {@link #register}. */
    void unregister(LumenChunkSectionTransformProvider provider);

    /** An open {@link #push} scope; closing it more than once has no effect. */
    interface Scope extends AutoCloseable {
        /** Pops this scope and every scope opened inside it that is still open. */
        @Override
        void close();
    }
}
