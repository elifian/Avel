package dev.elifian.avel.common.runtime.post;

//#if MC < 26.3
import com.mojang.blaze3d.systems.RenderSystem;
import dev.elifian.avel.common.Avel;
//#endif
import dev.elifian.avel.common.api.pass.AvelModPass;
import dev.elifian.avel.common.api.pass.AvelModTarget;
import dev.elifian.avel.common.api.pass.AvelPassPoint;
import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.profiler.AvelProfileKind;
import dev.elifian.avel.common.profiler.AvelProfiler;
import dev.elifian.avel.common.runtime.AvelGpuCapabilities;
import dev.elifian.avel.common.runtime.control.AvelEvents;
import dev.elifian.avel.common.runtime.control.AvelProgramControlImpl;
import dev.elifian.avel.common.runtime.control.AvelProgramControlImpl.ActiveModPass;
import dev.elifian.avel.common.runtime.draw.AvelDrawUniforms;
import dev.elifian.avel.common.runtime.effect.AvelScreenCopy;
//#if MC < 26.3
import dev.elifian.avel.common.runtime.frame.AvelMainTargetRedirect;
//#endif
import dev.elifian.avel.common.runtime.pass.AvelComputeDispatch;
import dev.elifian.avel.common.runtime.pass.AvelFullscreenPass;
import dev.elifian.avel.common.runtime.program.AvelProgram;
import dev.elifian.avel.common.runtime.program.AvelProgramLibrary;
import dev.elifian.avel.common.runtime.texture.target.AvelTargets;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
//#if MC < 26.3
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuHostState;
//#endif
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.function.Consumer;
import java.util.stream.IntStream;

public final class AvelModPasses {
    private final ChaosGpuExecutor executor;
    private final AvelTargets targets;
    private final AvelProgramLibrary library;
    private final AvelProgramControlImpl programControl;
    private final AvelEvents events;
    private final AvelFullscreenPass fullscreenPass;
    private final AvelComputeDispatch computeDispatch;
    private final AvelDrawUniforms drawUniforms;
    //#if MC < 26.3
    private final AvelMainTargetRedirect mainTarget;
    //#endif
    private final AvelScreenCopy screenCopy;
    //#if MC < 26.3
    private final AvelModPassContext callbackContext;
    //#endif
    private final Consumer<String> problemReporter;
    private final AvelProfiler profiler;
    private final boolean hasComputeShaders;
    private final Map<AvelModPass, AvelProgram> programsByPass = new IdentityHashMap<>();
    private final Set<String> failedPassIds = new HashSet<>();
    //#if MC < 26.3
    private final ChaosGpuHostState hostStateBeforeCallback = new ChaosGpuHostState();
    //#endif

    //#if MC >= 26.3
    //$$ public AvelModPasses(ChaosGpuExecutor executor, AvelTargets targets, AvelProgramLibrary library, AvelProgramControlImpl programControl, AvelEvents events, AvelFullscreenPass fullscreenPass, AvelComputeDispatch computeDispatch, AvelDrawUniforms drawUniforms, AvelScreenCopy screenCopy, Consumer<String> problemReporter, AvelProfiler profiler) {
    //#else
    public AvelModPasses(ChaosGpuExecutor executor, AvelTargets targets, AvelProgramLibrary library, AvelProgramControlImpl programControl, AvelEvents events, AvelFullscreenPass fullscreenPass, AvelComputeDispatch computeDispatch, AvelDrawUniforms drawUniforms, AvelMainTargetRedirect mainTarget, AvelScreenCopy screenCopy, AvelModPassContext callbackContext, Consumer<String> problemReporter, AvelProfiler profiler) {
    //#endif
        this.executor = executor;
        this.targets = targets;
        this.library = library;
        this.programControl = programControl;
        this.events = events;
        this.fullscreenPass = fullscreenPass;
        this.computeDispatch = computeDispatch;
        this.drawUniforms = drawUniforms;
        //#if MC < 26.3
        this.mainTarget = mainTarget;
        //#endif
        this.screenCopy = screenCopy;
        //#if MC < 26.3
        this.callbackContext = callbackContext;
        //#endif
        this.problemReporter = problemReporter;
        this.profiler = profiler;
        this.hasComputeShaders = AvelGpuCapabilities.hasComputeShaders(executor);
    }

    public void runInsertedAt(AvelPassPoint point) {
        for (ActiveModPass active : this.programControl.passes(point)) {
            String passId = active.pass().id();
            if (this.events.beforePass(passId, point.stage())) {
                run(active, point.stage());
                this.events.afterPass(passId, point.stage());
            }
        }
    }

    public void run(ActiveModPass active, AvelStage stage) {
        AvelModPass pass = active.pass();
        if (this.failedPassIds.contains(pass.id())) {
            return;
        }
        int modPassScope = this.profiler.begin(AvelProfileKind.EXTERNAL, pass.id());
        switch (pass.kind()) {
            case FULLSCREEN -> renderFullscreen(pass);
            case SCREEN -> renderOverScreen(pass);
            case COMPUTE -> dispatchCompute(pass);
            case CALLBACK -> runCallback(active, stage);
        }
        this.profiler.end(modPassScope);
    }

    void runOffscreen(AvelModPass pass) {
        if (pass.kind() == AvelModPass.Kind.COMPUTE) {
            dispatchCompute(pass);
        } else {
            renderFullscreen(pass);
        }
    }

    public AvelProgram compiledProgram(AvelModPass pass) {
        if (!this.library.hasDimension() || this.failedPassIds.contains(pass.id())) {
            return null;
        }
        AvelProgram program = this.programsByPass.get(pass);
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

    private void renderFullscreen(AvelModPass pass) {
        AvelProgram program = compiledProgram(pass);
        if (program == null) {
            return;
        }
        List<AvelModTarget> modTargets = pass.targets();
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

    private void renderOverScreen(AvelModPass pass) {
        AvelProgram program = compiledProgram(pass);
        if (program == null) {
            return;
        }
        this.screenCopy.copyMainTarget();
        this.fullscreenPass.renderUnblendedToMainTarget(program, compiledVariant(pass, program), pass.id());
        this.screenCopy.stopSampling();
        this.drawUniforms.writeFullscreenState();
    }

    private void dispatchCompute(AvelModPass pass) {
        if (!this.hasComputeShaders) {
            disable(pass, "this GPU has no compute shaders");
            return;
        }
        AvelProgram program = compiledProgram(pass);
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

    private void runCallback(ActiveModPass active, AvelStage stage) {
        AvelModPass pass = active.pass();
        //#if MC >= 26.3
        //$$ disable(pass, "callback passes receive OpenGL object ids, which this renderer does not have");
        //#else
        this.callbackContext.pointAt(pass.id(), stage, active.weight());
        this.executor.captureHostState(this.hostStateBeforeCallback, ChaosGpuHostState.ALL);
        try {
            RenderSystem.viewport(0, 0, this.targets.width(), this.targets.height());
            pass.callback().run(this.callbackContext);
        } catch (RuntimeException exception) {
            disable(pass, exception.toString());
            Avel.LOGGER.error("Mod pass {} of {} failed", pass.id(), active.owner(), exception);
        } finally {
            this.executor.restoreHostState(this.hostStateBeforeCallback);
            this.mainTarget.restoreMainTarget();
        }
        //#endif
    }

    private static AvelProgram.Variant compiledVariant(AvelModPass pass, AvelProgram program) {
        if (pass.kind() == AvelModPass.Kind.COMPUTE) return program.computeVariant();
        return program.drawVariant(AvelVertexLayouts.fullscreen());
    }

    private static AvelProgramKind programKind(AvelModPass pass) {
        return pass.kind() == AvelModPass.Kind.SCREEN ? AvelProgramKind.FINAL : AvelProgramKind.COMPOSITE;
    }

    private static Map<AvelShaderStage, String> shaderStages(AvelModPass pass) {
        Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
        if (pass.kind() == AvelModPass.Kind.COMPUTE) {
            stages.put(AvelShaderStage.COMPUTE, pass.source());
            return stages;
        }
        stages.put(AvelShaderStage.VERTEX, pass.vertexSource());
        String fragment = pass.source();
        if (pass.kind() == AvelModPass.Kind.FULLSCREEN) {
            int[] drawBuffers = pass.targets().isEmpty() ? pass.drawBuffers() : IntStream.range(0, pass.targets().size()).toArray();
            fragment += renderTargetsDirective(drawBuffers);
        }
        stages.put(AvelShaderStage.FRAGMENT, fragment);
        return stages;
    }

    private static String renderTargetsDirective(int[] drawBuffers) {
        StringJoiner bufferList = new StringJoiner(",", "\n/* RENDERTARGETS: ", " */\n");
        for (int buffer : drawBuffers) {
            bufferList.add(Integer.toString(buffer));
        }
        return bufferList.toString();
    }

    private void disable(AvelModPass pass, String reason) {
        if (this.failedPassIds.add(pass.id())) {
            this.problemReporter.accept("Mod pass " + pass.id() + " disabled: " + reason);
        }
    }
}
