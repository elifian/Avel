package dev.elifian.avel.common.runtime;

import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;

public final class AvelForeignRenderScopes {
    private static final String FLUSH_SCOPE = "Batched buffer flush (entities, block entities)";
    private static int stageScope = AvelProfiler.NO_SCOPE;

    private AvelForeignRenderScopes() {
    }

    /** {@code stage} is the loader's fixed stage name, so the call allocates nothing. */
    public static void beginStage(String stage) {
        endStage();
        stageScope = profiler().begin(AvelProfileKind.EXTERNAL, stage);
    }

    public static void endStage() {
        profiler().end(stageScope);
        stageScope = AvelProfiler.NO_SCOPE;
    }

    /** For hot call sites that cannot afford a capturing lambda per call; pair with {@link #end}. */
    public static int beginFlush() {
        return profiler().begin(AvelProfileKind.EXTERNAL, FLUSH_SCOPE);
    }

    public static void end(int scope) {
        profiler().end(scope);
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
