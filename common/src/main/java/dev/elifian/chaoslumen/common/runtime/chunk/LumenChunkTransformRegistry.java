package dev.elifian.chaoslumen.common.runtime.chunk;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.chunk.LumenChunkSectionTransformProvider;
import dev.elifian.chaoslumen.common.api.chunk.LumenChunkTransform;
import dev.elifian.chaoslumen.common.api.chunk.LumenChunkTransforms;
import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import net.minecraft.core.SectionPos;
import org.joml.Matrix4d;
import org.joml.Matrix4dc;

public final class LumenChunkTransformRegistry implements LumenChunkTransforms {
    private final List<LumenChunkTransform> openScopes = new ArrayList<>();
    private final List<LumenChunkSectionTransformProvider> providers = new CopyOnWriteArrayList<>();
    private int scopeGeneration;
    private boolean isPushedThisFrame;
    private boolean wasPushedLastFrame;
    private Map<Object, Matrix4d> modelsThisFrame = new IdentityHashMap<>();
    private Map<Object, Matrix4d> modelsLastFrame = new IdentityHashMap<>();

    public LumenChunkTransformRegistry() {
        LumenChunkDrawTransform.install(this);
    }

    @Override
    public Scope push(LumenChunkTransform transform) {
        Objects.requireNonNull(transform, "transform");
        this.openScopes.add(transform);
        this.isPushedThisFrame = true;
        LumenChunkDrawTransform.scopeChanged();
        return new OpenScope(this.openScopes.size(), this.scopeGeneration);
    }

    @Override
    public void pop() {
        if (this.openScopes.isEmpty()) {
            throw new IllegalStateException("No chunk transform scope is open");
        }
        closeScopesFrom(this.openScopes.size());
    }

    @Override
    public LumenChunkTransform current() {
        return this.openScopes.isEmpty() ? null : this.openScopes.get(this.openScopes.size() - 1);
    }

    @Override
    public void register(LumenChunkSectionTransformProvider provider) {
        this.providers.add(Objects.requireNonNull(provider, "provider"));
    }

    @Override
    public void unregister(LumenChunkSectionTransformProvider provider) {
        this.providers.remove(provider);
    }

    boolean hasProviders() {
        return !this.providers.isEmpty();
    }

    boolean hasMovingGeometry() {
        return hasProviders() || this.isPushedThisFrame || this.wasPushedLastFrame;
    }

    LumenChunkTransform sectionTransform(SectionPos section) {
        for (LumenChunkSectionTransformProvider provider : this.providers) {
            LumenChunkTransform transform = provider.transform(section);
            if (transform != null) {
                return transform;
            }
        }
        return null;
    }

    public Matrix4dc previousModel(Object key, Matrix4dc model) {
        this.modelsThisFrame.computeIfAbsent(key, ignored -> new Matrix4d()).set(model);
        Matrix4d previous = this.modelsLastFrame.get(key);
        return previous == null ? model : previous;
    }

    void beginFrame() {
        Map<Object, Matrix4d> drawnLastFrame = this.modelsThisFrame;
        this.modelsThisFrame = this.modelsLastFrame;
        this.modelsThisFrame.clear();
        this.modelsLastFrame = drawnLastFrame;
        this.wasPushedLastFrame = this.isPushedThisFrame;
        this.isPushedThisFrame = false;
        if (this.openScopes.isEmpty()) {
            return;
        }
        ChaosLumen.LOGGER.warn("{} chunk transform scope(s) were left open over a frame; closing them",
                this.openScopes.size());
        this.openScopes.clear();
        this.scopeGeneration++;
    }

    private void closeScopesFrom(int depth) {
        if (depth > this.openScopes.size()) {
            return;
        }
        this.openScopes.subList(depth - 1, this.openScopes.size()).clear();
        LumenChunkDrawTransform.scopeChanged();
    }

    private final class OpenScope implements Scope {
        private final int depth;
        private final int generation;
        private boolean isClosed;

        private OpenScope(int depth, int generation) {
            this.depth = depth;
            this.generation = generation;
        }

        @Override
        public void close() {
            if (this.isClosed) {
                return;
            }
            this.isClosed = true;
            if (this.generation == LumenChunkTransformRegistry.this.scopeGeneration) {
                closeScopesFrom(this.depth);
            }
        }
    }
}
