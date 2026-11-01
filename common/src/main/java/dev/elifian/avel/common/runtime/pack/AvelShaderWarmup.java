package dev.elifian.avel.common.runtime.pack;

import dev.elifian.avel.common.Avel;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.runtime.pack.AvelLoadingStatus.Stage;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.chaoslib.common.api.tick.ChaosClock;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

public final class AvelShaderWarmup {
    public static final AvelShaderWarmup DONE = new AvelShaderWarmup(List.of(), 0);
    private static final long FRAME_BUDGET_NANOS = 8_000_000L;
    private static final long LOADING_SCREEN_BUDGET_NANOS = 40_000_000L;

    private static final int MAX_IN_FLIGHT = Math.max(1, Runtime.getRuntime().availableProcessors() / 2);

    private final List<Compilation> compilations;
    private final int requiredCompilations;
    private final List<AvelProgram.PendingVariant> inFlight = new ArrayList<>();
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

    public void compileWithinFrameBudget() {
        compileWithin(FRAME_BUDGET_NANOS);
    }

    public void compileWithinLoadingScreenBudget() {
        compileWithin(LOADING_SCREEN_BUDGET_NANOS);
    }

    private void compileWithin(long budgetNanos) {
        long start = ChaosClock.nanos();
        long deadline = start + budgetNanos;
        finishReady();
        while (this.inFlight.size() < MAX_IN_FLIGHT && startNext() && ChaosClock.nanos() < deadline) finishReady();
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
        for (AvelProgram.PendingVariant pending : this.inFlight) {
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
        for (AvelProgram.PendingVariant pending : this.inFlight) pending.cancel();
        this.inFlight.clear();
    }

    private boolean startNext() {
        if (this.startedCompilations >= this.compilations.size()) return false;
        if (this.startedCompilations >= this.requiredCompilations && !isDone()) return false;
        if (this.startedCompilations == 0) this.firstStartNanos = ChaosClock.nanos();
        AvelProgram.PendingVariant pending = this.compilations.get(this.startedCompilations).start().get();
        this.startedCompilations++;
        if (pending == null) this.completedCompilations++;
        else this.inFlight.add(pending);
        return true;
    }

    private void finishReady() {
        Iterator<AvelProgram.PendingVariant> pending = this.inFlight.iterator();
        while (pending.hasNext()) {
            AvelProgram.PendingVariant next = pending.next();
            if (next.isReady()) {
                pending.remove();
                next.finish();
                this.completedCompilations++;
            }
        }
    }

    public AvelLoadingStatus status() {
        int nextCompilation = Math.min(this.completedCompilations, this.requiredCompilations - 1);
        return new AvelLoadingStatus(this.compilations.get(nextCompilation).stage(), this.completedCompilations, this.requiredCompilations);
    }

    private static Stage stageOf(AvelProgramKind kind) {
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
        private final Set<ProgramVariant> collectedVariants = new HashSet<>();
        private final Set<ProgramVariant> collectedDeferredVariants = new HashSet<>();
        private final List<Compilation> compilations = new ArrayList<>();
        private final List<Compilation> deferredCompilations = new ArrayList<>();

        public void addDraw(AvelProgram program, AvelVertexLayout layout) {
            addDraw(program, layout, true);
        }

        public void addDraw(AvelProgram program, AvelVertexLayout layout, boolean isAlphaTested) {
            if (program != null && this.collectedVariants.add(new ProgramVariant(program, layout.name(), isAlphaTested))) {
                addAll(stageOf(program.kind()), drawCompilations(program, layout, isAlphaTested), this.compilations);
            }
        }

        public void addDeferredDraw(AvelProgram program, AvelVertexLayout layout, boolean isAlphaTested) {
            if (program != null && this.collectedDeferredVariants.add(new ProgramVariant(program, layout.name(), isAlphaTested))) {
                addAll(stageOf(program.kind()), drawCompilations(program, layout, isAlphaTested), this.deferredCompilations);
            }
        }

        public void addCompute(AvelProgram program) {
            if (this.collectedVariants.add(new ProgramVariant(program, AvelProgram.COMPUTE_LAYOUT_NAME, true))) {
                List<Supplier<AvelProgram.PendingVariant>> programCompilations = new ArrayList<>();
                program.collectComputeCompilations(programCompilations);
                addAll(Stage.COMPUTE, programCompilations, this.compilations);
            }
        }

        public AvelShaderWarmup build() {
            if (this.compilations.isEmpty() && this.deferredCompilations.isEmpty()) return DONE;
            List<Compilation> ordered = new ArrayList<>(this.compilations);
            ordered.addAll(this.deferredCompilations);
            return new AvelShaderWarmup(List.copyOf(ordered), this.compilations.size());
        }

        private static List<Supplier<AvelProgram.PendingVariant>> drawCompilations(AvelProgram program, AvelVertexLayout layout, boolean isAlphaTested) {
            List<Supplier<AvelProgram.PendingVariant>> programCompilations = new ArrayList<>();
            program.collectDrawCompilations(layout, isAlphaTested, programCompilations);
            return programCompilations;
        }

        private static void addAll(Stage stage, List<Supplier<AvelProgram.PendingVariant>> programCompilations, List<Compilation> target) {
            for (Supplier<AvelProgram.PendingVariant> start : programCompilations) {
                target.add(new Compilation(stage, start));
            }
        }
    }

    private record Compilation(Stage stage, Supplier<AvelProgram.PendingVariant> start) {
    }

    private record ProgramVariant(AvelProgram program, String layoutName, boolean isAlphaTested) {
    }
}
