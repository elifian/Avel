package dev.elifian.chaoslumen.common.runtime.post;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.pass.LumenModPass;
import dev.elifian.chaoslumen.common.api.pass.LumenModTarget;
import dev.elifian.chaoslumen.common.api.pass.LumenPassPoint;
import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.profiler.LumenProfileKind;
import dev.elifian.chaoslumen.common.profiler.LumenProfiler;
import dev.elifian.chaoslumen.common.runtime.LumenGpuCapabilities;
import dev.elifian.chaoslumen.common.runtime.control.LumenEvents;
import dev.elifian.chaoslumen.common.runtime.control.LumenProgramControlImpl.ActiveModPass;
import dev.elifian.chaoslumen.common.runtime.control.LumenProgramControlImpl;
import dev.elifian.chaoslumen.common.runtime.draw.LumenDrawUniforms;
import dev.elifian.chaoslumen.common.runtime.effect.LumenScreenCopy;
import dev.elifian.chaoslumen.common.runtime.frame.LumenMainTargetRedirect;
import dev.elifian.chaoslumen.common.runtime.pass.LumenComputeDispatch;
import dev.elifian.chaoslumen.common.runtime.pass.LumenFullscreenPass;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgram;
import dev.elifian.chaoslumen.common.runtime.program.LumenProgramLibrary;
import dev.elifian.chaoslumen.common.runtime.texture.target.LumenTargets;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.Consumer;
import java.util.stream.IntStream;

public final class LumenModPasses {
    private final ChaosGpuExecutor executor;
    private final LumenTargets targets;
    private final LumenProgramLibrary library;
    private final LumenProgramControlImpl programControl;
    private final LumenEvents events;
    private final LumenFullscreenPass fullscreenPass;
    private final LumenComputeDispatch computeDispatch;
    private final LumenDrawUniforms drawUniforms;
    private final LumenMainTargetRedirect mainTarget;
    private final LumenScreenCopy screenCopy;
    private final LumenModPassContext callbackContext;
    private final Consumer<String> problemReporter;
    private final LumenProfiler profiler;
    private final boolean hasComputeShaders;
    private final Map<LumenModPass, LumenProgram> programsByPass = new IdentityHashMap<>();
    private final Set<String> failedPassIds = new HashSet<>();
    private final ChaosGpuHostState hostStateBeforeCallback = new ChaosGpuHostState();

    public LumenModPasses(ChaosGpuExecutor executor, LumenTargets targets, LumenProgramLibrary library,
            LumenProgramControlImpl programControl, LumenEvents events, LumenFullscreenPass fullscreenPass,
            LumenComputeDispatch computeDispatch, LumenDrawUniforms drawUniforms, LumenMainTargetRedirect mainTarget,
            LumenScreenCopy screenCopy, LumenModPassContext callbackContext, Consumer<String> problemReporter,
            LumenProfiler profiler) {
        this.executor = executor;
        this.targets = targets;
        this.library = library;
        this.programControl = programControl;
        this.events = events;
        this.fullscreenPass = fullscreenPass;
        this.computeDispatch = computeDispatch;
        this.drawUniforms = drawUniforms;
        this.mainTarget = mainTarget;
        this.screenCopy = screenCopy;
        this.callbackContext = callbackContext;
        this.problemReporter = problemReporter;
        this.profiler = profiler;
        this.hasComputeShaders = LumenGpuCapabilities.hasComputeShaders(executor);
    }

    public void runInsertedAt(LumenPassPoint point) {
        for (ActiveModPass active : this.programControl.passes(point)) {
            String passId = active.pass().id();
            if (this.events.beforePass(passId, point.stage())) {
                run(active, point.stage());
                this.events.afterPass(passId, point.stage());
            }
        }
    }

    public void run(ActiveModPass active, LumenStage stage) {
        LumenModPass pass = active.pass();
        if (this.failedPassIds.contains(pass.id())) {
            return;
        }
        int modPassScope = this.profiler.begin(LumenProfileKind.EXTERNAL, pass.id());
        switch (pass.kind()) {
            case FULLSCREEN -> renderFullscreen(pass);
            case SCREEN -> renderOverScreen(pass);
            case COMPUTE -> dispatchCompute(pass);
            case CALLBACK -> runCallback(active, stage);
        }
        this.profiler.end(modPassScope);
    }

    void runOffscreen(LumenModPass pass) {
        if (pass.kind() == LumenModPass.Kind.COMPUTE) {
            dispatchCompute(pass);
        } else {
            renderFullscreen(pass);
        }
    }

    public LumenProgram compiledProgram(LumenModPass pass) {
        if (!this.library.hasDimension() || this.failedPassIds.contains(pass.id())) {
            return null;
        }
        LumenProgram program = this.programsByPass.get(pass);
        if (program == null || !program.source().dimension().equals(this.library.dimension())) {
            program = this.library.syntheticProgram(programKind(pass), shaderStages(pass));
            this.programsByPass.put(pass, program);
        }
        if (compiledVariant(pass, program).isFailed()) {
            disable(pass, "compile failed");
            return null;
        }
        return program;
    }

    private void renderFullscreen(LumenModPass pass) {
        LumenProgram program = compiledProgram(pass);
        if (program == null) {
            return;
        }
        List<LumenModTarget> modTargets = pass.targets();
        if (modTargets.isEmpty()) {
            this.fullscreenPass.render(program, false);
        } else {
            ChaosGpuTexture[] colors = new ChaosGpuTexture[modTargets.size()];
            for (int i = 0; i < colors.length; i++) {
                colors[i] = this.targets.modTarget(modTargets.get(i).name());
            }
            this.fullscreenPass.renderToTextures(program, compiledVariant(pass, program), colors, pass.id());
        }
        this.drawUniforms.writeFullscreenState();
    }

    private void renderOverScreen(LumenModPass pass) {
        LumenProgram program = compiledProgram(pass);
        if (program == null) {
            return;
        }
        this.screenCopy.copyMainTarget();
        this.fullscreenPass.renderUnblendedToMainTarget(program, compiledVariant(pass, program), pass.id());
        this.screenCopy.stopSampling();
        this.drawUniforms.writeFullscreenState();
    }

    private void dispatchCompute(LumenModPass pass) {
        if (!this.hasComputeShaders) {
            disable(pass, "this GPU has no compute shaders");
            return;
        }
        LumenProgram program = compiledProgram(pass);
        if (program == null) {
            return;
        }
        int[] workGroups = pass.workGroups();
        if (workGroups != null) {
            this.computeDispatch.dispatchFixed(program, workGroups);
            return;
        }
        int[] localSize = pass.localSize();
        this.computeDispatch.dispatchPerPixel(program, localSize[0], localSize[1]);
    }

    private void runCallback(ActiveModPass active, LumenStage stage) {
        LumenModPass pass = active.pass();
        this.callbackContext.pointAt(pass.id(), stage, active.weight());
        this.executor.captureHostState(this.hostStateBeforeCallback, ChaosGpuHostState.ALL);
        try {
            RenderSystem.viewport(0, 0, this.targets.width(), this.targets.height());
            pass.callback().run(this.callbackContext);
        } catch (RuntimeException exception) {
            disable(pass, exception.toString());
            ChaosLumen.LOGGER.error("Mod pass {} of {} failed", pass.id(), active.owner(), exception);
        } finally {
            this.executor.restoreHostState(this.hostStateBeforeCallback);
            this.mainTarget.restoreMainTarget();
        }
    }

    private static LumenProgram.Variant compiledVariant(LumenModPass pass, LumenProgram program) {
        if (pass.kind() == LumenModPass.Kind.COMPUTE) {
            return program.computeVariant();
        }
        return program.drawVariant(LumenVertexLayouts.fullscreen());
    }

    private static LumenProgramKind programKind(LumenModPass pass) {
        return pass.kind() == LumenModPass.Kind.SCREEN ? LumenProgramKind.FINAL : LumenProgramKind.COMPOSITE;
    }

    private static Map<LumenShaderStage, String> shaderStages(LumenModPass pass) {
        Map<LumenShaderStage, String> stages = new EnumMap<>(LumenShaderStage.class);
        if (pass.kind() == LumenModPass.Kind.COMPUTE) {
            stages.put(LumenShaderStage.COMPUTE, pass.source());
            return stages;
        }
        stages.put(LumenShaderStage.VERTEX, pass.vertexSource());
        String fragment = pass.source();
        if (pass.kind() == LumenModPass.Kind.FULLSCREEN) {
            int[] drawBuffers = pass.targets().isEmpty() ? pass.drawBuffers()
                    : IntStream.range(0, pass.targets().size()).toArray();
            fragment += renderTargetsDirective(drawBuffers);
        }
        stages.put(LumenShaderStage.FRAGMENT, fragment);
        return stages;
    }

    private static String renderTargetsDirective(int[] drawBuffers) {
        StringJoiner bufferList = new StringJoiner(",", "\n/* RENDERTARGETS: ", " */\n");
        for (int buffer : drawBuffers) {
            bufferList.add(Integer.toString(buffer));
        }
        return bufferList.toString();
    }

    private void disable(LumenModPass pass, String reason) {
        if (this.failedPassIds.add(pass.id())) {
            this.problemReporter.accept("Mod pass " + pass.id() + " disabled: " + reason);
        }
    }
}
