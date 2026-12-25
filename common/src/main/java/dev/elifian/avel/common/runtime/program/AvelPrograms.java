package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.directive.AvelAlphaTest;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.graph.AvelFramePlan;
import dev.elifian.avel.common.graph.AvelGraphShader;
import dev.elifian.avel.common.graph.AvelGraphWork;
import dev.elifian.avel.common.graph.AvelPlanStep;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.graph.AvelHostGraphIds;
import dev.elifian.avel.common.pack.graph.AvelIrisGraph;
import dev.elifian.avel.common.pack.graph.AvelIrisGraphImporter;
import dev.elifian.avel.common.pack.graph.AvelNativeGraph;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.graph.AvelDrawKey;
import dev.elifian.avel.common.runtime.graph.AvelRecentDraws;
import dev.elifian.avel.common.runtime.pack.AvelLoadingStatus.Stage;
import dev.elifian.avel.common.runtime.pack.AvelShaderWarmup;
import dev.elifian.avel.common.shader.host.AvelHostBlock;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuExecutor;
import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuPipeline;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
import org.jetbrains.annotations.Nullable;

/**
 * Programs behind the graph's shader ids: pack programs of an Iris or native pack, built-in programs and mod passes.
 * Resolves an id to its {@link AvelGraphProgram} on first use, builds warmup lists from a plan, reports each failed
 * program once, and hands programs a re-import replaced to the owner of the plan that still draws them. Render thread
 * only.
 */
public final class AvelPrograms {
    private final ChaosGpuExecutor executor;
    private final Executor background;
    private final AvelTransformCompiler compiler;
    private final AvelShaderTarget nativeTarget;
    private final AvelFamilyInjections familyInjections;
    private final AvelElementVariantSelector variantSelector;
    private final Consumer<String> problemReporter;
    private final Consumer<AvelGraphShader> programFailed;
    private final Map<String, Transformed> registered = new HashMap<>();
    private Map<String, Transformed> irisPrograms = Map.of();
    private Map<AvelGraphShader, Native> nativePrograms = Map.of();
    private final Map<AvelGraphShader, Live> live = new HashMap<>();
    /** Programs a re-import replaced or dropped, open while the plan built before it may draw them. */
    private List<AvelGraphProgram> superseded = new ArrayList<>();
    private final Set<String> reportedPrograms = new HashSet<>();
    private final Set<AvelGraphShader> failedShaders = new HashSet<>();
    private final AvelNativeHooks.HostCodes hostCodes = new AvelNativeHooks.HostCodes();

    /**
     * @param background runs the transformer and the AvelSL emitter; {@code Util.backgroundExecutor()} in the game
     * @param programFailed called once per shader whose variant failed; the runtime disables the passes it runs
     */
    public AvelPrograms(ChaosGpuExecutor executor, Executor background, AvelTransformCompiler compiler, AvelFamilyInjections familyInjections, AvelElementVariantSelector variantSelector, Consumer<String> problemReporter, Consumer<AvelGraphShader> programFailed) {
        this.executor = executor;
        this.background = background;
        this.compiler = compiler;
        this.nativeTarget = AvelNativeProgram.target(executor);
        this.familyInjections = familyInjections;
        this.variantSelector = variantSelector;
        this.problemReporter = problemReporter;
        this.programFailed = programFailed;
    }

    /** Takes the programs of an imported Iris graph; programs whose source changed are replaced. */
    public void importIris(AvelPack pack, AvelIrisGraph graph) {
        Set<Integer> bufferObjects = Set.copyOf(pack.passes().bufferObjects().keySet());
        Map<String, Transformed> programs = new HashMap<>();
        for (Map.Entry<AvelProgramSource, Map<String, String>> program : graph.samplers().entrySet()) {
            AvelProgramSource source = program.getKey();
            AvelAlphaTest alphaTest = AvelAlphaTest.directive(pack.properties().renderTargets(), source.name(), this.problemReporter);
            programs.put(AvelIrisGraphImporter.shader(source, "").program(), new Transformed(source, program.getValue(), List.of(), bufferObjects, alphaTest));
        }
        this.irisPrograms = programs;
        this.replaceChanged();
    }

    /**
     * Takes the programs of a loaded native graph; a scene program relinks for each vertex format it draws.
     *
     * @param hostBlocks uniform blocks the programs may declare; frame resources hold their buffers under the block names
     */
    public void importNative(AvelNativeGraph graph, List<AvelHostBlock> hostBlocks) {
        Map<AvelGraphShader, Native> programs = new HashMap<>();
        for (Map.Entry<AvelGraphShader, List<AvelLinkedShader>> program : graph.programs().entrySet()) programs.put(program.getKey(), new Native(program.getValue(), graph.modules(), graph.specialization(), hostBlocks));
        this.nativePrograms = programs;
        this.replaceChanged();
    }

    /**
     * Registers a built-in or mod program under its id; every variant of the id shares it.
     *
     * @param samplers graph resource id or host texture name of each sampler the source declares
     * @param colorOutputs resource ids its fragment outputs write in location order; empty to derive them from its draw buffers
     */
    public void register(AvelGraphShader shader, AvelProgramSource source, Map<String, String> samplers, List<String> colorOutputs) {
        this.registered.put(shader.program(), new Transformed(source, Map.copyOf(samplers), List.copyOf(colorOutputs), Set.of(), null));
        this.replaceChanged();
    }

    public void unregister(AvelGraphShader shader) {
        if (this.registered.remove(shader.program()) != null) this.replaceChanged();
    }

    /**
     * Program behind a shader id of the plan, or null for {@link AvelIrisGraphImporter#HOST_SHADER}, whose draws keep the
     * host's own program.
     *
     * @throws IllegalArgumentException for an id no pack, built-in or mod program has
     */
    public @Nullable AvelGraphProgram program(AvelGraphShader shader) {
        if (shader.equals(AvelIrisGraphImporter.HOST_SHADER)) return null;
        return this.live(shader);
    }

    /**
     * Compiles the plan needs before it draws element set: the pass programs, and a draw variant for every known key a
     * scene draw takes, with the active family injections. Variants for injection selections the frame may switch to
     * follow as deferred compiles.
     */
    public AvelShaderWarmup warmup(AvelFramePlan plan, Collection<AvelDrawKey> keys, int elementSet) {
        AvelShaderWarmup.Builder warmup = new AvelShaderWarmup.Builder();
        Set<AvelPendingVariant> collected = Collections.newSetFromMap(new IdentityHashMap<>());
        for (AvelPlanStep step : plan.steps()) {
            if (!(step instanceof AvelPlanStep.Run run)) continue;
            AvelGraphWork work = run.node().work();
            if (work instanceof AvelGraphWork.Fullscreen fullscreen) {
                AvelWarmableProgram program = this.live(fullscreen.shader());
                add(warmup, collected, stage(program, Stage.LIGHTING), program.passVariant(elementSet), false);
            } else if (work instanceof AvelGraphWork.Compute compute) {
                AvelWarmableProgram program = this.live(compute.shader());
                add(warmup, collected, Stage.COMPUTE, program.passVariant(elementSet), false);
            } else if (work instanceof AvelGraphWork.SceneDraw draw) {
                this.addSceneDraws(warmup, collected, draw, keys, elementSet);
            }
        }
        return warmup.build();
    }

    /**
     * The variants the plan's first frame draws, linked or not: its fullscreen and compute passes, and its scene draws of
     * the keys the scene drew lately with the active family injections. The caller finishes them before the plan swaps in.
     */
    public List<AvelPendingVariant> firstFrameVariants(AvelFramePlan plan, int elementSet) {
        Set<AvelPendingVariant> variants = Collections.newSetFromMap(new IdentityHashMap<>());
        List<AvelDrawKey> mainKeys = AvelRecentDraws.keys(false);
        List<AvelDrawKey> shadowKeys = AvelRecentDraws.keys(true);
        for (AvelPlanStep step : plan.steps()) {
            if (!(step instanceof AvelPlanStep.Run run)) continue;
            AvelGraphWork work = run.node().work();
            if (work instanceof AvelGraphWork.Fullscreen fullscreen) {
                variants.add(this.live(fullscreen.shader()).passVariant(elementSet));
            } else if (work instanceof AvelGraphWork.Compute compute) {
                variants.add(this.live(compute.shader()).passVariant(elementSet));
            } else if (work instanceof AvelGraphWork.SceneDraw draw) {
                boolean isShadow = draw.view().equals(AvelHostGraphIds.SHADOW);
                for (AvelDrawKey key : isShadow ? shadowKeys : mainKeys) {
                    if (!draw.filter().geometry().contains(key.geometry())) continue;
                    AvelGraphShader shader = draw.shaderFor(key.geometry());
                    if (shader == null || shader.equals(AvelIrisGraphImporter.HOST_SHADER)) continue;
                    variants.add(this.live(shader).drawVariant(key, elementSet, isShadow, this.familyInjections.get(key.family(), isShadow)));
                }
            }
        }
        return List.copyOf(variants);
    }

    AvelNativeHooks.HostCodes hostCodes() {
        return this.hostCodes;
    }

    /**
     * Hands over the programs replaced since the last call. The caller has just built a plan from the current programs;
     * it closes these together with the plan before it, the last one that draws them.
     */
    public List<AvelGraphProgram> takeSuperseded() {
        List<AvelGraphProgram> taken = this.superseded;
        this.superseded = new ArrayList<>();
        return taken;
    }

    public void close() {
        for (AvelGraphProgram program : this.superseded) program.close();
        for (Live program : this.live.values()) program.program().close();
        this.superseded.clear();
        this.live.clear();
    }

    /** Reports a failed variant; a superseded program's failure says nothing about the program that took its id. */
    void failed(AvelGraphProgram program, String report) {
        AvelGraphShader shader = program.shader();
        Live current = this.live.get(shader);
        if (current == null || current.program() != program) return;
        if (this.reportedPrograms.add(shader.program())) this.problemReporter.accept(report);
        if (this.failedShaders.add(shader)) this.programFailed.accept(shader);
    }

    private void addSceneDraws(AvelShaderWarmup.Builder warmup, Set<AvelPendingVariant> collected, AvelGraphWork.SceneDraw draw, Collection<AvelDrawKey> keys, int elementSet) {
        boolean isShadow = draw.view().equals(AvelHostGraphIds.SHADOW);
        for (AvelDrawKey key : keys) {
            if (!draw.filter().geometry().contains(key.geometry())) continue;
            AvelGraphShader shader = draw.shaderFor(key.geometry());
            if (shader == null || shader.equals(AvelIrisGraphImporter.HOST_SHADER)) continue;
            AvelWarmableProgram program = this.live(shader);
            Stage stage = stage(program, isShadow ? Stage.SHADOWS : Stage.TERRAIN);
            add(warmup, collected, stage, program.drawVariant(key, elementSet, isShadow, this.familyInjections.get(key.family(), isShadow)), false);
            for (List<AvelShaderInjection> selection : this.familyInjections.selections(key.family(), isShadow)) {
                if (!this.familyInjections.isActiveSelection(key.family(), isShadow, selection)) add(warmup, collected, stage, program.drawVariant(key, elementSet, isShadow, selection), true);
            }
        }
    }

    private static void add(AvelShaderWarmup.Builder warmup, Set<AvelPendingVariant> collected, Stage stage, AvelPendingVariant variant, boolean isDeferred) {
        if (!collected.add(variant)) return;
        if (isDeferred) warmup.addDeferred(stage, variant::start);
        else warmup.add(stage, variant::start);
    }

    private static Stage stage(AvelWarmableProgram program, Stage nativeStage) {
        return program instanceof AvelTransformedProgram transformed ? AvelShaderWarmup.stageOf(transformed.kind()) : nativeStage;
    }

    private AvelWarmableProgram live(AvelGraphShader shader) {
        Live known = this.live.get(shader);
        if (known != null) return known.program();
        Spec spec = this.spec(shader);
        if (spec == null) throw new IllegalArgumentException("No program for shader " + shader);
        AvelWarmableProgram program = this.create(shader, spec);
        this.live.put(shader, new Live(spec, program));
        return program;
    }

    private @Nullable Spec spec(AvelGraphShader shader) {
        Native nativeProgram = this.nativePrograms.get(shader);
        if (nativeProgram != null) return nativeProgram;
        Transformed registeredProgram = this.registered.get(shader.program());
        return registeredProgram != null ? registeredProgram : this.irisPrograms.get(shader.program());
    }

    private AvelWarmableProgram create(AvelGraphShader shader, Spec spec) {
        if (spec instanceof Native nativeProgram) return new AvelNativeProgram(shader, nativeProgram.stages(), nativeProgram.modules(), nativeProgram.specialization(), this.variantSelector.overridesBySet(), this.nativeTarget, nativeProgram.hostBlocks(), this.familyInjections, this.compiler.writesSwayMotion(), this.executor, this.background, this.compiler.dump(), this);
        Transformed transformed = (Transformed) spec;
        AvelProgramSource[] sourcesBySet = this.variantSelector.sourcesBySet(transformed.source());
        return new AvelTransformedProgram(shader, transformed.source(), sourcesBySet, transformed.samplers(), transformed.colorOutputs(), transformed.bufferObjects(), transformed.alphaTest(), this.compiler, this.familyInjections, this);
    }

    /** Swaps every created program whose source is gone or changed; the plan that runs draws the old one until the next plan. */
    private void replaceChanged() {
        Iterator<Map.Entry<AvelGraphShader, Live>> programs = this.live.entrySet().iterator();
        while (programs.hasNext()) {
            Map.Entry<AvelGraphShader, Live> program = programs.next();
            AvelGraphShader shader = program.getKey();
            Spec spec = this.spec(shader);
            if (spec != null && spec.equals(program.getValue().spec())) continue;
            this.failedShaders.remove(shader);
            this.reportedPrograms.remove(shader.program());
            this.superseded.add(program.getValue().program());
            if (spec == null) programs.remove();
            else program.setValue(new Live(spec, this.create(shader, spec)));
        }
    }

    private sealed interface Spec permits Transformed, Native {
    }

    private record Transformed(AvelProgramSource source, Map<String, String> samplers, List<String> colorOutputs, Set<Integer> bufferObjects, @Nullable AvelAlphaTest alphaTest) implements Spec {
    }

    private record Native(List<AvelLinkedShader> stages, List<AvelShaderModule> modules, AvelShaderSpecialization specialization, List<AvelHostBlock> hostBlocks) implements Spec {
    }

    private record Live(Spec spec, AvelWarmableProgram program) {
    }
}
