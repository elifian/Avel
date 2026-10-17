package dev.elifian.avel.common.runtime.pass;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.avel.common.api.event.AvelPassSkipReason;
import dev.elifian.avel.common.api.pass.AvelPassPoint;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.AvelRuntimeManager;
import dev.elifian.avel.common.runtime.control.AvelEvents;
import dev.elifian.avel.common.runtime.control.AvelProgramControlImpl.ActiveModPass;
import dev.elifian.avel.common.runtime.control.AvelProgramControlImpl;
import dev.elifian.avel.common.runtime.draw.AvelDrawUniforms;
import dev.elifian.avel.common.runtime.post.AvelFinalOverlays;
import dev.elifian.avel.common.runtime.post.AvelModPasses;
import dev.elifian.avel.common.runtime.post.AvelPostStack;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramLibrary;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class AvelPassChains {
    private static final String FINAL_PASS = "final";
    private static final String FINAL_PASS_LABEL = "avel final";
    private static final String PRE_FLIP_SUFFIX = "_pre";
    private static final int[] NO_FLIPS = new int[0];
    private static final List<AvelProgramKind> GROUPS_WITH_PRE_FLIPS = List.of(AvelProgramKind.BEGIN,
            AvelProgramKind.SHADOWCOMP, AvelProgramKind.PREPARE, AvelProgramKind.DEFERRED,
            AvelProgramKind.COMPOSITE);

    private final AvelProgramLibrary library;
    private final AvelProgramControlImpl programControl;
    private final AvelEvents events;
    private final AvelTargets targets;
    private final AvelDrawUniforms drawUniforms;
    private final AvelComputeDispatch computeDispatch;
    private final AvelFullscreenPass fullscreenPass;
    private final AvelModPasses modPasses;
    private final AvelFinalOverlays finalOverlays;
    private final AvelPostStack postStack;
    private final AvelProfiler profiler;
    private final Map<AvelProgramKind, int[]> buffersFlippedBeforeGroup = new EnumMap<>(AvelProgramKind.class);

    AvelPassChains(AvelProgramLibrary library, AvelProgramControlImpl programControl, AvelEvents events,
            AvelTargets targets, AvelDrawUniforms drawUniforms, AvelComputeDispatch computeDispatch,
            AvelFullscreenPass fullscreenPass, AvelModPasses modPasses, AvelFinalOverlays finalOverlays,
            AvelPostStack postStack, AvelPassDirectives passDirectives, AvelProfiler profiler) {
        this.library = library;
        this.programControl = programControl;
        this.events = events;
        this.targets = targets;
        this.drawUniforms = drawUniforms;
        this.computeDispatch = computeDispatch;
        this.fullscreenPass = fullscreenPass;
        this.modPasses = modPasses;
        this.finalOverlays = finalOverlays;
        this.postStack = postStack;
        this.profiler = profiler;
        for (AvelProgramKind group : GROUPS_WITH_PRE_FLIPS) {
            int[] flips = passDirectives.passFlips(group.fileName() + PRE_FLIP_SUFFIX, NO_FLIPS);
            if (flips.length > 0) {
                this.buffersFlippedBeforeGroup.put(group, flips);
            }
        }
    }

    public void run(AvelProgramKind kind, AvelStage stage) {
        int groupScope = this.profiler.begin(AvelProfileKind.GROUP, kind.fileName());
        this.fullscreenPass.beginGroup();
        this.drawUniforms.writeFullscreenState();
        flipBuffersBeforeGroup(kind);
        boolean hasInsertedPasses = this.programControl.hasInsertedPasses();
        if (hasInsertedPasses) {
            this.modPasses.runInsertedAt(AvelPassPoint.stageStart(stage));
        }
        boolean isShadowComposite = kind == AvelProgramKind.SHADOWCOMP;
        for (AvelPassStep step : this.library.steps(kind)) {
            runStep(step, stage, isShadowComposite, hasInsertedPasses);
        }
        if (hasInsertedPasses) {
            this.modPasses.runInsertedAt(AvelPassPoint.stageEnd(stage));
        }
        this.fullscreenPass.endChain();
        RenderSystem.enableCull();
        this.profiler.end(groupScope);
    }

    public void runFinal() {
        int finalScope = this.profiler.begin(AvelProfileKind.PASS, FINAL_PASS);
        this.fullscreenPass.beginChain();
        this.drawUniforms.writeFullscreenState();
        boolean hasInsertedPasses = this.programControl.hasInsertedPasses();
        if (hasInsertedPasses) {
            this.modPasses.runInsertedAt(AvelPassPoint.stageStart(AvelStage.FINAL));
        }
        AvelProgram packFinalProgram = dispatchFinalComputeAndFindProgram();
        if (hasInsertedPasses) {
            this.modPasses.runInsertedAt(AvelPassPoint.before(AvelStage.FINAL, FINAL_PASS));
        }
        boolean shouldRunFinalPass = shouldRunPass(FINAL_PASS, AvelStage.FINAL);
        if (shouldRunFinalPass) {
            drawFinalPass(packFinalProgram);
        } else {
            drawFinalProgramOrSceneColor(null);
        }
        this.finalOverlays.drawOverMainTarget();
        if (shouldRunFinalPass) {
            this.events.afterPass(FINAL_PASS, AvelStage.FINAL);
        }
        if (hasInsertedPasses) {
            this.modPasses.runInsertedAt(AvelPassPoint.after(AvelStage.FINAL, FINAL_PASS));
            this.modPasses.runInsertedAt(AvelPassPoint.stageEnd(AvelStage.FINAL));
        }
        if (!AvelRuntimeManager.get().views().isRenderingView()) {
            this.postStack.applyOverMainTarget();
        }
        this.fullscreenPass.endChain();
        this.profiler.end(finalScope);
    }

    private void flipBuffersBeforeGroup(AvelProgramKind kind) {
        int[] flips = this.buffersFlippedBeforeGroup.get(kind);
        if (flips == null) {
            return;
        }
        for (int buffer : flips) {
            if (kind == AvelProgramKind.SHADOWCOMP) {
                this.targets.flipShadowColorBuffer(buffer);
            } else {
                this.targets.flipColorBuffer(buffer);
            }
        }
    }

    private void runStep(AvelPassStep step, AvelStage stage, boolean isShadowComposite, boolean hasInsertedPasses) {
        String name = step.name();
        if (hasInsertedPasses) {
            this.modPasses.runInsertedAt(AvelPassPoint.before(stage, name));
        }
        if (shouldRunPass(name, stage)) {
            int stepScope = this.profiler.begin(AvelProfileKind.PASS, name);
            runPackStepOrReplacement(step, stage, isShadowComposite);
            this.profiler.end(stepScope);
            this.events.afterPass(name, stage);
        }
        if (hasInsertedPasses) {
            this.modPasses.runInsertedAt(AvelPassPoint.after(stage, name));
        }
    }

    private boolean shouldRunPass(String name, AvelStage stage) {
        if (!this.programControl.isEnabled(name)) {
            this.events.passSkipped(name, stage, AvelPassSkipReason.DISABLED);
            return false;
        }
        if (!this.events.beforePass(name, stage)) {
            this.events.passSkipped(name, stage, AvelPassSkipReason.CANCELLED);
            return false;
        }
        return true;
    }

    private void runPackStepOrReplacement(AvelPassStep step, AvelStage stage, boolean isShadowComposite) {
        ActiveModPass replacement = this.programControl.replacement(step.name());
        if (replacement != null) {
            this.modPasses.run(replacement, stage);
            return;
        }
        dispatchComputePrograms(step);
        if (step.hasFullscreenProgram()) {
            this.fullscreenPass.render(step.fullscreenProgram(), isShadowComposite);
        }
    }

    public void dispatchShadowCompute() {
        for (AvelProgram compute : this.library.shadowComputePrograms()) {
            int computeScope = this.profiler.begin(AvelProfileKind.COMPUTE, compute.stem());
            this.computeDispatch.dispatchShadowProgram(compute);
            this.profiler.end(computeScope);
        }
    }

    private void dispatchComputePrograms(AvelPassStep step) {
        for (AvelProgram compute : step.computePrograms()) {
            int computeScope = this.profiler.begin(AvelProfileKind.COMPUTE, compute.stem());
            this.computeDispatch.dispatchPackProgram(compute);
            this.profiler.end(computeScope);
        }
    }

    private AvelProgram dispatchFinalComputeAndFindProgram() {
        AvelProgram finalProgram = null;
        for (AvelPassStep step : this.library.steps(AvelProgramKind.FINAL)) {
            dispatchComputePrograms(step);
            if (step.hasFullscreenProgram()) {
                finalProgram = step.fullscreenProgram();
            }
        }
        return finalProgram;
    }

    private void drawFinalPass(AvelProgram packFinalProgram) {
        ActiveModPass replacement = this.programControl.replacement(FINAL_PASS);
        if (replacement == null) {
            drawFinalProgramOrSceneColor(packFinalProgram);
            return;
        }
        switch (replacement.pass().kind()) {
            case FULLSCREEN -> drawFinalProgramOrSceneColor(this.modPasses.compiledProgram(replacement.pass()));
            case SCREEN -> {
                drawFinalProgramOrSceneColor(null);
                this.modPasses.run(replacement, AvelStage.FINAL);
            }
            case COMPUTE, CALLBACK -> {
                this.modPasses.run(replacement, AvelStage.FINAL);
                drawFinalProgramOrSceneColor(null);
            }
        }
    }

    private void drawFinalProgramOrSceneColor(AvelProgram finalProgram) {
        AvelProgram.Variant variant = finalProgram == null ? null
                : finalProgram.drawVariant(AvelVertexLayouts.fullscreen());
        if (variant == null || variant.isFailed()) {
            this.fullscreenPass.presentSceneColor();
            return;
        }
        this.fullscreenPass.presentFinal(finalProgram, variant, FINAL_PASS_LABEL);
    }
}
