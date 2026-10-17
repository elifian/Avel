package dev.elifian.avel.common.profiler;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCommandCounter;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTimer;
import dev.elifian.avel.common.profiler.overlay.AvelProfileWindow;
import dev.elifian.avel.common.profiler.record.AvelProfileReport;
import dev.elifian.avel.common.profiler.record.AvelRecording;
import dev.elifian.avel.common.world.AvelWorldPhase;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import java.util.Arrays;
import java.util.Locale;

final class AvelProfileSession {
    private static final int SCOPE_CAPACITY = 256;
    private static final int GPU_MARKERS_PER_FRAME = 384;
    private static final long OVERLAY_WINDOW_NANOS = 1_000_000_000L;
    private static final String TIMER_LABEL = "avel profiler";
    private static final String FRAME_SCOPE = "world frame";
    private static final long NOT_RECORDED = -1L;

    private final ChaosGpuExecutor executor;
    private final ChaosGpuTimer timer;
    private final ChaosGpuCommandCounter counter = new ChaosGpuCommandCounter();
    private final AvelProfileScopes scopes = new AvelProfileScopes(SCOPE_CAPACITY);
    private final AvelProfileFrame frame = new AvelProfileFrame(SCOPE_CAPACITY, this.counter);
    private final long[] gpuFrameNanos = new long[SCOPE_CAPACITY];
    private final AvelProfileWindow overlayWindow;
    private final LongArrayFIFOQueue gpuTimedFrames = new LongArrayFIFOQueue();
    private final int frameScope;
    private final int[] cpuWorkScopes = new int[AvelCpuWork.values().length];
    private final int[] phaseScopes = new int[AvelWorldPhase.values().length];
    private final int[] openScopes = new int[SCOPE_CAPACITY];
    private final int schedulerScope;
    private int openScopeCount;
    private boolean isFrameOpen;
    private boolean isSchedulerOpen;
    private boolean isTimingGpu;
    private int openSpanScope = AvelProfiler.NO_SCOPE;
    private AvelRecording recording;

    AvelProfileSession(ChaosGpuExecutor executor, long nowNanos) {
        this.executor = executor;
        this.timer = executor.supports(ChaosGpuFeature.TIMER_QUERY)
                ? executor.createTimer(TIMER_LABEL, SCOPE_CAPACITY, GPU_MARKERS_PER_FRAME)
                : null;
        this.overlayWindow = new AvelProfileWindow(OVERLAY_WINDOW_NANOS, SCOPE_CAPACITY, nowNanos);
        this.frameScope = this.scopes.id(AvelProfileKind.FRAME, FRAME_SCOPE);
        for (AvelCpuWork work : AvelCpuWork.values()) {
            this.cpuWorkScopes[work.ordinal()] = this.scopes.id(AvelProfileKind.CPU, work.scopeName());
        }
        this.schedulerScope = cpuWorkScope(AvelCpuWork.FRAME_SCHEDULER);
        for (AvelWorldPhase phase : AvelWorldPhase.values()) {
            this.phaseScopes[phase.ordinal()] = this.scopes.id(AvelProfileKind.PHASE,
                    phase.name().toLowerCase(Locale.ROOT));
        }
        executor.countCommands(this.counter);
    }

    boolean hasGpuTimer() {
        return this.timer != null;
    }

    boolean isFrameOpen() {
        return this.isFrameOpen;
    }

    int scope(AvelProfileKind kind, String name) {
        return this.scopes.id(kind, name);
    }

    int cpuWorkScope(AvelCpuWork work) {
        return this.cpuWorkScopes[work.ordinal()];
    }

    void begin(int scope) {
        if (scope == AvelProfiler.NO_SCOPE) {
            return;
        }
        if (scope == this.schedulerScope) {
            this.isSchedulerOpen = true;
        }
        this.frame.begin(scope);
        if (this.isTimingGpu && this.scopes.isGpuTimed(scope)) {
            this.timer.begin(scope);
        }
        if (isGroupingScope(scope)) {
            int parent = this.openScopeCount == 0 ? AvelProfiler.NO_SCOPE : this.openScopes[this.openScopeCount - 1];
            this.scopes.observeParent(scope, parent);
            if (this.openScopeCount < this.openScopes.length) {
                this.openScopes[this.openScopeCount++] = scope;
            }
        }
    }

    void end(int scope) {
        if (scope == AvelProfiler.NO_SCOPE) {
            return;
        }
        if (this.isTimingGpu && this.scopes.isGpuTimed(scope)) {
            this.timer.end(scope);
        }
        this.frame.end(scope);
        if (scope == this.schedulerScope) {
            this.isSchedulerOpen = false;
        } else if (isGroupingScope(scope)) {
            closeOpenScope(scope);
            if (this.isSchedulerOpen && this.openScopeCount == 0) {
                this.frame.excludeLastEnded(this.schedulerScope);
            }
        }
    }

    private boolean isGroupingScope(int scope) {
        return scope != this.frameScope && scope != this.schedulerScope;
    }

    private void closeOpenScope(int scope) {
        for (int depth = this.openScopeCount - 1; depth >= 0; depth--) {
            if (this.openScopes[depth] == scope) {
                this.openScopeCount = depth;
                return;
            }
        }
    }

    void countDraw() {
        this.counter.countDraw();
    }

    AvelProfileScopes scopes() {
        return this.scopes;
    }

    void setRecording(AvelRecording recording) {
        this.recording = recording;
    }

    void beginFrame() {
        collectFinishedGpuFrames();
        this.isTimingGpu = this.timer != null && this.timer.beginFrame();
        this.isFrameOpen = true;
        begin(this.frameScope);
    }

    void beginPhaseSpan(AvelWorldPhase phase) {
        beginSpan(this.phaseScopes[phase.ordinal()]);
    }

    void beginWorkSpan(AvelCpuWork work) {
        beginSpan(cpuWorkScope(work));
    }

    void endPhaseSpan() {
        end(this.openSpanScope);
        this.openSpanScope = AvelProfiler.NO_SCOPE;
    }

    void endFrame(long frameEndNanos, long pacedFrameNanos) {
        endPhaseSpan();
        end(this.frameScope);
        boolean wasTimingGpu = this.isTimingGpu;
        if (wasTimingGpu) {
            this.timer.endFrame();
            this.isTimingGpu = false;
        }
        this.isFrameOpen = false;
        this.isSchedulerOpen = false;
        this.openScopeCount = 0;
        int scopeCount = this.scopes.count();
        long recordedIndex = this.recording == null ? NOT_RECORDED
                : this.recording.addFrame(this.frame, scopeCount, frameEndNanos, pacedFrameNanos, this.scopes);
        if (wasTimingGpu) {
            this.gpuTimedFrames.enqueue(recordedIndex);
        }
        this.overlayWindow.addCpuFrame(this.frame, scopeCount);
        this.frame.clear(scopeCount);
    }

    AvelProfileReport finishOverlayWindow(long nowNanos) {
        return this.overlayWindow.finishIfDue(nowNanos, this.scopes, hasGpuTimer());
    }

    void close() {
        this.executor.countCommands(null);
        if (this.timer != null) {
            this.timer.close();
        }
    }

    private void beginSpan(int scope) {
        this.openSpanScope = scope;
        begin(scope);
    }

    private void collectFinishedGpuFrames() {
        if (this.timer == null) {
            return;
        }
        int scopeCount = this.scopes.count();
        while (this.timer.collect(this.gpuFrameNanos)) {
            this.overlayWindow.addGpuFrame(this.gpuFrameNanos, scopeCount);
            long recordedIndex = this.gpuTimedFrames.isEmpty() ? NOT_RECORDED : this.gpuTimedFrames.dequeueLong();
            if (this.recording != null) {
                this.recording.attachGpu(recordedIndex, this.gpuFrameNanos);
            }
            Arrays.fill(this.gpuFrameNanos, 0, scopeCount, 0L);
        }
    }
}
