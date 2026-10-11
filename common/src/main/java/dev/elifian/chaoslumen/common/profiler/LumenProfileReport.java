package dev.elifian.chaoslumen.common.profiler;

import java.util.List;
import java.util.Locale;

record LumenProfileReport(double seconds, int frames, boolean hasGpuTimer, Row frame, List<Row> rows) {
    private static final String MILLIS_FORMAT = "%.3f";
    private static final String NOT_MEASURED = "-";

    double framesPerSecond() {
        return this.frames / this.seconds;
    }

    record Row(LumenProfileLabel label, double gpuMillis, double cpuMillis, double runs, double draws,
            double stateChanges, int scope, int depth) {
        boolean hasGpuTime() {
            return !Double.isNaN(this.gpuMillis);
        }

        Row atDepth(int treeDepth) {
            return new Row(this.label, this.gpuMillis, this.cpuMillis, this.runs, this.draws, this.stateChanges,
                    this.scope, treeDepth);
        }

        String formattedGpuMillis() {
            return hasGpuTime() ? String.format(Locale.ROOT, MILLIS_FORMAT, this.gpuMillis) : NOT_MEASURED;
        }
    }
}
