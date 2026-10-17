package dev.elifian.avel.common.profiler.overlay;

import dev.elifian.avel.common.profiler.AvelProfileFrame;
import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfileScopes;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.profiler.record.AvelProfileReport.Row;
import dev.elifian.avel.common.profiler.record.AvelProfileReport;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

public final class AvelProfileWindow {
    private static final double NANOS_PER_MILLI = 1_000_000.0;
    private static final double NANOS_PER_SECOND = 1_000_000_000.0;
    private static final double UNMEASURED_SORT_KEY = -1.0;
    private static final int ROOT_DEPTH = 0;
    private static final Comparator<Row> MOST_EXPENSIVE_FIRST = Comparator
            .comparingDouble(AvelProfileWindow::gpuSortKey).reversed()
            .thenComparing(Comparator.comparingDouble(Row::cpuMillis).reversed());

    private final long durationNanos;
    private final long[] cpuNanos;
    private final long[] gpuNanos;
    private final long[] runs;
    private final long[] draws;
    private final long[] stateChanges;
    private long startNanos;
    private int cpuFrames;
    private int gpuFrames;

    public AvelProfileWindow(long durationNanos, int capacity, long nowNanos) {
        this.durationNanos = durationNanos;
        this.cpuNanos = new long[capacity];
        this.gpuNanos = new long[capacity];
        this.runs = new long[capacity];
        this.draws = new long[capacity];
        this.stateChanges = new long[capacity];
        this.startNanos = nowNanos;
    }

    public void addCpuFrame(AvelProfileFrame frame, int scopeCount) {
        for (int scope = 0; scope < scopeCount; scope++) {
            this.cpuNanos[scope] += frame.cpuNanos[scope];
            this.runs[scope] += frame.runs[scope];
            this.draws[scope] += frame.draws[scope];
            this.stateChanges[scope] += frame.stateChanges[scope];
        }
        this.cpuFrames++;
    }

    public void addGpuFrame(long[] frameGpuNanos, int scopeCount) {
        for (int scope = 0; scope < scopeCount; scope++) {
            this.gpuNanos[scope] += frameGpuNanos[scope];
        }
        this.gpuFrames++;
    }

    public AvelProfileReport finishIfDue(long nowNanos, AvelProfileScopes scopes, boolean hasGpuTimer) {
        long elapsedNanos = nowNanos - this.startNanos;
        if (elapsedNanos < this.durationNanos || this.cpuFrames == 0) {
            return null;
        }
        Row frameRow = null;
        List<Row> rows = new ArrayList<>();
        boolean[] isListed = new boolean[scopes.count()];
        for (int scope = 0; scope < scopes.count(); scope++) {
            if (this.runs[scope] == 0) {
                continue;
            }
            Row row = averageRow(scope, scopes, hasGpuTimer);
            if (scopes.kind(scope) == AvelProfileKind.FRAME) {
                frameRow = row;
            } else {
                rows.add(row);
                isListed[scope] = true;
            }
        }
        rows.sort(MOST_EXPENSIVE_FIRST);
        List<Row> tree = new ArrayList<>(rows.size());
        for (Row row : rows) {
            if (listedParent(row.scope(), scopes, isListed) == AvelProfiler.NO_SCOPE) {
                appendSubtree(row, ROOT_DEPTH, rows, scopes, isListed, tree);
            }
        }
        AvelProfileReport report = new AvelProfileReport(elapsedNanos / NANOS_PER_SECOND, this.cpuFrames,
                hasGpuTimer, frameRow, List.copyOf(tree));
        reset(nowNanos, scopes.count());
        return report;
    }

    private static void appendSubtree(Row row, int depth, List<Row> sortedRows, AvelProfileScopes scopes,
            boolean[] isListed, List<Row> tree) {
        tree.add(row.atDepth(depth));
        for (Row child : sortedRows) {
            if (listedParent(child.scope(), scopes, isListed) == row.scope()) {
                appendSubtree(child, depth + 1, sortedRows, scopes, isListed, tree);
            }
        }
    }

    private static int listedParent(int scope, AvelProfileScopes scopes, boolean[] isListed) {
        int parent = scopes.parent(scope);
        return parent != AvelProfiler.NO_SCOPE && isListed[parent] ? parent : AvelProfiler.NO_SCOPE;
    }

    private Row averageRow(int scope, AvelProfileScopes scopes, boolean hasGpuTimer) {
        boolean hasGpuTime = hasGpuTimer && scopes.isGpuTimed(scope) && this.gpuFrames > 0;
        double gpuMillis = hasGpuTime ? this.gpuNanos[scope] / NANOS_PER_MILLI / this.gpuFrames : Double.NaN;
        double frames = this.cpuFrames;
        return new Row(scopes.label(scope), gpuMillis, this.cpuNanos[scope] / NANOS_PER_MILLI / frames,
                this.runs[scope] / frames, this.draws[scope] / frames, this.stateChanges[scope] / frames, scope,
                ROOT_DEPTH);
    }

    private void reset(long nowNanos, int scopeCount) {
        Arrays.fill(this.cpuNanos, 0, scopeCount, 0L);
        Arrays.fill(this.gpuNanos, 0, scopeCount, 0L);
        Arrays.fill(this.runs, 0, scopeCount, 0L);
        Arrays.fill(this.draws, 0, scopeCount, 0L);
        Arrays.fill(this.stateChanges, 0, scopeCount, 0L);
        this.cpuFrames = 0;
        this.gpuFrames = 0;
        this.startNanos = nowNanos;
    }

    private static double gpuSortKey(Row row) {
        return row.hasGpuTime() ? row.gpuMillis() : UNMEASURED_SORT_KEY;
    }
}
