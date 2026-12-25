package dev.elifian.avel.common.gui.profiler;

import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import dev.elifian.chaoslib.common.engine.gpu.ChaosFrameTimer;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;

final class AvelFrameRateMeter {
    private static final long WINDOW_NANOS = 500_000_000L;
    private static final long PAUSE_NANOS = 1_000_000_000L;
    private static final double NANOS_PER_SECOND = 1.0e9;
    private static final double NANOS_PER_MILLI = 1.0e6;
    private static final String TIMER_LABEL = "Avel frame time";
    private static final int FRAME_SCOPE = 0;
    private static final int TIMER_SCOPES = 1;
    private static final int TIMER_MARKERS = 2;
    private static final int GPU_SAMPLE_INTERVAL = 7;

    private final long[] gpuNanos = new long[TIMER_SCOPES];
    private ChaosFrameTimer timer;
    private boolean measuresGpu;
    private long lastFrameEndNanos;
    private long windowNanos;
    private long windowCpuNanos;
    private int windowFrames;
    private int windowGpuFrames;
    private double framesPerSecond;
    private double cpuMillis;
    private double gpuMillis = Double.NaN;
    private int samples;

    void beginFrame(boolean measuresGpu) {
        if (this.timer == null || measuresGpu != this.measuresGpu) replaceTimer(measuresGpu);
        this.timer.beginFrame();
        this.timer.begin(FRAME_SCOPE, true);
    }

    void endFrame() {
        long cpuNanos = this.timer.end(FRAME_SCOPE, true);
        this.timer.endFrame();
        long nowNanos = ChaosClock.nanos();
        long elapsed = nowNanos - this.lastFrameEndNanos;
        this.lastFrameEndNanos = nowNanos;
        if (elapsed > PAUSE_NANOS) {
            resetWindow();
            return;
        }
        this.windowNanos += elapsed;
        this.windowCpuNanos += cpuNanos;
        this.windowFrames++;
        while (this.timer.collectGpu(this.gpuNanos)) this.windowGpuFrames++;
        if (this.windowNanos >= WINDOW_NANOS) publish();
    }

    double framesPerSecond() {
        return this.framesPerSecond;
    }

    double cpuMillis() {
        return this.cpuMillis;
    }

    double gpuMillis() {
        return this.gpuMillis;
    }

    int samples() {
        return this.samples;
    }

    private void publish() {
        this.framesPerSecond = this.windowFrames * NANOS_PER_SECOND / this.windowNanos;
        this.cpuMillis = this.windowCpuNanos / NANOS_PER_MILLI / this.windowFrames;
        if (this.windowGpuFrames > 0) {
            this.gpuMillis = this.gpuNanos[FRAME_SCOPE] / NANOS_PER_MILLI / this.windowGpuFrames;
        }
        this.samples++;
        resetWindow();
    }

    private void resetWindow() {
        this.windowNanos = 0L;
        this.windowCpuNanos = 0L;
        this.windowFrames = 0;
        this.windowGpuFrames = 0;
        this.gpuNanos[FRAME_SCOPE] = 0L;
    }

    private void replaceTimer(boolean measuresGpu) {
        if (this.timer != null) this.timer.close();
        this.timer = measuresGpu ? new ChaosFrameTimer(ChaosGpu.executor(), TIMER_LABEL, TIMER_SCOPES, TIMER_MARKERS) : new ChaosFrameTimer(TIMER_SCOPES);
        this.timer.setGpuSampleInterval(GPU_SAMPLE_INTERVAL);
        this.measuresGpu = measuresGpu;
        this.gpuMillis = Double.NaN;
    }
}
