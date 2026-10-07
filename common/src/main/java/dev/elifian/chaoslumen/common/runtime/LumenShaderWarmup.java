package dev.elifian.chaoslumen.common.runtime;

import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayout;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.runtime.LumenLoadingStatus.Stage;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class LumenShaderWarmup {
    static final LumenShaderWarmup DONE = new LumenShaderWarmup(List.of());
    private static final long FRAME_BUDGET_NANOS = 8_000_000L;
    private static final long LOADING_SCREEN_BUDGET_NANOS = 40_000_000L;

    private final List<Compilation> compilations;
    private int completedCompilations;

    private LumenShaderWarmup(List<Compilation> compilations) {
        this.compilations = compilations;
    }

    boolean isDone() {
        return this.completedCompilations >= this.compilations.size();
    }

    void compileWithinFrameBudget() {
        compileWithin(FRAME_BUDGET_NANOS);
    }

    void compileWithinLoadingScreenBudget() {
        compileWithin(LOADING_SCREEN_BUDGET_NANOS);
    }

    private void compileWithin(long budgetNanos) {
        long deadline = System.nanoTime() + budgetNanos;
        while (!isDone()) {
            Compilation compilation = this.compilations.get(this.completedCompilations);
            this.completedCompilations++;
            compilation.work().run();
            if (System.nanoTime() >= deadline) {
                return;
            }
        }
    }

    void compileAll() {
        while (!isDone()) {
            Compilation compilation = this.compilations.get(this.completedCompilations);
            this.completedCompilations++;
            compilation.work().run();
        }
    }

    LumenLoadingStatus status() {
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

    static final class Builder {
        private final Set<ProgramVariant> collectedVariants = new HashSet<>();
        private final List<Compilation> compilations = new ArrayList<>();

        void addDraw(LumenProgram program, LumenVertexLayout layout) {
            addDraw(program, layout, true);
        }

        void addDraw(LumenProgram program, LumenVertexLayout layout, boolean isAlphaTested) {
            if (program != null
                    && this.collectedVariants.add(new ProgramVariant(program, layout.name(), isAlphaTested))) {
                List<Runnable> programCompilations = new ArrayList<>();
                program.collectDrawCompilations(layout, isAlphaTested, programCompilations);
                addAll(stageOf(program.kind()), programCompilations);
            }
        }

        void addCompute(LumenProgram program) {
            if (this.collectedVariants.add(new ProgramVariant(program, LumenProgram.COMPUTE_LAYOUT_NAME, true))) {
                List<Runnable> programCompilations = new ArrayList<>();
                program.collectComputeCompilations(programCompilations);
                addAll(Stage.COMPUTE, programCompilations);
            }
        }

        LumenShaderWarmup build() {
            return this.compilations.isEmpty() ? DONE : new LumenShaderWarmup(List.copyOf(this.compilations));
        }

        private void addAll(Stage stage, List<Runnable> programCompilations) {
            for (Runnable work : programCompilations) {
                this.compilations.add(new Compilation(stage, work));
            }
        }
    }

    private record Compilation(Stage stage, Runnable work) {
    }

    private record ProgramVariant(LumenProgram program, String layoutName, boolean isAlphaTested) {
    }
}
