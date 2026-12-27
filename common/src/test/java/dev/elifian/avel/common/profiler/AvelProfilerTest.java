package dev.elifian.avel.common.profiler;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.AvelWorldPhase;
import dev.elifian.avel.common.profiler.record.AvelProfileFormat;
import dev.elifian.avel.common.profiler.record.AvelProfileReport;
import dev.elifian.avel.common.profiler.record.AvelRecordingStatus.State;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpu;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import java.util.zip.GZIPInputStream;
import net.minecraft.SharedConstants;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AvelProfilerTest {
    private static final List<AvelWorldPhase> VANILLA_PHASES = List.of(AvelWorldPhase.FRAME_BEGIN, AvelWorldPhase.SKY, AvelWorldPhase.TERRAIN_OPAQUE, AvelWorldPhase.ENTITIES, AvelWorldPhase.BLOCK_ENTITIES, AvelWorldPhase.TERRAIN_TRANSLUCENT, AvelWorldPhase.PARTICLES, AvelWorldPhase.CLOUDS, AvelWorldPhase.WEATHER, AvelWorldPhase.COMPOSITE, AvelWorldPhase.FINAL, AvelWorldPhase.FRAME_END);
    private static final String KEY = "avel.profiler.scope.";

    @TempDir
    Path directory;

    @Test
    void frameWithoutPackShowsStagesAndVanillaPhases() throws InterruptedException {
        ChaosGpuExecutor previous = ChaosGpu.executor();
        ChaosGpu.install(timerlessExecutor());
        try {
            AvelProfiler profiler = new AvelProfiler(() -> true, () -> 0L, () -> null, () -> this.directory);
            renderFrameWithoutPack(profiler);
            Thread.sleep(1_050L);
            renderFrameWithoutPack(profiler);
            AvelProfileReport report = profiler.overlayReport();
            assertNotNull(report);
            assertEquals(KEY + "frame", report.frame().label().translationKey());
            Map<String, Integer> depths = new HashMap<>();
            for (AvelProfileReport.Row row : report.rows()) depths.put(row.label().translationKey(), row.depth());
            for (String stage : List.of("tick", "render", "world", "present")) assertTrue(depths.containsKey(KEY + "stage." + stage), stage);
            for (String phase : List.of("sky", "terrain_opaque", "entities", "block_entities", "terrain_translucent", "particles", "clouds", "weather", "hand")) {
                assertEquals(depths.get(KEY + "stage.world") + 1, depths.get(KEY + "phase." + phase), phase);
            }
            for (String empty : List.of("frame_begin", "composite", "final", "frame_end")) assertFalse(depths.containsKey(KEY + "phase." + empty), empty);
        } finally {
            ChaosGpu.install(previous);
        }
    }

    @Test
    void packSwitchDuringRecordingMarksTheTrace() throws IOException, InterruptedException {
        SharedConstants.tryDetectVersion();
        ChaosGpuExecutor previous = ChaosGpu.executor();
        ChaosGpu.install(timerlessExecutor());
        try {
            AtomicReference<String> pack = new AtomicReference<>();
            AvelProfiler profiler = new AvelProfiler(() -> false, () -> 0L, pack::get, () -> this.directory);
            Path file = profiler.toggleRecordingToFile();
            renderFramesWithPass(profiler, "composite1");
            pack.set("Second");
            renderFramesWithPass(profiler, "deferred1");
            profiler.toggleRecordingToFile();
            awaitProfileWriters();

            String trace;
            try (InputStream in = new GZIPInputStream(Files.newInputStream(file.resolveSibling(file.getFileName().toString().replace(AvelProfileFormat.EXTENSION, ".trace.json.gz"))))) {
                trace = new String(in.readAllBytes(), StandardCharsets.UTF_8);
            }
            int firstPass = trace.indexOf("composite1");
            int mark = trace.indexOf("\"pack: Second\"");
            int secondPass = trace.indexOf("deferred1");
            assertTrue(firstPass >= 0 && mark > firstPass && secondPass > mark, trace);
            assertTrue(trace.contains("Avel (none)"));
            assertEquals(State.SAVED, profiler.recordingStatus().state());
        } finally {
            ChaosGpu.install(previous);
        }
    }

    @Test
    void unwritableProfileIsReportedAsFailed() throws IOException, InterruptedException {
        SharedConstants.tryDetectVersion();
        ChaosGpuExecutor previous = ChaosGpu.executor();
        ChaosGpu.install(timerlessExecutor());
        try {
            Path occupied = Files.createFile(this.directory.resolve("profiles"));
            AvelProfiler profiler = new AvelProfiler(() -> false, () -> 0L, () -> null, () -> occupied);
            profiler.toggleRecordingToFile();
            renderFramesWithPass(profiler, "composite1");
            assertEquals(State.RECORDING, profiler.recordingStatus().state());
            profiler.toggleRecordingToFile();
            awaitProfileWriters();
            assertEquals(State.FAILED, profiler.recordingStatus().state());
        } finally {
            ChaosGpu.install(previous);
        }
    }

    private static void renderFrameWithoutPack(AvelProfiler profiler) {
        profiler.beginClientFrame();
        profiler.beginRender();
        for (AvelWorldPhase phase : VANILLA_PHASES) {
            profiler.beforeWorldPhase(phase);
            profiler.afterWorldPhase(phase, false);
        }
        profiler.endRender();
        profiler.endClientFrame();
    }

    private static void renderFramesWithPass(AvelProfiler profiler, String pass) {
        for (int i = 0; i < 3; i++) {
            profiler.beginClientFrame();
            profiler.end(profiler.begin(AvelProfileKind.PASS, pass));
            profiler.endClientFrame();
        }
    }

    /** The writer thread ends after it closed the file and exported the trace. */
    private static void awaitProfileWriters() throws InterruptedException {
        for (Thread thread : Thread.getAllStackTraces().keySet()) {
            if (thread.getName().equals("Avel profile writer")) thread.join(10_000L);
        }
    }

    /** No GPU and no timer queries, so the session measures CPU time only. */
    private static ChaosGpuExecutor timerlessExecutor() {
        return (ChaosGpuExecutor) Proxy.newProxyInstance(ChaosGpuExecutor.class.getClassLoader(), new Class<?>[] {ChaosGpuExecutor.class}, (proxy, method, arguments) -> zero(method.getReturnType()));
    }

    private static Object zero(Class<?> type) {
        if (type == boolean.class) return false;
        if (type == int.class) return 0;
        if (type == long.class) return 0L;
        if (type == float.class) return 0.0f;
        if (type == double.class) return 0.0;
        return type == String.class ? "none" : null;
    }
}
