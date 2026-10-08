package dev.elifian.chaoslumen.common.profiler;

import java.util.List;
import java.util.Locale;

record LumenProfileReport(double seconds, int frames, boolean hasGpuTimer, Row frame, List<Row> rows) {
    private static final String TITLE_FORMAT = "ChaosLumen profile: %.1f s, %d frames, %.1f fps, GPU timer %s%n";
    private static final String FRAME_FORMAT =
            "world frame: gpu %s ms, cpu %.3f ms, draws %.1f, state changes %.1f (averages per frame)%n";
    private static final String COLUMNS_FORMAT = "%-64s %9s %9s %7s %9s %9s%n";
    private static final String ROW_FORMAT = "%-64s %9s %9.3f %7.2f %9.1f %9.1f%n";
    private static final String MILLIS_FORMAT = "%.3f";
    private static final String NOT_MEASURED = "-";
    private static final String TIMER_ON = "on";
    private static final String TIMER_UNSUPPORTED = "unsupported";
    private static final String INDENT = "  ";

    double framesPerSecond() {
        return this.frames / this.seconds;
    }

    String formatTable() {
        StringBuilder table = new StringBuilder();
        table.append(String.format(Locale.ROOT, TITLE_FORMAT, this.seconds, this.frames, framesPerSecond(),
                this.hasGpuTimer ? TIMER_ON : TIMER_UNSUPPORTED));
        table.append(String.format(Locale.ROOT, FRAME_FORMAT, this.frame.formattedGpuMillis(),
                this.frame.cpuMillis(), this.frame.draws(), this.frame.stateChanges()));
        table.append(String.format(Locale.ROOT, COLUMNS_FORMAT, "scope", "gpu ms", "cpu ms", "runs", "draws",
                "states"));
        for (Row row : this.rows) {
            table.append(String.format(Locale.ROOT, ROW_FORMAT, INDENT.repeat(row.depth()) + row.label().englishText(),
                    row.formattedGpuMillis(),
                    row.cpuMillis(), row.runs(), row.draws(), row.stateChanges()));
        }
        return table.toString().stripTrailing();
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
