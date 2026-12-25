package dev.elifian.avel.common.runtime.graph;

import java.util.HashMap;
import java.util.Map;
import org.jetbrains.annotations.Nullable;

/**
 * Effects of {@code External} nodes by effect id and scene sources of {@code SceneDraw} nodes outside the segments by
 * view id, looked up once when a plan binds. Render thread only; owns the registered effects and closes them.
 */
public final class AvelGraphEffects implements AutoCloseable {
    private final Map<String, AvelGraphEffect> effects = new HashMap<>();
    private final Map<String, AvelSceneSource> sceneSources = new HashMap<>();

    /** Registers an effect; a plan bound afterwards runs it for every {@code External} node with the id. */
    public void register(String effect, AvelGraphEffect implementation) {
        AvelGraphEffect previous = this.effects.put(effect, implementation);
        if (previous != null) previous.close();
    }

    public void registerSource(String view, AvelSceneSource source) {
        this.sceneSources.put(view, source);
    }

    public @Nullable AvelGraphEffect effect(String effect) {
        return this.effects.get(effect);
    }

    public @Nullable AvelSceneSource sceneSource(String view) {
        return this.sceneSources.get(view);
    }

    @Override
    public void close() {
        for (AvelGraphEffect effect : this.effects.values()) effect.close();
        this.effects.clear();
        this.sceneSources.clear();
    }
}
