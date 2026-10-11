package dev.elifian.chaoslumen.common.api.chunk;

/**
 * Applies current and previous transforms to moving geometry for pack rendering and motion vectors. Scoped transforms
 * affect draws until closed; section providers handle geometry drawn by Minecraft's terrain renderer.
 */
public interface LumenChunkTransforms {
    /** Applies transform to the draws issued until the returned scope is closed. */
    Scope push(LumenChunkTransform transform);

    void pop();

    /** Transform of the innermost open scope, or null outside any scope. */
    LumenChunkTransform current();

    /** Providers run in registration order. */
    void register(LumenChunkSectionTransformProvider provider);

    void unregister(LumenChunkSectionTransformProvider provider);

    interface Scope extends AutoCloseable {
        @Override
        void close();
    }
}
