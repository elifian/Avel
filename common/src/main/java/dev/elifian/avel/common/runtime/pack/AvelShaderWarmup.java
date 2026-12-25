package dev.elifian.avel.common.runtime.pack;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.runtime.pack.AvelLoadingStatus.Stage;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.Supplier;

public final class AvelShaderWarmup {
    public static final AvelShaderWarmup DONE = new AvelShaderWarmup(List.of(), 0);
    private static final long FRAME_BUDGET_NANOS = 8_000_000L;
    private static final long LOADING_SCREEN_BUDGET_NANOS = 40_000_000L;

    /**
     * Two programs per core: each compiles as a vertex and a fragment job, so the driver's compiler threads (one per core
     * but one) or ChaosLib's compile helpers always have queued work. Pipelines link at the rate this window allows
     * divided by one program's compile time, so a narrower window leaves the compilers idle while the warmup waits.
     */
    private static final int MAX_IN_FLIGHT = 2 * Runtime.getRuntime().availableProcessors();

    private final List<Compilation> compilations;
    private final int requiredCompilations;
    private final List<Pending> inFlight = new ArrayList<>();
    private int startedCompilations;
    private int completedCompilations;
    private long firstStartNanos;
    private long workNanos;
    private boolean isReported;

    private AvelShaderWarmup(List<Compilation> compilations, int requiredCompilations) {
        this.compilations = compilations;
        this.requiredCompilations = requiredCompilations;
    }

    public boolean isDone() {
        return this.completedCompilations >= this.requiredCompilations;
    }

    /** True once the deferred compiles finished too. */
    public boolean isComplete() {
        return this.completedCompilations >= this.compilations.size();
    }

    public void compileWithinFrameBudget() {
        compileWithin(FRAME_BUDGET_NANOS);
    }

    public void compileWithinLoadingScreenBudget() {
        compileWithin(LOADING_SCREEN_BUDGET_NANOS);
    }

    /**
     * Starts compilations up to the window, then links and finishes ready ones until the budget is spent: on a busy driver
     * every link start and finish can block for milliseconds, while starting a compilation only queues its text.
     */
    private void compileWithin(long budgetNanos) {
        long start = ChaosClock.nanos();
        boolean hasNext = true;
        while (hasNext && this.inFlight.size() < MAX_IN_FLIGHT) hasNext = startNext();
        finishReady(start + budgetNanos);
        recordWork(start);
    }

    public void compileAll() {
        if (isDone()) {
            compileWithin(FRAME_BUDGET_NANOS);
            return;
        }
        long start = ChaosClock.nanos();
        while (this.startedCompilations < this.requiredCompilations) startNext();
        finishStarted();
        recordWork(start);
    }

    public void finishStarted() {
        for (Pending pending : this.inFlight) {
            pending.finish();
            this.completedCompilations++;
        }
        this.inFlight.clear();
    }

    private void recordWork(long startNanos) {
        long now = ChaosClock.nanos();
        this.workNanos += now - startNanos;
        if (this.isReported || !isDone() || this.requiredCompilations == 0) return;
        this.isReported = true;
        Avel.LOGGER.info("Shader warmup: {} programs ready in {} ms ({} ms on the render thread, {} deferred)", this.requiredCompilations, (now - this.firstStartNanos) / 1_000_000L, this.workNanos / 1_000_000L, this.compilations.size() - this.requiredCompilations);
    }

    public void cancelStarted() {
        for (Pending pending : this.inFlight) pending.cancel();
        this.inFlight.clear();
    }

    private boolean startNext() {
        if (this.startedCompilations >= this.compilations.size()) return false;
        if (this.startedCompilations >= this.requiredCompilations && !isDone()) return false;
        if (this.startedCompilations == 0) this.firstStartNanos = ChaosClock.nanos();
        Pending pending = this.compilations.get(this.startedCompilations).start().get();
        this.startedCompilations++;
        if (pending == null) this.completedCompilations++;
        else this.inFlight.add(pending);
        return true;
    }

    private void finishReady(long deadlineNanos) {
        Iterator<Pending> pending = this.inFlight.iterator();
        while (pending.hasNext() && ChaosClock.nanos() < deadlineNanos) {
            Pending next = pending.next();
            if (next.isReady()) {
                pending.remove();
                next.finish();
                this.completedCompilations++;
            }
        }
    }

    /** Counts the required compiles only: deferred ones may finish while the plan still waits for its first frame. */
    public AvelLoadingStatus status() {
        if (this.requiredCompilations == 0) return AvelLoadingStatus.COMPILING_SHADERS;
        int completed = Math.min(this.completedCompilations, this.requiredCompilations);
        int nextCompilation = Math.min(completed, this.requiredCompilations - 1);
        return new AvelLoadingStatus(this.compilations.get(nextCompilation).stage(), completed, this.requiredCompilations);
    }

    public static Stage stageOf(AvelProgramKind kind) {
        return switch (kind.group()) {
            case SETUP, BEGIN -> Stage.COMPUTE;
            case SHADOW, SHADOWCOMP -> Stage.SHADOWS;
            case PREPARE, DEFERRED, COMPOSITE -> Stage.LIGHTING;
            case FINAL -> Stage.FINAL;
            case GBUFFERS -> gbuffersStageOf(kind);
        };
    }

    private static Stage gbuffersStageOf(AvelProgramKind kind) {
        return switch (kind) {
            case GBUFFERS_SKYBASIC, GBUFFERS_SKYTEXTURED -> Stage.SKY;
            case GBUFFERS_CLOUDS -> Stage.CLOUDS;
            case GBUFFERS_TERRAIN, GBUFFERS_TERRAIN_SOLID, GBUFFERS_TERRAIN_CUTOUT_MIP, GBUFFERS_TERRAIN_CUTOUT, GBUFFERS_DAMAGEDBLOCK, GBUFFERS_BLOCK, GBUFFERS_BLOCK_TRANSLUCENT, GBUFFERS_BEACONBEAM -> Stage.TERRAIN;
            case GBUFFERS_WATER -> Stage.WATER;
            case GBUFFERS_ENTITIES, GBUFFERS_ENTITIES_TRANSLUCENT, GBUFFERS_ENTITIES_GLOWING, GBUFFERS_LIGHTNING, GBUFFERS_ITEM, GBUFFERS_SPIDEREYES, GBUFFERS_ARMOR_GLINT -> Stage.ENTITIES;
            case GBUFFERS_PARTICLES, GBUFFERS_PARTICLES_TRANSLUCENT -> Stage.PARTICLES;
            case GBUFFERS_HAND, GBUFFERS_HAND_WATER -> Stage.HAND;
            case GBUFFERS_WEATHER -> Stage.WEATHER;
            default -> Stage.DETAILS;
        };
    }

    public static final class Builder {
        private final List<Compilation> compilations = new ArrayList<>();
        private final List<Compilation> deferredCompilations = new ArrayList<>();

        /** Adds a compile the warmup waits for; {@code start} returns null when the variant is already built. */
        public void add(Stage stage, Supplier<? extends Pending> start) {
            this.compilations.add(new Compilation(stage, start));
        }

        /** Adds a compile that runs after the required ones, without holding the warmup back. */
        public void addDeferred(Stage stage, Supplier<? extends Pending> start) {
            this.deferredCompilations.add(new Compilation(stage, start));
        }

        public AvelShaderWarmup build() {
            if (this.compilations.isEmpty() && this.deferredCompilations.isEmpty()) return DONE;
            List<Compilation> ordered = new ArrayList<>(this.compilations);
            ordered.addAll(this.deferredCompilations);
            return new AvelShaderWarmup(List.copyOf(ordered), this.compilations.size());
        }
    }

    /** A variant being built; render thread only. */
    public interface Pending {
        boolean isReady();

        /** Blocks until the variant is built and stores it with its program. */
        void finish();

        void cancel();
    }

    private record Compilation(Stage stage, Supplier<? extends Pending> start) {
    }
}
