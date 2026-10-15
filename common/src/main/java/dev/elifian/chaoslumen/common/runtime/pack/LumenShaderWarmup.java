package dev.elifian.chaoslumen.common.runtime.pack;

import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayout;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.runtime.pack.LumenLoadingStatus.Stage;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgram;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

public final class LumenShaderWarmup {
    public static final LumenShaderWarmup DONE = new LumenShaderWarmup(List.of());
    private static final long FRAME_BUDGET_NANOS = 8_000_000L;
    private static final long LOADING_SCREEN_BUDGET_NANOS = 40_000_000L;

    private static final int MAX_IN_FLIGHT = Math.max(1, Runtime.getRuntime().availableProcessors() / 2);

    private final List<Compilation> compilations;
    private final List<LumenProgram.PendingVariant> inFlight = new ArrayList<>();
    private int startedCompilations;
    private int completedCompilations;

    private LumenShaderWarmup(List<Compilation> compilations) {
        this.compilations = compilations;
    }

    public boolean isDone() {
        return this.completedCompilations >= this.compilations.size();
    }

    public void compileWithinFrameBudget() {
        compileWithin(FRAME_BUDGET_NANOS);
    }

    public void compileWithinLoadingScreenBudget() {
        compileWithin(LOADING_SCREEN_BUDGET_NANOS);
    }

    private void compileWithin(long budgetNanos) {
        long deadline = System.nanoTime() + budgetNanos;
        finishReady();
        while (this.inFlight.size() < MAX_IN_FLIGHT && startNext() && System.nanoTime() < deadline) {
            finishReady();
        }
    }

    public void compileAll() {
        while (startNext()) {
        }
        finishStarted();
    }

    public void finishStarted() {
        for (LumenProgram.PendingVariant pending : this.inFlight) {
            pending.finish();
            this.completedCompilations++;
        }
        this.inFlight.clear();
    }

    private boolean startNext() {
        if (this.startedCompilations >= this.compilations.size()) {
            return false;
        }
        LumenProgram.PendingVariant pending = this.compilations.get(this.startedCompilations).start().get();
        this.startedCompilations++;
        if (pending == null) {
            this.completedCompilations++;
        } else {
            this.inFlight.add(pending);
        }
        return true;
    }

    private void finishReady() {
        Iterator<LumenProgram.PendingVariant> pending = this.inFlight.iterator();
        while (pending.hasNext()) {
            LumenProgram.PendingVariant next = pending.next();
            if (next.isReady()) {
                pending.remove();
                next.finish();
                this.completedCompilations++;
            }
        }
    }

    public LumenLoadingStatus status() {
        int nextCompilation = Math.min(this.completedCompilations, this.compilations.size() - 1);
        return new LumenLoadingStatus(this.compilations.get(nextCompilation).stage(), this.completedCompilations,
                this.compilations.size());
    }

    private static Stage stageOf(LumenProgramKind kind) {
        return switch (kind.group()) {
            case SETUP, BEGIN -> Stage.COMPUTE;
            case SHADOW, SHADOWCOMP -> Stage.SHADOWS;
            case PREPARE, DEFERRED, COMPOSITE -> Stage.LIGHTING;
            case FINAL -> Stage.FINAL;
            case GBUFFERS -> gbuffersStageOf(kind);
        };
    }

    private static Stage gbuffersStageOf(LumenProgramKind kind) {
        return switch (kind) {
            case GBUFFERS_SKYBASIC, GBUFFERS_SKYTEXTURED -> Stage.SKY;
            case GBUFFERS_CLOUDS -> Stage.CLOUDS;
            case GBUFFERS_TERRAIN, GBUFFERS_TERRAIN_SOLID, GBUFFERS_TERRAIN_CUTOUT_MIP, GBUFFERS_TERRAIN_CUTOUT,
                    GBUFFERS_DAMAGEDBLOCK, GBUFFERS_BLOCK, GBUFFERS_BLOCK_TRANSLUCENT, GBUFFERS_BEACONBEAM ->
                    Stage.TERRAIN;
            case GBUFFERS_WATER -> Stage.WATER;
            case GBUFFERS_ENTITIES, GBUFFERS_ENTITIES_TRANSLUCENT, GBUFFERS_ENTITIES_GLOWING, GBUFFERS_LIGHTNING,
                    GBUFFERS_ITEM, GBUFFERS_SPIDEREYES, GBUFFERS_ARMOR_GLINT -> Stage.ENTITIES;
            case GBUFFERS_PARTICLES, GBUFFERS_PARTICLES_TRANSLUCENT -> Stage.PARTICLES;
            case GBUFFERS_HAND, GBUFFERS_HAND_WATER -> Stage.HAND;
            case GBUFFERS_WEATHER -> Stage.WEATHER;
            default -> Stage.DETAILS;
        };
    }

    public static final class Builder {
        private final Set<ProgramVariant> collectedVariants = new HashSet<>();
        private final List<Compilation> compilations = new ArrayList<>();

        public void addDraw(LumenProgram program, LumenVertexLayout layout) {
            addDraw(program, layout, true);
        }

        public void addDraw(LumenProgram program, LumenVertexLayout layout, boolean isAlphaTested) {
            if (program != null
                    && this.collectedVariants.add(new ProgramVariant(program, layout.name(), isAlphaTested))) {
                List<Supplier<LumenProgram.PendingVariant>> programCompilations = new ArrayList<>();
                program.collectDrawCompilations(layout, isAlphaTested, programCompilations);
                addAll(stageOf(program.kind()), programCompilations);
            }
        }

        public void addCompute(LumenProgram program) {
            if (this.collectedVariants.add(new ProgramVariant(program, LumenProgram.COMPUTE_LAYOUT_NAME, true))) {
                List<Supplier<LumenProgram.PendingVariant>> programCompilations = new ArrayList<>();
                program.collectComputeCompilations(programCompilations);
                addAll(Stage.COMPUTE, programCompilations);
            }
        }

        public LumenShaderWarmup build() {
            return this.compilations.isEmpty() ? DONE : new LumenShaderWarmup(List.copyOf(this.compilations));
        }

        private void addAll(Stage stage, List<Supplier<LumenProgram.PendingVariant>> programCompilations) {
            for (Supplier<LumenProgram.PendingVariant> start : programCompilations) {
                this.compilations.add(new Compilation(stage, start));
            }
        }
    }

    private record Compilation(Stage stage, Supplier<LumenProgram.PendingVariant> start) {
    }

    private record ProgramVariant(LumenProgram program, String layoutName, boolean isAlphaTested) {
    }
}
