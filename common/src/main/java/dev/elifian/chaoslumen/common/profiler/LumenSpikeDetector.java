package dev.elifian.chaoslumen.common.profiler;

import dev.elifian.chaoslumen.common.ChaosLumen;
import java.lang.management.GarbageCollectorMXBean;
import java.lang.management.ManagementFactory;
import java.util.List;
import java.util.Locale;

final class LumenSpikeDetector {
    private static final double SPIKE_FACTOR = 3.0;
    private static final double AVERAGE_WEIGHT = 1.0 / 64.0;
    private static final int WARMUP_FRAMES = 120;
    private static final int DOMINANT_SCOPE_COUNT = 6;
    private static final long PAUSE_GAP_NANOS = 1_000_000_000L;
    private static final double PACING_TOLERANCE = 1.25;
    private static final long NOT_MEASURED = Long.MIN_VALUE;
    private static final long NANOS_PER_GC_MILLI = 1_000_000L;
    private static final double NANOS_PER_MILLI = 1_000_000.0;

    private final List<GarbageCollectorMXBean> garbageCollectors = ManagementFactory.getGarbageCollectorMXBeans();
    private final int[] dominantScopes = new int[DOMINANT_SCOPE_COUNT];
    private long previousFrameEndNanos = NOT_MEASURED;
    private long previousGcNanos;
    private double averageFrameNanos;
    private int averagedFrames;

    void inspect(LumenProfileFrame frame, LumenProfileScopes scopes, int frameScope, long frameEndNanos,
            long pacedFrameNanos) {
        long gcNanos = totalGcNanos();
        if (this.previousFrameEndNanos != NOT_MEASURED) {
            long frameNanos = frameEndNanos - this.previousFrameEndNanos;
            if (frameNanos > PAUSE_GAP_NANOS) {
                this.averagedFrames = 0;
            } else {
                inspectFrame(frame, scopes, frameScope, frameNanos, gcNanos - this.previousGcNanos,
                        pacedFrameNanos);
            }
        }
        this.previousFrameEndNanos = frameEndNanos;
        this.previousGcNanos = gcNanos;
    }

    private void inspectFrame(LumenProfileFrame frame, LumenProfileScopes scopes, int frameScope, long frameNanos,
            long gcNanos, long pacedFrameNanos) {
        boolean isWarm = this.averagedFrames >= WARMUP_FRAMES;
        double spikeThresholdNanos = this.averageFrameNanos * SPIKE_FACTOR;
        boolean isExplainedByPacing = frameNanos <= pacedFrameNanos * PACING_TOLERANCE;
        if (isWarm && frameNanos > spikeThresholdNanos && !isExplainedByPacing) {
            logSpike(frame, scopes, frameScope, frameNanos, gcNanos);
            addToAverage(spikeThresholdNanos);
            return;
        }
        addToAverage(frameNanos);
    }

    private void addToAverage(double frameNanos) {
        if (this.averagedFrames == 0) {
            this.averageFrameNanos = frameNanos;
        } else {
            this.averageFrameNanos += (frameNanos - this.averageFrameNanos) * AVERAGE_WEIGHT;
        }
        this.averagedFrames++;
    }

    private void logSpike(LumenProfileFrame frame, LumenProfileScopes scopes, int frameScope, long frameNanos,
            long gcNanos) {
        long worldNanos = frame.cpuNanos[frameScope];
        StringBuilder message = new StringBuilder(256);
        message.append(String.format(Locale.ROOT,
                "Frame spike %.2f ms (average %.2f ms): world %.2f ms, outside world (GUI, buffer swap, driver) %.2f ms,"
                        + " GC pause %.2f ms |",
                millis(frameNanos), millis(this.averageFrameNanos), millis(worldNanos),
                millis(frameNanos - worldNanos), millis(gcNanos)));
        int found = findDominantScopes(frame, scopes.count(), frameScope);
        for (int i = 0; i < found; i++) {
            int scope = this.dominantScopes[i];
            message.append(String.format(Locale.ROOT, " %s %.2f ms (%d draws, %d runs);",
                    scopes.label(scope).englishText(),
                    millis(frame.cpuNanos[scope]), frame.draws[scope], frame.runs[scope]));
        }
        ChaosLumen.LOGGER.info("{}", message);
    }

    private int findDominantScopes(LumenProfileFrame frame, int scopeCount, int frameScope) {
        int found = 0;
        for (int scope = 0; scope < scopeCount; scope++) {
            if (scope == frameScope || frame.cpuNanos[scope] == 0L) {
                continue;
            }
            found = insertByCpuTime(frame.cpuNanos, scope, found);
        }
        return found;
    }

    private int insertByCpuTime(long[] cpuNanos, int scope, int found) {
        int position = found < DOMINANT_SCOPE_COUNT ? found : DOMINANT_SCOPE_COUNT - 1;
        if (found == DOMINANT_SCOPE_COUNT && cpuNanos[this.dominantScopes[position]] >= cpuNanos[scope]) {
            return found;
        }
        while (position > 0 && cpuNanos[this.dominantScopes[position - 1]] < cpuNanos[scope]) {
            this.dominantScopes[position] = this.dominantScopes[position - 1];
            position--;
        }
        this.dominantScopes[position] = scope;
        return Math.min(found + 1, DOMINANT_SCOPE_COUNT);
    }

    private long totalGcNanos() {
        long totalMillis = 0L;
        for (GarbageCollectorMXBean collector : this.garbageCollectors) {
            totalMillis += Math.max(0L, collector.getCollectionTime());
        }
        return totalMillis * NANOS_PER_GC_MILLI;
    }

    private static double millis(double nanos) {
        return nanos / NANOS_PER_MILLI;
    }
}
