package dev.elifian.chaoslumen.common.profiler;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.profiler.record.LumenProfileFormat;
import dev.elifian.chaoslumen.common.profiler.record.LumenProfileReport;
import dev.elifian.chaoslumen.common.profiler.record.LumenRecording;
import dev.elifian.chaoslumen.common.profiler.record.LumenTraceExport;
import dev.elifian.chaoslumen.common.world.LumenWorldPhase;
import java.io.IOException;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import org.lwjgl.opengl.GL11;

public final class LumenProfiler {
    public static final int NO_SCOPE = -1;
    private static final long STALE_REPORT_NANOS = 2_000_000_000L;
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss", Locale.ROOT);

    private final BooleanSupplier isOverlayEnabled;
    private final LongSupplier pacedFrameNanos;
    private final Supplier<String> packName;
    private final Supplier<Path> profilesDirectory;
    private LumenProfileSession session;
    private LumenRecording recording;
    private LumenProfileReport overlayReport;
    private long lastFrameEndNanos;

    public LumenProfiler(BooleanSupplier isOverlayEnabled, LongSupplier pacedFrameNanos, Supplier<String> packName,
            Supplier<Path> profilesDirectory) {
        this.isOverlayEnabled = isOverlayEnabled;
        this.pacedFrameNanos = pacedFrameNanos;
        this.packName = packName;
        this.profilesDirectory = profilesDirectory;
    }

    public boolean isRecordingToFile() {
        return this.recording != null;
    }

    public Path toggleRecordingToFile() {
        if (this.recording != null) {
            Path file = this.recording.file();
            stopRecordingToFile();
            return file;
        }
        Path file = this.profilesDirectory.get()
                .resolve(LocalDateTime.now().format(FILE_TIME) + LumenProfileFormat.EXTENSION);
        this.recording = new LumenRecording(file, metadata());
        if (this.session != null) {
            this.session.setRecording(this.recording);
        }
        ChaosLumen.LOGGER.info("ChaosLumen profiler recording frame lags to {}", file);
        return file;
    }

    public boolean isProfiling() {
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

    public LumenProfileReport overlayReport() {
        boolean isReportStale = System.nanoTime() - this.lastFrameEndNanos > STALE_REPORT_NANOS;
        return this.session == null || isReportStale ? null : this.overlayReport;
    }

    public void restart() {
        if (this.session != null) {
            if (this.recording != null) {
                this.recording.discontinue(this.session.scopes());
            }
            this.session.close();
            this.session = null;
        }
        this.overlayReport = null;
    }

    private void stopRecordingToFile() {
        LumenRecording stopped = this.recording;
        this.recording = null;
        if (this.session != null) {
            this.session.setRecording(null);
        }
        stopped.close(this.session == null ? null : this.session.scopes(), () -> exportTrace(stopped));
    }

    private static void exportTrace(LumenRecording stopped) {
        try {
            Path trace = LumenTraceExport.export(stopped.file());
            ChaosLumen.LOGGER.info("ChaosLumen profile saved: {} ({} lags), Perfetto trace {} (open in "
                    + "ui.perfetto.dev)",
                    stopped.file(), stopped.lagCount(), trace);
        } catch (IOException exception) {
            ChaosLumen.LOGGER.error("Cannot export ChaosLumen profile {}", stopped.file(), exception);
        }
    }

    private void startFrame() {
        if (this.session != null && this.session.isFrameOpen()) {
            finishFrame(this.session);
        }
        boolean shouldProfile = this.recording != null || this.isOverlayEnabled.getAsBoolean();
        if (shouldProfile && this.session == null) {
            this.session = new LumenProfileSession(ChaosGpu.executor(), System.nanoTime());
            this.session.setRecording(this.recording);
            ChaosLumen.LOGGER.info("ChaosLumen profiler started ({})",
                    this.session.hasGpuTimer() ? "GPU timer on" : "GPU timer unsupported, CPU only");
        } else if (!shouldProfile && this.session != null) {
            restart();
        }
        if (this.session != null) {
            this.session.beginFrame();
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
    }

    private Map<String, String> metadata() {
        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("minecraft", SharedConstants.getCurrentVersion().getName());
        String pack = this.packName.get();
        metadata.put("pack", pack == null ? "none" : pack);
        metadata.put("gpu", String.valueOf(GL11.glGetString(GL11.GL_RENDERER)));
        metadata.put("driver", String.valueOf(GL11.glGetString(GL11.GL_VERSION)));
        metadata.put("java", System.getProperty("java.vm.name") + " " + System.getProperty("java.version"));
        metadata.put("os", System.getProperty("os.name") + " " + System.getProperty("os.version"));
        metadata.put("cpu threads", Integer.toString(Runtime.getRuntime().availableProcessors()));
        metadata.put("max heap MiB", Long.toString(Runtime.getRuntime().maxMemory() >> 20));
        metadata.put("started", LocalDateTime.now().toString());
        return metadata;
    }
}
