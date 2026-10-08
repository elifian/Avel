package dev.elifian.chaoslumen.common.profiler;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import java.util.function.BooleanSupplier;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

public final class LumenProfiler {
    static final int NO_SCOPE = -1;
    private static final String LOG_INTERVAL_PROPERTY = "chaoslumen.profile";
    private static final double NANOS_PER_SECOND = 1_000_000_000.0;
    private static final long NO_LOGGING = 0L;
    private static final long STALE_REPORT_NANOS = 2_000_000_000L;
    private static final String LOG_LEGEND = String.join(System.lineSeparator(),
            "ChaosLumen profiler log legend (scope names: readable name [shader pack program or phase id]):",
            "  Summary table columns, averaged per frame: gpu ms = GPU time measured by timer queries ('-' for CPU"
                    + " work), cpu ms = render thread time, runs = times the scope ran, draws = draw calls,"
                    + " states = GL state changes.",
            "  'Frame spike' lines: whole frame time, recent average, time inside world rendering, time outside world"
                    + " rendering (GUI, buffer swap, driver), GC pause; then the slowest scopes by CPU time.");

    private final BooleanSupplier isOverlayEnabled;
    private final BooleanSupplier isSpikeLogEnabled;
    private final IntSupplier configuredLogIntervalSeconds;
    private final LongSupplier pacedFrameNanos;
    private final long commandLineLogIntervalNanos;
    private LumenProfileSession session;
    private long sessionLogIntervalNanos;
    private LumenProfileReport overlayReport;
    private long lastFrameEndNanos;
    private boolean hasLoggedLegend;

    public LumenProfiler(BooleanSupplier isOverlayEnabled, BooleanSupplier isSpikeLogEnabled,
                         IntSupplier configuredLogIntervalSeconds, LongSupplier pacedFrameNanos) {
        this.isOverlayEnabled = isOverlayEnabled;
        this.isSpikeLogEnabled = isSpikeLogEnabled;
        this.configuredLogIntervalSeconds = configuredLogIntervalSeconds;
        this.pacedFrameNanos = pacedFrameNanos;
        this.commandLineLogIntervalNanos = readCommandLineLogIntervalNanos();
    }

    public boolean isRecording() {
        return this.session != null;
    }

    public int begin(LumenProfileKind kind, String name) {
        LumenProfileSession current = this.session;
        if (current == null) {
            return NO_SCOPE;
        }
        int scope = current.scope(kind, name);
        current.begin(scope);
        return scope;
    }

    public int beginCpu(LumenCpuWork work) {
        LumenProfileSession current = this.session;
        if (current == null) {
            return NO_SCOPE;
        }
        int scope = current.cpuWorkScope(work);
        current.begin(scope);
        return scope;
    }

    public void end(int scope) {
        LumenProfileSession current = this.session;
        if (current != null && scope != NO_SCOPE) {
            current.end(scope);
        }
    }

    public void countDraw() {
        LumenProfileSession current = this.session;
        if (current != null) {
            current.countDraw();
        }
    }

    public void beforeWorldPhase(LumenWorldPhase phase) {
        if (phase == LumenWorldPhase.FRAME_BEGIN) {
            startFrame();
        }
        LumenProfileSession current = this.session;
        if (current == null) {
            return;
        }
        current.endPhaseSpan();
        current.begin(current.cpuWorkScope(LumenCpuWork.FRAME_SCHEDULER));
    }

    public void afterWorldPhase(LumenWorldPhase phase, boolean isGbuffersPhase) {
        LumenProfileSession current = this.session;
        if (current == null) {
            return;
        }
        current.end(current.cpuWorkScope(LumenCpuWork.FRAME_SCHEDULER));
        if (phase == LumenWorldPhase.FRAME_END) {
            finishFrame(current);
        } else if (isGbuffersPhase) {
            current.beginPhaseSpan(phase);
        }
    }

    public void continuePhaseAs(LumenCpuWork work) {
        LumenProfileSession current = this.session;
        if (current == null) {
            return;
        }
        current.endPhaseSpan();
        current.beginWorkSpan(work);
    }

    LumenProfileReport overlayReport() {
        boolean isReportStale = System.nanoTime() - this.lastFrameEndNanos > STALE_REPORT_NANOS;
        return this.session == null || isReportStale ? null : this.overlayReport;
    }

    public void restart() {
        if (this.session != null) {
            this.session.close();
            this.session = null;
        }
        this.overlayReport = null;
    }

    private void startFrame() {
        if (this.session != null && this.session.isFrameOpen()) {
            finishFrame(this.session);
        }
        long logIntervalNanos = logIntervalNanos();
        if (this.session != null && logIntervalNanos != this.sessionLogIntervalNanos) {
            restart();
        }
        boolean shouldLogSpikes = this.isSpikeLogEnabled.getAsBoolean();
        boolean shouldRecord = logIntervalNanos > NO_LOGGING || this.isOverlayEnabled.getAsBoolean()
                || shouldLogSpikes;
        if (shouldRecord && this.session == null) {
            startSession(logIntervalNanos);
        } else if (!shouldRecord && this.session != null) {
            restart();
        }
        if (this.session != null) {
            this.session.setSpikeLogging(shouldLogSpikes);
            this.session.beginFrame();
        }
    }

    private void startSession(long logIntervalNanos) {
        this.session = new LumenProfileSession(ChaosGpu.executor(), logIntervalNanos, System.nanoTime());
        this.sessionLogIntervalNanos = logIntervalNanos;
        String gpuTimer = this.session.hasGpuTimer() ? "GPU timer on" : "GPU timer unsupported, CPU only";
        if (logIntervalNanos > NO_LOGGING) {
            ChaosLumen.LOGGER.info("ChaosLumen profiler started ({}), logging a summary every {} s", gpuTimer,
                    logIntervalNanos / NANOS_PER_SECOND);
        } else {
            ChaosLumen.LOGGER.info("ChaosLumen profiler started ({})", gpuTimer);
        }
        if (!this.hasLoggedLegend) {
            this.hasLoggedLegend = true;
            ChaosLumen.LOGGER.info(LOG_LEGEND);
        }
    }

    private void finishFrame(LumenProfileSession current) {
        long nowNanos = System.nanoTime();
        current.endFrame(nowNanos, this.pacedFrameNanos.getAsLong());
        this.lastFrameEndNanos = nowNanos;
        LumenProfileReport overlay = current.finishOverlayWindow(nowNanos);
        if (overlay != null) {
            this.overlayReport = overlay;
        }
        LumenProfileReport summary = current.finishLogWindow(nowNanos);
        if (summary != null) {
            ChaosLumen.LOGGER.info("{}", summary.formatTable());
        }
    }

    private long logIntervalNanos() {
        if (this.commandLineLogIntervalNanos > NO_LOGGING) {
            return this.commandLineLogIntervalNanos;
        }
        return (long) (Math.max(0, this.configuredLogIntervalSeconds.getAsInt()) * NANOS_PER_SECOND);
    }

    private static long readCommandLineLogIntervalNanos() {
        String value = System.getProperty(LOG_INTERVAL_PROPERTY);
        if (value == null || value.isBlank()) {
            return NO_LOGGING;
        }
        try {
            double seconds = Double.parseDouble(value.trim());
            if (seconds > 0) {
                return (long) (seconds * NANOS_PER_SECOND);
            }
        } catch (NumberFormatException ignored) {
        }
        ChaosLumen.LOGGER.warn("Ignoring -D{}={}: expected a positive number of seconds", LOG_INTERVAL_PROPERTY, value);
        return NO_LOGGING;
    }
}
