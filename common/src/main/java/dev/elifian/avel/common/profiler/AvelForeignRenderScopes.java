package dev.elifian.avel.common.profiler;

import dev.elifian.avel.common.runtime.AvelRuntimeManager;

public final class AvelForeignRenderScopes {
    private static final String FLUSH_SCOPE = "Batched buffer flush (entities, block entities)";
    private static int stageScope = AvelProfiler.NO_SCOPE;

    private AvelForeignRenderScopes() {
    }

    public static void beginStage(String stage) {
        endStage();
        stageScope = profiler().begin(AvelProfileKind.EXTERNAL, "Render stage " + stage);
    }

    public static void endStage() {
        profiler().end(stageScope);
        stageScope = AvelProfiler.NO_SCOPE;
    }

    public static void flush(Runnable flush) {
        measure(FLUSH_SCOPE, flush);
    }

    public static void measure(String name, Runnable work) {
        AvelProfiler profiler = profiler();
        int scope = profiler.begin(AvelProfileKind.EXTERNAL, name);
        try {
            work.run();
        } finally {
            profiler.end(scope);
        }
    }

    private static AvelProfiler profiler() {
        return AvelRuntimeManager.get().profiler();
    }
}
