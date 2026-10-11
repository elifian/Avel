package dev.elifian.chaoslumen.common.profiler;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCommandCounter;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTimer;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import java.util.Arrays;
import java.util.Locale;

final class LumenProfileSession {
    private static final int SCOPE_CAPACITY = 256;
    private static final int GPU_MARKERS_PER_FRAME = 384;
    private static final long OVERLAY_WINDOW_NANOS = 1_000_000_000L;
    private static final String TIMER_LABEL = "chaoslumen profiler";
    private static final String FRAME_SCOPE = "world frame";

    private final ChaosGpuExecutor executor;
    private final ChaosGpuTimer timer;
    private final ChaosGpuCommandCounter counter = new ChaosGpuCommandCounter();
    private final LumenProfileScopes scopes = new LumenProfileScopes(SCOPE_CAPACITY);
    private final LumenProfileFrame frame = new LumenProfileFrame(SCOPE_CAPACITY, this.counter);
    private final long[] gpuFrameNanos = new long[SCOPE_CAPACITY];
    private final LumenProfileWindow overlayWindow;
    private final LumenProfileWindow logWindow;
    private final int frameScope;
    private final int[] cpuWorkScopes = new int[LumenCpuWork.values().length];
    private final int[] phaseScopes = new int[LumenWorldPhase.values().length];
    private final int[] openScopes = new int[SCOPE_CAPACITY];
    private final int schedulerScope;
    private int openScopeCount;
    private boolean isFrameOpen;
    private boolean isTimingGpu;
    private int openSpanScope = LumenProfiler.NO_SCOPE;
    private LumenSpikeDetector spikeDetector;

    LumenProfileSession(ChaosGpuExecutor executor, long logIntervalNanos, long nowNanos) {
        this.executor = executor;
        this.timer = executor.supports(ChaosGpuFeature.TIMER_QUERY)
                ? executor.createTimer(TIMER_LABEL, SCOPE_CAPACITY, GPU_MARKERS_PER_FRAME)
                : null;
        this.overlayWindow = new LumenProfileWindow(OVERLAY_WINDOW_NANOS, SCOPE_CAPACITY, nowNanos);
        this.logWindow = logIntervalNanos > 0 ? new LumenProfileWindow(logIntervalNanos, SCOPE_CAPACITY, nowNanos)
                : null;
        this.frameScope = this.scopes.id(LumenProfileKind.FRAME, FRAME_SCOPE);
        for (LumenCpuWork work : LumenCpuWork.values()) {
            this.cpuWorkScopes[work.ordinal()] = this.scopes.id(LumenProfileKind.CPU, work.scopeName());
        }
        this.schedulerScope = cpuWorkScope(LumenCpuWork.FRAME_SCHEDULER);
        for (LumenWorldPhase phase : LumenWorldPhase.values()) {
            this.phaseScopes[phase.ordinal()] = this.scopes.id(LumenProfileKind.PHASE,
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

    int scope(LumenProfileKind kind, String name) {
        return this.scopes.id(kind, name);
    }

    int cpuWorkScope(LumenCpuWork work) {
        return this.cpuWorkScopes[work.ordinal()];
    }

    void begin(int scope) {
        if (scope == LumenProfiler.NO_SCOPE) {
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
            int parent = this.openScopeCount == 0 ? LumenProfiler.NO_SCOPE : this.openScopes[this.openScopeCount - 1];
            this.scopes.observeParent(scope, parent);
            if (this.openScopeCount < this.openScopes.length) {
                this.openScopes[this.openScopeCount++] = scope;
            }
        }
    }

    void end(int scope) {
        if (scope == LumenProfiler.NO_SCOPE) {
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

    void setSpikeLogging(boolean isEnabled) {
        if (isEnabled && this.spikeDetector == null) {
            this.spikeDetector = new LumenSpikeDetector();
        } else if (!isEnabled) {
            this.spikeDetector = null;
        }
    }

    void beginFrame() {
        collectFinishedGpuFrames();
        this.isTimingGpu = this.timer != null && this.timer.beginFrame();
        this.isFrameOpen = true;
        begin(this.frameScope);
    }

    void beginPhaseSpan(LumenWorldPhase phase) {
        beginSpan(this.phaseScopes[phase.ordinal()]);
    }

    void beginWorkSpan(LumenCpuWork work) {
        beginSpan(cpuWorkScope(work));
    }

    void endPhaseSpan() {
        end(this.openSpanScope);
        this.openSpanScope = LumenProfiler.NO_SCOPE;
    }

    void endFrame(long frameEndNanos, long pacedFrameNanos) {
        endPhaseSpan();
        end(this.frameScope);
        if (this.isTimingGpu) {
            this.timer.endFrame();
            this.isTimingGpu = false;
        }
        this.isFrameOpen = false;
        this.openScopeCount = 0;
        int scopeCount = this.scopes.count();
        if (this.spikeDetector != null) {
            this.spikeDetector.inspect(this.frame, this.scopes, this.frameScope, frameEndNanos, pacedFrameNanos);
        }
        this.overlayWindow.addCpuFrame(this.frame, scopeCount);
        if (this.logWindow != null) {
            this.logWindow.addCpuFrame(this.frame, scopeCount);
        }
        this.frame.clear(scopeCount);
    }

    LumenProfileReport finishOverlayWindow(long nowNanos) {
        return this.overlayWindow.finishIfDue(nowNanos, this.scopes, hasGpuTimer());
    }

    LumenProfileReport finishLogWindow(long nowNanos) {
        return this.logWindow == null ? null : this.logWindow.finishIfDue(nowNanos, this.scopes, hasGpuTimer());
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
            if (this.logWindow != null) {
                this.logWindow.addGpuFrame(this.gpuFrameNanos, scopeCount);
            }
            Arrays.fill(this.gpuFrameNanos, 0, scopeCount, 0L);
        }
    }
}
