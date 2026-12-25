package dev.elifian.avel.common.profiler;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.profiler.record.AvelProfileFormat;
import dev.elifian.avel.common.profiler.record.AvelProfileReport;
import dev.elifian.avel.common.profiler.record.AvelRecording;
import dev.elifian.avel.common.profiler.record.AvelTraceExport;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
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

public final class AvelProfiler {
    public static final int NO_SCOPE = -1;
    private static final long STALE_REPORT_NANOS = 2_000_000_000L;
    private static final DateTimeFormatter FILE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH.mm.ss", Locale.ROOT);
    private static final String NO_PACK = "none";

    private final BooleanSupplier isOverlayEnabled;
    private final LongSupplier pacedFrameNanos;
    private final Supplier<String> packName;
    private final Supplier<Path> profilesDirectory;
    private AvelProfileSession session;
    private String sessionPack;
    private AvelRecording recording;
    private AvelProfileReport overlayReport;
    private long lastFrameEndNanos;

    public AvelProfiler(BooleanSupplier isOverlayEnabled, LongSupplier pacedFrameNanos, Supplier<String> packName, Supplier<Path> profilesDirectory) {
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
        Path file = this.profilesDirectory.get().resolve(LocalDateTime.now().format(FILE_TIME) + AvelProfileFormat.EXTENSION);
        this.recording = new AvelRecording(file, metadata());
        if (this.session != null) this.session.setRecording(this.recording);
        Avel.LOGGER.info("Avel profiler recording frame lags to {}", file);
        return file;
    }

    public boolean isProfiling() {
        return this.session != null;
    }

    public int begin(AvelProfileKind kind, String name) {
        AvelProfileSession current = this.session;
        if (current == null) return NO_SCOPE;
        int scope = current.scope(kind, name);
        current.begin(scope);
        return scope;
    }

    public int beginCpu(AvelCpuWork work) {
        AvelProfileSession current = this.session;
        if (current == null) return NO_SCOPE;
        int scope = current.cpuWorkScope(work);
        current.begin(scope);
        return scope;
    }

    public void end(int scope) {
        AvelProfileSession current = this.session;
        if (current != null && scope != NO_SCOPE) current.end(scope);
    }

    public void countDraw() {
        AvelProfileSession current = this.session;
        if (current != null) current.countDraw();
    }

    /**
     * Opens a client frame at the start of {@code Minecraft.runTick}. The session starts, stops and restarts only here,
     * between frames: a pack switch restarts it, since scope names are the running pack's passes.
     */
    public void beginClientFrame() {
        if (this.session != null && this.session.isFrameOpen()) finishFrame(this.session);
        boolean shouldProfile = this.recording != null || this.isOverlayEnabled.getAsBoolean();
        String pack = shouldProfile ? packLabel() : null;
        if (this.session != null && !this.sessionPack.equals(pack)) stopSession();
        if (!shouldProfile) return;
        if (this.session == null) startSession(pack);
        this.session.beginFrame();
    }

    /** 26.3 also renders frames outside {@code runTick} while it waits for the integrated server; they open here. */
    public void beginRender() {
        AvelProfileSession current = this.session;
        if (current == null) return;
        if (!current.isFrameOpen()) current.beginFrame();
        current.beginStage(AvelFrameStage.RENDER);
    }

    public void endRender() {
        AvelProfileSession current = this.session;
        if (current != null) current.beginStage(AvelFrameStage.PRESENT);
    }

    /** Closes the client frame after the buffer swap, so the frame limiter's wait falls between frames. */
    public void endClientFrame() {
        AvelProfileSession current = this.session;
        if (current != null && current.isFrameOpen()) finishFrame(current);
    }

    public void beforeWorldPhase(AvelWorldPhase phase) {
        AvelProfileSession current = this.session;
        if (current == null) return;
        if (phase == AvelWorldPhase.FRAME_BEGIN) current.beginStage(AvelFrameStage.WORLD);
        else current.endPhaseSpan();
        current.beginScheduler();
    }

    public void afterWorldPhase(AvelWorldPhase phase, boolean isPackFrame) {
        AvelProfileSession current = this.session;
        if (current == null) return;
        current.endScheduler();
        AvelWorldPhase drawn = drawnPhase(phase, isPackFrame);
        if (phase == AvelWorldPhase.FRAME_END) current.beginStage(AvelFrameStage.RENDER);
        else if (drawn != null) current.beginPhaseSpan(drawn);
    }

    public void continuePhaseAs(AvelCpuWork work) {
        AvelProfileSession current = this.session;
        if (current == null) return;
        current.endPhaseSpan();
        current.beginWorkSpan(work);
    }

    public AvelProfileReport overlayReport() {
        boolean isReportStale = ChaosClock.nanos() - this.lastFrameEndNanos > STALE_REPORT_NANOS;
        return this.session == null || isReportStale ? null : this.overlayReport;
    }

    private void stopRecordingToFile() {
        AvelRecording stopped = this.recording;
        this.recording = null;
        if (this.session != null) this.session.setRecording(null);
        stopped.close(this.session == null ? null : this.session.scopes(), () -> exportTrace(stopped));
    }

    private static void exportTrace(AvelRecording stopped) {
        try {
            Path trace = AvelTraceExport.export(stopped.file());
            Avel.LOGGER.info("Avel profile saved: {} ({} lags), Perfetto trace {} (open in ui.perfetto.dev)", stopped.file(), stopped.lagCount(), trace);
        } catch (IOException exception) {
            Avel.LOGGER.error("Cannot export Avel profile {}", stopped.file(), exception);
        }
    }

    /** A session started for another pack marks it in the running recording, so later frames name it. */
    private void startSession(String pack) {
        this.session = new AvelProfileSession(ChaosGpu.executor(), ChaosClock.nanos());
        this.sessionPack = pack;
        this.session.setRecording(this.recording);
        if (this.recording != null) this.recording.markPack(pack);
        Avel.LOGGER.info("Avel profiler started for pack {} ({})", pack, this.session.hasGpuTimer() ? "GPU timer on" : "GPU timer unsupported, CPU only");
    }

    private void stopSession() {
        if (this.recording != null) this.recording.discontinue(this.session.scopes());
        this.session.close();
        this.session = null;
        this.overlayReport = null;
    }

    /**
     * The phase whose geometry draws from the entry of {@code entered} until the next phase starts, or null where only
     * Avel's own work or nothing runs. Without a pack frame vanilla draws both hand layers in one go after the world.
     */
    private static AvelWorldPhase drawnPhase(AvelWorldPhase entered, boolean isPackFrame) {
        return switch (entered) {
            case FRAME_BEGIN, DEFERRED, FRAME_END -> null;
            case COMPOSITE, FINAL -> !isPackFrame && entered == VANILLA_HAND_ENTRY ? AvelWorldPhase.HAND : null;
            case HAND, HAND_TRANSLUCENT -> isPackFrame ? entered : null;
            default -> entered;
        };
    }

    private String packLabel() {
        String pack = this.packName.get();
        return pack == null ? NO_PACK : pack;
    }

    private void finishFrame(AvelProfileSession current) {
        long nowNanos = ChaosClock.nanos();
        current.endFrame(nowNanos, this.pacedFrameNanos.getAsLong());
        this.lastFrameEndNanos = nowNanos;
        AvelProfileReport overlay = current.finishOverlayWindow(nowNanos);
        if (overlay != null) this.overlayReport = overlay;
    }

    private Map<String, String> metadata() {
        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put("minecraft", SharedConstants.getCurrentVersion().getName());
        metadata.put(AvelProfileFormat.PACK_KEY, packLabel());
        metadata.put("gpu", ChaosGpu.executor().renderer());
        metadata.put("driver", ChaosGpu.executor().version());
        metadata.put("java", System.getProperty("java.vm.name") + " " + System.getProperty("java.version"));
        metadata.put("os", System.getProperty("os.name") + " " + System.getProperty("os.version"));
        metadata.put("cpu threads", Integer.toString(Runtime.getRuntime().availableProcessors()));
        metadata.put("max heap MiB", Long.toString(Runtime.getRuntime().maxMemory() >> 20));
        metadata.put("started", LocalDateTime.now().toString());
        return metadata;
    }

    /** The phase whose entry is followed by vanilla's hand rendering: GameRenderer draws hands after the world on 1.20.1 and 1.21.1, after the outline pass on 26.3. */
//#if MC >= 26.3
    //$$ private static final AvelWorldPhase VANILLA_HAND_ENTRY = AvelWorldPhase.FINAL;
//#else
    private static final AvelWorldPhase VANILLA_HAND_ENTRY = AvelWorldPhase.COMPOSITE;
//#endif
}
