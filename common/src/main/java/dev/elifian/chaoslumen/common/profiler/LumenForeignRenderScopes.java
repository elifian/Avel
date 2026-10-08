package dev.elifian.chaoslumen.common.profiler;

import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;

/**
 * Profiler scopes around world drawing done outside ChaosLumen's own phases: loader render-stage events
 * (other mods) and flushes of vanilla's batched entity/block-entity buffers.
 */
public final class LumenForeignRenderScopes {
    private static final String FLUSH_SCOPE = "Batched buffer flush (entities, block entities)";
    private static int stageScope = LumenProfiler.NO_SCOPE;

    private LumenForeignRenderScopes() {
    }

    public static void beginStage(String stage) {
        endStage();
        stageScope = profiler().begin(LumenProfileKind.MOD, "Mod render stage " + stage);
    }

    public static void endStage() {
        profiler().end(stageScope);
        stageScope = LumenProfiler.NO_SCOPE;
    }

    public static void flush(Runnable flush) {
        measure(FLUSH_SCOPE, flush);
    }

    public static void measure(String name, Runnable work) {
        LumenProfiler profiler = profiler();
        int scope = profiler.begin(LumenProfileKind.MOD, name);
        try {
            work.run();
        } finally {
            profiler.end(scope);
        }
    }

    private static LumenProfiler profiler() {
        return LumenRuntimeManager.get().profiler();
    }
}
