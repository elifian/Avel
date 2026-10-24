package dev.elifian.avel.common.profiler.overlay;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuFeature;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTimer;

final class AvelFrameRateMeter {
    private static final long WINDOW_NANOS = 500_000_000L;
    private static final long PAUSE_NANOS = 1_000_000_000L;
    private static final double NANOS_PER_SECOND = 1.0e9;
    private static final double NANOS_PER_MILLI = 1.0e6;
    private static final String TIMER_LABEL = "Avel frame time";
    private static final int FRAME_SCOPE = 0;
    private static final int TIMER_SCOPES = 1;
    private static final int TIMER_MARKERS = 2;

    private final long[] gpuNanos = new long[TIMER_SCOPES];
    private ChaosGpuTimer timer;
    private boolean isTimingGpu;
    private long frameStartNanos;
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
        this.frameStartNanos = System.nanoTime();
        if (!measuresGpu) {
            closeTimer();
            return;
        }
        if (this.timer == null) this.timer = createTimer(ChaosGpu.executor());
        this.isTimingGpu = this.timer != null && this.timer.beginFrame();
        if (this.isTimingGpu) this.timer.begin(FRAME_SCOPE);
    }

    void endFrame() {
        long nowNanos = System.nanoTime();
        if (this.isTimingGpu) {
            this.timer.end(FRAME_SCOPE);
            this.timer.endFrame();
            this.isTimingGpu = false;
        }
        long elapsed = nowNanos - this.lastFrameEndNanos;
        this.lastFrameEndNanos = nowNanos;
        if (elapsed > PAUSE_NANOS) {
            resetWindow();
            return;
        }
        this.windowNanos += elapsed;
        this.windowCpuNanos += nowNanos - this.frameStartNanos;
        this.windowFrames++;
        if (this.timer != null) {
            while (this.timer.collect(this.gpuNanos)) this.windowGpuFrames++;
        }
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
        this.gpuMillis = this.windowGpuFrames > 0 ? this.gpuNanos[FRAME_SCOPE] / NANOS_PER_MILLI / this.windowGpuFrames : Double.NaN;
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

    private void closeTimer() {
        if (this.timer == null) return;
        this.timer.close();
        this.timer = null;
        this.isTimingGpu = false;
        this.gpuMillis = Double.NaN;
    }

    private static ChaosGpuTimer createTimer(ChaosGpuExecutor executor) {
        return executor.supports(ChaosGpuFeature.TIMER_QUERY) ? executor.createTimer(TIMER_LABEL, TIMER_SCOPES, TIMER_MARKERS) : null;
    }
}
