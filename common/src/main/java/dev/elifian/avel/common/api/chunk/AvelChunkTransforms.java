package dev.elifian.avel.common.api.chunk;

import dev.elifian.chaoslib.common.api.ChaosApi;

/**
 * Applies current and previous transforms to moving geometry for pack rendering and motion vectors. Scoped transforms
 * affect draws until closed; section providers handle geometry drawn by Minecraft's terrain renderer.
 */
@ChaosApi.Since("0.1.0")
public interface AvelChunkTransforms {
    /** Applies transform to the draws issued until the returned scope is closed. */
    Scope push(AvelChunkTransform transform);

    void pop();

    /** Transform of the innermost open scope, or null outside any scope. */
    AvelChunkTransform current();

    /** Providers run in registration order. */
    void register(AvelChunkSectionTransformProvider provider);

    void unregister(AvelChunkSectionTransformProvider provider);

    interface Scope extends AutoCloseable {
        @Override
        void close();
    }
}
