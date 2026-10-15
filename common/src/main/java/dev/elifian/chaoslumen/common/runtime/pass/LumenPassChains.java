package dev.elifian.chaoslumen.common.runtime.pass;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslumen.common.api.event.LumenPassSkipReason;
import dev.elifian.chaoslumen.common.api.pass.LumenPassPoint;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives;
import dev.elifian.chaoslumen.common.profiler.LumenProfileKind;
import dev.elifian.chaoslumen.common.profiler.LumenProfiler;
import dev.elifian.chaoslumen.common.runtime.LumenRuntimeManager;
import dev.elifian.chaoslumen.common.runtime.control.LumenEvents;
import dev.elifian.chaoslumen.common.runtime.control.LumenProgramControlImpl.ActiveModPass;
import dev.elifian.chaoslumen.common.runtime.control.LumenProgramControlImpl;
import dev.elifian.chaoslumen.common.runtime.draw.LumenDrawUniforms;
import dev.elifian.chaoslumen.common.runtime.post.LumenFinalOverlays;
import dev.elifian.chaoslumen.common.runtime.post.LumenModPasses;
import dev.elifian.chaoslumen.common.runtime.post.LumenPostStack;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgram;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgramLibrary;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

public final class LumenPassChains {
    private static final String FINAL_PASS = "final";
    private static final String FINAL_PASS_LABEL = "lumen final";
    private static final String PRE_FLIP_SUFFIX = "_pre";
    private static final int[] NO_FLIPS = new int[0];
    private static final List<LumenProgramKind> GROUPS_WITH_PRE_FLIPS = List.of(LumenProgramKind.BEGIN,
            LumenProgramKind.SHADOWCOMP, LumenProgramKind.PREPARE, LumenProgramKind.DEFERRED,
            LumenProgramKind.COMPOSITE);

    private final LumenProgramLibrary library;
    private final LumenProgramControlImpl programControl;
    private final LumenEvents events;
    private final LumenTargets targets;
    private final LumenDrawUniforms drawUniforms;
    private final LumenComputeDispatch computeDispatch;
    private final LumenFullscreenPass fullscreenPass;
    private final LumenModPasses modPasses;
    private final LumenFinalOverlays finalOverlays;
    private final LumenPostStack postStack;
    private final LumenProfiler profiler;
    private final Map<LumenProgramKind, int[]> buffersFlippedBeforeGroup = new EnumMap<>(LumenProgramKind.class);

    LumenPassChains(LumenProgramLibrary library, LumenProgramControlImpl programControl, LumenEvents events,
            LumenTargets targets, LumenDrawUniforms drawUniforms, LumenComputeDispatch computeDispatch,
            LumenFullscreenPass fullscreenPass, LumenModPasses modPasses, LumenFinalOverlays finalOverlays,
            LumenPostStack postStack, LumenPassDirectives passDirectives, LumenProfiler profiler) {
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
        for (LumenProgramKind group : GROUPS_WITH_PRE_FLIPS) {
            int[] flips = passDirectives.passFlips(group.fileName() + PRE_FLIP_SUFFIX, NO_FLIPS);
            if (flips.length > 0) {
                this.buffersFlippedBeforeGroup.put(group, flips);
            }
        }
    }

    public void run(LumenProgramKind kind, LumenStage stage) {
        int groupScope = this.profiler.begin(LumenProfileKind.GROUP, kind.fileName());
        this.fullscreenPass.beginGroup();
        this.drawUniforms.writeFullscreenState();
        flipBuffersBeforeGroup(kind);
        boolean hasInsertedPasses = this.programControl.hasInsertedPasses();
        if (hasInsertedPasses) {
            this.modPasses.runInsertedAt(LumenPassPoint.stageStart(stage));
        }
        boolean isShadowComposite = kind == LumenProgramKind.SHADOWCOMP;
        for (LumenPassStep step : this.library.steps(kind)) {
            runStep(step, stage, isShadowComposite, hasInsertedPasses);
        }
        if (hasInsertedPasses) {
            this.modPasses.runInsertedAt(LumenPassPoint.stageEnd(stage));
        }
        this.fullscreenPass.endChain();
        RenderSystem.enableCull();
        this.profiler.end(groupScope);
    }

    public void runFinal() {
        int finalScope = this.profiler.begin(LumenProfileKind.PASS, FINAL_PASS);
        this.fullscreenPass.beginChain();
        this.drawUniforms.writeFullscreenState();
        boolean hasInsertedPasses = this.programControl.hasInsertedPasses();
        if (hasInsertedPasses) {
            this.modPasses.runInsertedAt(LumenPassPoint.stageStart(LumenStage.FINAL));
        }
        LumenProgram packFinalProgram = dispatchFinalComputeAndFindProgram();
        if (hasInsertedPasses) {
            this.modPasses.runInsertedAt(LumenPassPoint.before(LumenStage.FINAL, FINAL_PASS));
        }
        boolean shouldRunFinalPass = shouldRunPass(FINAL_PASS, LumenStage.FINAL);
        if (shouldRunFinalPass) {
            drawFinalPass(packFinalProgram);
        } else {
            drawFinalProgramOrSceneColor(null);
        }
        this.finalOverlays.drawOverMainTarget();
        if (shouldRunFinalPass) {
            this.events.afterPass(FINAL_PASS, LumenStage.FINAL);
        }
        if (hasInsertedPasses) {
            this.modPasses.runInsertedAt(LumenPassPoint.after(LumenStage.FINAL, FINAL_PASS));
            this.modPasses.runInsertedAt(LumenPassPoint.stageEnd(LumenStage.FINAL));
        }
        if (!LumenRuntimeManager.get().views().isRenderingView()) {
            this.postStack.applyOverMainTarget();
        }
        this.fullscreenPass.endChain();
        this.profiler.end(finalScope);
    }

    private void flipBuffersBeforeGroup(LumenProgramKind kind) {
        int[] flips = this.buffersFlippedBeforeGroup.get(kind);
        if (flips == null) {
            return;
        }
        for (int buffer : flips) {
            if (kind == LumenProgramKind.SHADOWCOMP) {
                this.targets.flipShadowColorBuffer(buffer);
            } else {
                this.targets.flipColorBuffer(buffer);
            }
        }
    }

    private void runStep(LumenPassStep step, LumenStage stage, boolean isShadowComposite, boolean hasInsertedPasses) {
        String name = step.name();
        if (hasInsertedPasses) {
            this.modPasses.runInsertedAt(LumenPassPoint.before(stage, name));
        }
        if (shouldRunPass(name, stage)) {
            int stepScope = this.profiler.begin(LumenProfileKind.PASS, name);
            runPackStepOrReplacement(step, stage, isShadowComposite);
            this.profiler.end(stepScope);
            this.events.afterPass(name, stage);
        }
        if (hasInsertedPasses) {
            this.modPasses.runInsertedAt(LumenPassPoint.after(stage, name));
        }
    }

    private boolean shouldRunPass(String name, LumenStage stage) {
        if (!this.programControl.isEnabled(name)) {
            this.events.passSkipped(name, stage, LumenPassSkipReason.DISABLED);
            return false;
        }
        if (!this.events.beforePass(name, stage)) {
            this.events.passSkipped(name, stage, LumenPassSkipReason.CANCELLED);
            return false;
        }
        return true;
    }

    private void runPackStepOrReplacement(LumenPassStep step, LumenStage stage, boolean isShadowComposite) {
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
        for (LumenProgram compute : this.library.shadowComputePrograms()) {
            int computeScope = this.profiler.begin(LumenProfileKind.COMPUTE, compute.stem());
            this.computeDispatch.dispatchShadowProgram(compute);
            this.profiler.end(computeScope);
        }
    }

    private void dispatchComputePrograms(LumenPassStep step) {
        for (LumenProgram compute : step.computePrograms()) {
            int computeScope = this.profiler.begin(LumenProfileKind.COMPUTE, compute.stem());
            this.computeDispatch.dispatchPackProgram(compute);
            this.profiler.end(computeScope);
        }
    }

    private LumenProgram dispatchFinalComputeAndFindProgram() {
        LumenProgram finalProgram = null;
        for (LumenPassStep step : this.library.steps(LumenProgramKind.FINAL)) {
            dispatchComputePrograms(step);
            if (step.hasFullscreenProgram()) {
                finalProgram = step.fullscreenProgram();
            }
        }
        return finalProgram;
    }

    private void drawFinalPass(LumenProgram packFinalProgram) {
        ActiveModPass replacement = this.programControl.replacement(FINAL_PASS);
        if (replacement == null) {
            drawFinalProgramOrSceneColor(packFinalProgram);
            return;
        }
        switch (replacement.pass().kind()) {
            case FULLSCREEN -> drawFinalProgramOrSceneColor(this.modPasses.compiledProgram(replacement.pass()));
            case SCREEN -> {
                drawFinalProgramOrSceneColor(null);
                this.modPasses.run(replacement, LumenStage.FINAL);
            }
            case COMPUTE, CALLBACK -> {
                this.modPasses.run(replacement, LumenStage.FINAL);
                drawFinalProgramOrSceneColor(null);
            }
        }
    }

    private void drawFinalProgramOrSceneColor(LumenProgram finalProgram) {
        LumenProgram.Variant variant = finalProgram == null ? null
                : finalProgram.drawVariant(LumenVertexLayouts.fullscreen());
        if (variant == null || variant.isFailed()) {
            this.fullscreenPass.presentSceneColor();
            return;
        }
        this.fullscreenPass.presentFinal(finalProgram, variant, FINAL_PASS_LABEL);
    }
}
