package dev.elifian.avel.common.profiler;

import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.profiler.record.AvelProfileFormat;
import dev.elifian.avel.common.profiler.record.AvelProfileReport;
import dev.elifian.avel.common.profiler.record.AvelRecording;
import dev.elifian.avel.common.profiler.record.AvelTraceExport;
import dev.elifian.avel.common.world.AvelWorldPhase;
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

public final class AvelProfiler {
    public static final int NO_SCOPE = -1;
    private static final long STALE_REPORT_NANOS = 2_000_000_000L;
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss", Locale.ROOT);

    private final BooleanSupplier isOverlayEnabled;
    private final LongSupplier pacedFrameNanos;
    private final Supplier<String> packName;
    private final Supplier<Path> profilesDirectory;
    private AvelProfileSession session;
    private AvelRecording recording;
    private AvelProfileReport overlayReport;
    private long lastFrameEndNanos;

    public AvelProfiler(BooleanSupplier isOverlayEnabled, LongSupplier pacedFrameNanos, Supplier<String> packName,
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
                .resolve(LocalDateTime.now().format(FILE_TIME) + AvelProfileFormat.EXTENSION);
        this.recording = new AvelRecording(file, metadata());
        if (this.session != null) {
            this.session.setRecording(this.recording);
        }
        Avel.LOGGER.info("Avel profiler recording frame lags to {}", file);
        return file;
    }

    public boolean isProfiling() {
        return this.session != null;
    }

    public int begin(AvelProfileKind kind, String name) {
        AvelProfileSession current = this.session;
        if (current == null) {
            return NO_SCOPE;
        }
        int scope = current.scope(kind, name);
        current.begin(scope);
        return scope;
    }

    public int beginCpu(AvelCpuWork work) {
        AvelProfileSession current = this.session;
        if (current == null) {
            return NO_SCOPE;
        }
        int scope = current.cpuWorkScope(work);
        current.begin(scope);
        return scope;
    }

    public void end(int scope) {
        AvelProfileSession current = this.session;
        if (current != null && scope != NO_SCOPE) {
            current.end(scope);
        }
    }

    public void countDraw() {
        AvelProfileSession current = this.session;
        if (current != null) {
            current.countDraw();
        }
    }

    public void beforeWorldPhase(AvelWorldPhase phase) {
        if (phase == AvelWorldPhase.FRAME_BEGIN) {
            startFrame();
        }
        AvelProfileSession current = this.session;
        if (current == null) {
            return;
        }
        current.endPhaseSpan();
        current.begin(current.cpuWorkScope(AvelCpuWork.FRAME_SCHEDULER));
    }

    public void afterWorldPhase(AvelWorldPhase phase, boolean isGbuffersPhase) {
        AvelProfileSession current = this.session;
        if (current == null) {
            return;
        }
        current.end(current.cpuWorkScope(AvelCpuWork.FRAME_SCHEDULER));
        if (phase == AvelWorldPhase.FRAME_END) {
            finishFrame(current);
        } else if (isGbuffersPhase) {
            current.beginPhaseSpan(phase);
        }
    }

    public void continuePhaseAs(AvelCpuWork work) {
        AvelProfileSession current = this.session;
        if (current == null) {
            return;
        }
        current.endPhaseSpan();
        current.beginWorkSpan(work);
    }

    public AvelProfileReport overlayReport() {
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
        AvelRecording stopped = this.recording;
        this.recording = null;
        if (this.session != null) {
            this.session.setRecording(null);
        }
        stopped.close(this.session == null ? null : this.session.scopes(), () -> exportTrace(stopped));
    }

    private static void exportTrace(AvelRecording stopped) {
        try {
            Path trace = AvelTraceExport.export(stopped.file());
            Avel.LOGGER.info("Avel profile saved: {} ({} lags), Perfetto trace {} (open in "
                    + "ui.perfetto.dev)",
                    stopped.file(), stopped.lagCount(), trace);
        } catch (IOException exception) {
            Avel.LOGGER.error("Cannot export Avel profile {}", stopped.file(), exception);
        }
    }

    private void startFrame() {
        if (this.session != null && this.session.isFrameOpen()) {
            finishFrame(this.session);
        }
        boolean shouldProfile = this.recording != null || this.isOverlayEnabled.getAsBoolean();
        if (shouldProfile && this.session == null) {
            this.session = new AvelProfileSession(ChaosGpu.executor(), System.nanoTime());
            this.session.setRecording(this.recording);
            Avel.LOGGER.info("Avel profiler started ({})",
                    this.session.hasGpuTimer() ? "GPU timer on" : "GPU timer unsupported, CPU only");
        } else if (!shouldProfile && this.session != null) {
            restart();
        }
        if (this.session != null) {
            this.session.beginFrame();
        }
    }

    private void finishFrame(AvelProfileSession current) {
        long nowNanos = System.nanoTime();
        current.endFrame(nowNanos, this.pacedFrameNanos.getAsLong());
        this.lastFrameEndNanos = nowNanos;
        AvelProfileReport overlay = current.finishOverlayWindow(nowNanos);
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
