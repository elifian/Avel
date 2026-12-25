package dev.elifian.avel.common.profiler;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.profiler.record.AvelProfileReport;
import dev.elifian.avel.common.profiler.record.AvelRecording;
import dev.elifian.chaoslib.common.engine.gpu.ChaosFrameTimer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuCommandCounter;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import java.util.Arrays;
import java.util.Locale;

final class AvelProfileSession {
    private static final int SCOPE_CAPACITY = 256;
    private static final int GPU_MARKERS_PER_FRAME = 384;
    private static final long OVERLAY_WINDOW_NANOS = 1_000_000_000L;
    private static final int OVERLAY_GPU_SAMPLE_INTERVAL = 7;
    private static final String TIMER_LABEL = "avel profiler";
    private static final String FRAME_SCOPE = "frame";
    private static final long NOT_RECORDED = -1L;

    private final ChaosGpuExecutor executor;
    private final ChaosFrameTimer timer;
    private final ChaosGpuCommandCounter counter = new ChaosGpuCommandCounter();
    private final AvelProfileScopes scopes = new AvelProfileScopes(SCOPE_CAPACITY);
    private final AvelProfileFrame frame = new AvelProfileFrame(SCOPE_CAPACITY, this.counter);
    private final long[] gpuFrameNanos = new long[SCOPE_CAPACITY];
    private final AvelProfileWindow overlayWindow;
    private final LongArrayFIFOQueue gpuTimedFrames = new LongArrayFIFOQueue();
    private final int frameScope;
    private final int[] stageScopes = new int[AvelFrameStage.values().length];
    private final int[] cpuWorkScopes = new int[AvelCpuWork.values().length];
    private final int[] phaseScopes = new int[AvelWorldPhase.values().length];
    private final int[] openScopes = new int[SCOPE_CAPACITY];
    private final int schedulerScope;
    private int openScopeCount;
    private int schedulerDepth;
    private boolean isFrameOpen;
    private boolean isSchedulerOpen;
    private int openStageScope = AvelProfiler.NO_SCOPE;
    private int openSpanScope = AvelProfiler.NO_SCOPE;
    private AvelRecording recording;

    AvelProfileSession(ChaosGpuExecutor executor, long nowNanos) {
        this.executor = executor;
        this.timer = new ChaosFrameTimer(executor, TIMER_LABEL, SCOPE_CAPACITY, GPU_MARKERS_PER_FRAME);
        this.overlayWindow = new AvelProfileWindow(OVERLAY_WINDOW_NANOS, SCOPE_CAPACITY, nowNanos);
        this.frameScope = this.scopes.id(AvelProfileKind.FRAME, FRAME_SCOPE);
        for (AvelFrameStage stage : AvelFrameStage.values()) {
            this.stageScopes[stage.ordinal()] = this.scopes.id(AvelProfileKind.STAGE, stage.scopeName());
        }
        for (AvelCpuWork work : AvelCpuWork.values()) {
            this.cpuWorkScopes[work.ordinal()] = this.scopes.id(AvelProfileKind.CPU, work.scopeName());
        }
        this.schedulerScope = cpuWorkScope(AvelCpuWork.FRAME_SCHEDULER);
        for (AvelWorldPhase phase : AvelWorldPhase.values()) {
            this.phaseScopes[phase.ordinal()] = this.scopes.id(AvelProfileKind.PHASE, phase.name().toLowerCase(Locale.ROOT));
        }
        executor.countCommands(this.counter);
    }

    boolean hasGpuTimer() {
        return this.timer.hasGpu();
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
        if (scope == AvelProfiler.NO_SCOPE) return;
        this.frame.begin(scope);
        this.timer.begin(scope, this.scopes.isGpuTimed(scope));
        if (scope == this.frameScope) return;
        int parent = this.openScopeCount == 0 ? AvelProfiler.NO_SCOPE : this.openScopes[this.openScopeCount - 1];
        this.scopes.observeParent(scope, parent);
        if (scope == this.schedulerScope) {
            this.isSchedulerOpen = true;
            this.schedulerDepth = this.openScopeCount;
        } else if (this.openScopeCount < this.openScopes.length) {
            this.openScopes[this.openScopeCount++] = scope;
        }
    }

    /**
     * The scheduler is not a parent of the scopes it runs: they get the scheduler's parent instead, and their time,
     * draws and state changes are taken out of the scheduler's own.
     */
    void end(int scope) {
        if (scope == AvelProfiler.NO_SCOPE) return;
        this.frame.end(scope, this.timer.end(scope, this.scopes.isGpuTimed(scope)));
        if (scope == this.frameScope) return;
        if (scope == this.schedulerScope) {
            this.isSchedulerOpen = false;
            return;
        }
        closeOpenScope(scope);
        if (this.isSchedulerOpen && this.openScopeCount == this.schedulerDepth) this.frame.excludeLastEnded(this.schedulerScope);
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
        this.timer.setGpuSampleInterval(recording == null ? OVERLAY_GPU_SAMPLE_INTERVAL : 1);
    }

    void beginFrame() {
        collectFinishedGpuFrames();
        this.timer.beginFrame();
        this.isFrameOpen = true;
        begin(this.frameScope);
        beginStage(AvelFrameStage.TICK);
    }

    void beginStage(AvelFrameStage stage) {
        endStage();
        this.openStageScope = this.stageScopes[stage.ordinal()];
        begin(this.openStageScope);
    }

    void beginScheduler() {
        begin(this.schedulerScope);
    }

    void endScheduler() {
        end(this.schedulerScope);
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
        endStage();
        end(this.frameScope);
        boolean wasTimingGpu = this.timer.endFrame();
        this.isFrameOpen = false;
        this.isSchedulerOpen = false;
        this.openScopeCount = 0;
        int scopeCount = this.scopes.count();
        long recordedIndex = this.recording == null ? NOT_RECORDED : this.recording.addFrame(this.frame, scopeCount, frameEndNanos, pacedFrameNanos, this.scopes);
        if (wasTimingGpu) this.gpuTimedFrames.enqueue(recordedIndex);
        this.overlayWindow.addCpuFrame(this.frame, scopeCount);
        this.frame.clear(scopeCount);
    }

    AvelProfileReport finishOverlayWindow(long nowNanos) {
        return this.overlayWindow.finishIfDue(nowNanos, this.scopes, this.timer.hasGpu());
    }

    void close() {
        this.executor.countCommands(null);
        this.timer.close();
    }

    private void endStage() {
        endPhaseSpan();
        end(this.openStageScope);
        this.openStageScope = AvelProfiler.NO_SCOPE;
    }

    private void beginSpan(int scope) {
        this.openSpanScope = scope;
        begin(scope);
    }

    private void collectFinishedGpuFrames() {
        int scopeCount = this.scopes.count();
        while (this.timer.collectGpu(this.gpuFrameNanos)) {
            this.overlayWindow.addGpuFrame(this.gpuFrameNanos, scopeCount);
            long recordedIndex = this.gpuTimedFrames.isEmpty() ? NOT_RECORDED : this.gpuTimedFrames.dequeueLong();
            if (this.recording != null) this.recording.attachGpu(recordedIndex, this.gpuFrameNanos);
            Arrays.fill(this.gpuFrameNanos, 0, scopeCount, 0L);
        }
    }
}
