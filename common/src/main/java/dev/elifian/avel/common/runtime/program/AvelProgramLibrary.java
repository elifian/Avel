package dev.elifian.avel.common.runtime.program;

import dev.elifian.avel.common.api.pass.AvelStage;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayout;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.program.AvelAddonPrograms;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramId;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelProgramSource;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.pack.properties.directive.AvelAlphaTest;
import dev.elifian.avel.common.pack.properties.directive.AvelParticleOrdering;
import dev.elifian.avel.common.runtime.control.AvelEvents;
import dev.elifian.avel.common.runtime.control.override.AvelFamilyInjections;
import dev.elifian.avel.common.runtime.draw.AvelGbufferBinding;
import dev.elifian.avel.common.runtime.material.id.AvelVanillaShaderMap;
import dev.elifian.avel.common.runtime.pack.AvelShaderWarmup;
import dev.elifian.avel.common.runtime.pass.AvelPassStates;
import dev.elifian.avel.common.runtime.pass.AvelPassStep;
import dev.elifian.avel.common.world.AvelRuntime.TerrainLayer;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.regex.Pattern;
import net.minecraft.resources.ResourceLocation;

public final class AvelProgramLibrary {
    private static final List<AvelProgramKind> SHADOW_KINDS = List.of(AvelProgramKind.SHADOW, AvelProgramKind.SHADOW_SOLID, AvelProgramKind.SHADOW_CUTOUT, AvelProgramKind.SHADOW_WATER);
    private static final Map<AvelProgramKind, AvelStage> PASS_STAGES_IN_EXECUTION_ORDER = passStagesInExecutionOrder();

    private final AvelPack pack;
    private final AvelProgramCompiler compiler;
    private final AvelGbufferBinding gbufferBinding;
    private final AvelFamilyInjections familyInjections;
    private final Consumer<String> problemReporter;
    private final AvelElementVariantSelector variantSelector;
    private final List<AvelProgram> createdPrograms = new ArrayList<>();
    private final Map<AvelProgramSource, AvelProgram> plainPrograms = new IdentityHashMap<>();
    private final Map<AvelProgramSource, Map<List<AvelShaderInjection>, AvelProgram>> injectedPrograms = new IdentityHashMap<>();
    private final Map<AvelProgramKind, AvelProgram> resolvedPrograms = new EnumMap<>(AvelProgramKind.class);
    private final Map<AvelProgramKind, AvelProgram> terrainPrograms = new EnumMap<>(AvelProgramKind.class);
    private final Map<String, AvelProgram> addonPrograms = new HashMap<>();
    private final Map<String, Boolean> addonComposition = new HashMap<>();
    private final Map<AvelProgramKind, List<AvelPassStep>> stepsByKind = new EnumMap<>(AvelProgramKind.class);
    private List<AvelProgram> shadowComputePrograms;
    private ResourceLocation dimensionId;
    private ResourceLocation referenceDimensionId;
    private AvelDimension dimension;
    private AvelParticleOrdering particleOrdering;
    private boolean isShadowPassKnown;
    private boolean hasShadowPass;

    public AvelProgramLibrary(AvelPack pack, AvelProgramCompiler compiler, AvelGbufferBinding gbufferBinding, AvelFamilyInjections familyInjections, Consumer<String> problemReporter, AvelElementVariantSelector variantSelector) {
        this.pack = pack;
        this.compiler = compiler;
        this.gbufferBinding = gbufferBinding;
        this.familyInjections = familyInjections;
        this.problemReporter = problemReporter;
        this.variantSelector = variantSelector;
    }

    public void selectInjectionsForFrame() {
        if (this.familyInjections.selectForFrame()) {
            this.terrainPrograms.clear();
            this.addonPrograms.clear();
        }
    }

    public void selectElementVariantsForFrame(AvelEvents events) {
        int previousSet = this.variantSelector.currentSet();
        if (this.variantSelector.selectForFrame()) {
            events.elementVariantSwitched(this.variantSelector.optionsOf(previousSet), this.variantSelector.optionsOf(this.variantSelector.currentSet()));
        }
    }

    public String dimensionFolder() {
        return this.dimension == null ? "" : this.dimension.folder();
    }

    public boolean selectDimension(ResourceLocation levelDimension, ResourceLocation referenceDimension, ResourceLocation dimensionEffects) {
        if (levelDimension.equals(this.dimensionId) && Objects.equals(referenceDimension, this.referenceDimensionId)) {
            return false;
        }
        this.dimensionId = levelDimension;
        this.referenceDimensionId = referenceDimension;
        AvelDimension packDimension = this.pack.dimensionFor(levelDimension.toString(), referenceDimension == null ? null : referenceDimension.toString(), dimensionEffects.toString());
        if (packDimension.equals(this.dimension)) return false;
        this.dimension = packDimension;
        this.resolvedPrograms.clear();
        this.terrainPrograms.clear();
        this.addonPrograms.clear();
        this.addonComposition.clear();
        this.stepsByKind.clear();
        this.shadowComputePrograms = null;
        this.isShadowPassKnown = false;
        this.particleOrdering = AvelParticleOrdering.resolve(this.pack.properties().flags(), hasDeferredDrawPrograms());
        return true;
    }

    public boolean hasDimension() {
        return this.dimension != null;
    }

    public AvelDimension dimension() {
        return this.dimension;
    }

    public AvelParticleOrdering particleOrdering() {
        return this.particleOrdering;
    }

    public AvelProgram resolve(AvelProgramKind kind) {
        if (this.dimension == null) return null;
        if (this.resolvedPrograms.containsKey(kind)) return this.resolvedPrograms.get(kind);
        AvelProgram program = drawProgram(this.pack.resolve(this.dimension, kind), List.of());
        this.resolvedPrograms.put(kind, program);
        return program;
    }

    public AvelProgram program(AvelProgramKind kind, List<AvelShaderInjection> injections) {
        if (injections.isEmpty()) return resolve(kind);
        if (this.dimension == null) return null;
        return drawProgram(this.pack.resolve(this.dimension, kind), injections);
    }

    public AvelProgram terrainProgram(TerrainLayer layer, boolean isShadowPass) {
        return terrainProgram(terrainProgramKind(layer, isShadowPass));
    }

    public void collectTerrainCompilations(AvelShaderWarmup.Builder warmup, AvelVertexLayout layout) {
        for (TerrainLayer layer : TerrainLayer.values()) {
            addTerrainDraws(warmup, layout, terrainProgramKind(layer, false), layer);
            if (hasShadowPass()) addTerrainDraws(warmup, layout, terrainProgramKind(layer, true), layer);
        }
    }

    public static AvelAlphaTest terrainAlphaTest(AvelProgram program, TerrainLayer layer) {
        AvelAlphaTest packAlphaTest = program.alphaTest();
        if (packAlphaTest != null) return packAlphaTest;
        boolean isCutoutLayer = layer == TerrainLayer.CUTOUT || layer == TerrainLayer.CUTOUT_MIPPED;
        return isCutoutLayer ? AvelAlphaTest.CUTOUT : AvelAlphaTest.OFF;
    }

    private void addTerrainDraws(AvelShaderWarmup.Builder warmup, AvelVertexLayout layout, AvelProgramKind kind, TerrainLayer layer) {
        if (this.dimension == null) return;
        AvelProgramFamily family = AvelVanillaShaderMap.family(kind);
        for (List<AvelShaderInjection> injections : this.familyInjections.selections(family, kind.isShadow())) {
            AvelProgram program = program(kind, injections);
            if (program == null) continue;
            boolean isAlphaTested = terrainAlphaTest(program, layer).canDiscard();
            if (this.familyInjections.isActiveSelection(family, kind.isShadow(), injections)) {
                warmup.addDraw(program, layout, isAlphaTested);
            } else {
                warmup.addDeferredDraw(program, layout, isAlphaTested);
            }
        }
    }

    public AvelProgram syntheticProgram(AvelProgramKind kind, Map<AvelShaderStage, String> stages) {
        return programFor(AvelProgramSource.synthetic(this.dimension, kind, stages), List.of());
    }

    public boolean hasShadowPass() {
        if (!this.isShadowPassKnown) {
            this.hasShadowPass = findShadowPass();
            this.isShadowPassKnown = this.dimension != null;
        }
        return this.hasShadowPass;
    }

    private boolean findShadowPass() {
        if (!this.pack.properties().flag("shadow.enabled", true)) return false;
        for (AvelProgramKind kind : SHADOW_KINDS) {
            if (resolve(kind) != null) return true;
        }
        return false;
    }

    public List<AvelPassStep> steps(AvelProgramKind kind) {
        List<AvelPassStep> steps = this.stepsByKind.get(kind);
        if (steps == null) {
            steps = this.dimension == null ? List.of() : collectSteps(kind);
            this.stepsByKind.put(kind, steps);
        }
        return steps;
    }

    public List<AvelProgram> shadowComputePrograms() {
        if (this.shadowComputePrograms == null) this.shadowComputePrograms = collectShadowComputePrograms();
        return this.shadowComputePrograms;
    }

    public Map<String, AvelStage> passesInExecutionOrder() {
        Map<String, AvelStage> passes = new LinkedHashMap<>();
        for (Map.Entry<AvelProgramKind, AvelStage> pass : PASS_STAGES_IN_EXECUTION_ORDER.entrySet()) {
            addPasses(passes, pass.getKey(), pass.getValue());
        }
        return passes;
    }

    public void collectPassCompilations(AvelShaderWarmup.Builder warmup) {
        for (AvelProgramKind kind : PASS_STAGES_IN_EXECUTION_ORDER.keySet()) {
            for (AvelPassStep step : steps(kind)) {
                if (step.hasFullscreenProgram()) {
                    warmup.addDraw(step.fullscreenProgram(), AvelVertexLayouts.fullscreen());
                }
                step.computePrograms().forEach(warmup::addCompute);
            }
        }
        if (hasShadowPass()) shadowComputePrograms().forEach(warmup::addCompute);
    }

    public void close() {
        for (AvelProgram program : this.createdPrograms) program.close();
        this.createdPrograms.clear();
        this.plainPrograms.clear();
        this.injectedPrograms.clear();
        this.shadowComputePrograms = null;
        this.resolvedPrograms.clear();
        this.terrainPrograms.clear();
        this.addonPrograms.clear();
        this.stepsByKind.clear();
    }

    private AvelProgram drawProgram(AvelProgramSource source, List<AvelShaderInjection> injections) {
        if (source == null || source.isCompute()) return null;
        return programFor(source, injections);
    }

    private AvelProgram programFor(AvelProgramSource source, List<AvelShaderInjection> injections) {
        if (injections.isEmpty()) {
            return this.plainPrograms.computeIfAbsent(source, key -> createProgram(key, List.of()));
        }
        Map<List<AvelShaderInjection>, AvelProgram> programsByInjections = this.injectedPrograms.computeIfAbsent(source, key -> new HashMap<>());
        AvelProgram program = programsByInjections.get(injections);
        if (program == null) {
            program = createProgram(source, injections);
            programsByInjections.put(injections, program);
        }
        return program;
    }

    private AvelProgram createProgram(AvelProgramSource source, List<AvelShaderInjection> injections) {
        String stem = source.name();
        AvelProgram.DrawDirectives directives = new AvelProgram.DrawDirectives(alphaTestDirective(stem), AvelPassStates.toGpuBlend(this.pack.passes().programBlend(stem, source.id().kind())), this.pack.passes().scale(stem));
        AvelProgram program = new AvelProgram(source, injections, directives, this.compiler, this.gbufferBinding, this.variantSelector);
        this.createdPrograms.add(program);
        return program;
    }

    private AvelAlphaTest alphaTestDirective(String stem) {
        String directive = this.pack.properties().renderTargets().get("alphaTest." + stem);
        if (directive == null) return null;
        AvelAlphaTest test = AvelAlphaTest.parse(directive);
        if (test == null) this.problemReporter.accept("Invalid alphaTest." + stem + " directive: " + directive);
        return test;
    }

    private List<AvelPassStep> collectSteps(AvelProgramKind kind) {
        List<AvelPassStep> steps = new ArrayList<>();
        int lastIndex = kind == AvelProgramKind.FINAL ? 0 : AvelProgramId.MAX_INDEX;
        for (int index = 0; index <= lastIndex; index++) {
            AvelPassStep step = stepAt(new AvelProgramId(kind, index));
            if (step != null) steps.add(step);
        }
        return steps;
    }

    private AvelPassStep stepAt(AvelProgramId id) {
        List<AvelProgram> computePrograms = new ArrayList<>();
        AvelComputeChain chain = this.pack.computeChain(this.dimension, id);
        if (chain != null) {
            for (AvelProgramSource computeStage : chain.stages()) {
                computePrograms.add(programFor(computeStage, List.of()));
            }
        }
        AvelProgramSource fullscreenSource = this.pack.program(this.dimension, id);
        AvelProgram fullscreenProgram = drawProgram(fullscreenSource, List.of());
        if (fullscreenProgram == null && computePrograms.isEmpty()) return null;
        return new AvelPassStep(stepName(id, fullscreenSource, chain), fullscreenProgram, computePrograms);
    }

    private static String stepName(AvelProgramId id, AvelProgramSource fullscreenSource, AvelComputeChain chain) {
        if (fullscreenSource != null) return fullscreenSource.name();
        return chain != null && chain.stages().size() == 1 ? chain.stages().get(0).name() : id.fileStem();
    }

    private List<AvelProgram> collectShadowComputePrograms() {
        AvelComputeChain chain = this.dimension == null ? null : this.pack.computeChain(this.dimension, new AvelProgramId(AvelProgramKind.SHADOW, 0));
        if (chain == null) return List.of();
        List<AvelProgram> programs = new ArrayList<>();
        for (AvelProgramSource computeStage : chain.stages()) programs.add(programFor(computeStage, List.of()));
        return programs;
    }

    private boolean hasDeferredDrawPrograms() {
        for (int index = 0; index <= AvelProgramId.MAX_INDEX; index++) {
            AvelProgramId id = new AvelProgramId(AvelProgramKind.DEFERRED, index);
            AvelProgramSource source = this.pack.program(this.dimension, id);
            if (source != null && !source.isCompute()) return true;
        }
        return false;
    }

    private void addPasses(Map<String, AvelStage> passes, AvelProgramKind kind, AvelStage stage) {
        for (AvelPassStep step : steps(kind)) {
            for (AvelProgram compute : step.computePrograms()) passes.put(compute.stem(), stage);
            if (step.hasFullscreenProgram()) passes.put(step.name(), stage);
        }
    }

    private AvelProgram terrainProgram(AvelProgramKind kind) {
        if (this.dimension == null) return null;
        if (this.terrainPrograms.containsKey(kind)) return this.terrainPrograms.get(kind);
        List<AvelShaderInjection> familyInjected = this.familyInjections.get(AvelVanillaShaderMap.family(kind), kind.isShadow());
        AvelProgram program = program(kind, familyInjected);
        this.terrainPrograms.put(kind, program);
        return program;
    }

    public AvelProgram addonProgram(String name) {
        if (this.dimension == null) return null;
        if (this.addonPrograms.containsKey(name)) return this.addonPrograms.get(name);
        AvelProgramId id = AvelProgramId.addon(name);
        AvelProgram program = null;
        if (id != null) {
            AvelProgramKind kind = id.kind();
            AvelProgramSource source = this.pack.program(this.dimension, id);
            if (source == null) source = this.pack.resolve(this.dimension, kind);
            program = drawProgram(source, this.familyInjections.get(AvelVanillaShaderMap.family(kind), kind.isShadow()));
        }
        this.addonPrograms.put(name, program);
        return program;
    }

    public AvelProgram packAddonProgram(String name, List<AvelShaderInjection> injections) {
        AvelProgramId id = AvelProgramId.addon(name);
        return this.dimension == null || id == null ? null : drawProgram(this.pack.program(this.dimension, id), injections);
    }

    public boolean composesAddonGeometry(String opaqueName, String translucentName) {
        if (this.dimension == null || !(hasPackAddonProgram(opaqueName) || hasPackAddonProgram(translucentName))) {
            return false;
        }
        return !this.pack.isNative() || this.addonComposition.computeIfAbsent(opaqueName, this::readsAddonProjection);
    }

    private boolean hasPackAddonProgram(String name) {
        AvelProgramId id = AvelProgramId.addon(name);
        return id != null && this.pack.program(this.dimension, id) != null;
    }

    private boolean readsAddonProjection(String name) {
        String projection = AvelAddonPrograms.projectionUniform(name);
        if (projection == null) return false;
        Pattern reference = Pattern.compile("\\b" + Pattern.quote(projection));
        for (AvelProgramSource source : this.pack.programs().getOrDefault(this.dimension, Map.of()).values()) {
            if (!source.id().kind().group().isFullscreen()) continue;
            for (String stage : source.stages().values()) {
                if (reference.matcher(stage).find()) return true;
            }
        }
        return false;
    }

    private static AvelProgramKind terrainProgramKind(TerrainLayer layer, boolean isShadowPass) {
        if (isShadowPass) {
            return switch (layer) {
                case SOLID -> AvelProgramKind.SHADOW_SOLID;
                case CUTOUT_MIPPED, CUTOUT -> AvelProgramKind.SHADOW_CUTOUT;
                case TRANSLUCENT, TRIPWIRE -> AvelProgramKind.SHADOW_WATER;
            };
        }
        return switch (layer) {
            case SOLID -> AvelProgramKind.GBUFFERS_TERRAIN_SOLID;
            case CUTOUT_MIPPED -> AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT_MIP;
            case CUTOUT -> AvelProgramKind.GBUFFERS_TERRAIN_CUTOUT;
            case TRANSLUCENT, TRIPWIRE -> AvelProgramKind.GBUFFERS_WATER;
        };
    }

    private static Map<AvelProgramKind, AvelStage> passStagesInExecutionOrder() {
        Map<AvelProgramKind, AvelStage> stages = new LinkedHashMap<>();
        stages.put(AvelProgramKind.SETUP, AvelStage.SETUP);
        stages.put(AvelProgramKind.BEGIN, AvelStage.BEGIN);
        stages.put(AvelProgramKind.SHADOWCOMP, AvelStage.SHADOW_COMPUTE);
        stages.put(AvelProgramKind.PREPARE, AvelStage.PREPARE);
        stages.put(AvelProgramKind.DEFERRED, AvelStage.DEFERRED);
        stages.put(AvelProgramKind.COMPOSITE, AvelStage.COMPOSITE);
        stages.put(AvelProgramKind.FINAL, AvelStage.FINAL);
        return Collections.unmodifiableMap(stages);
    }
}
