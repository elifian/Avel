package dev.elifian.chaoslumen.common.runtime.program;

import dev.elifian.chaoslumen.common.api.pass.LumenStage;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayout;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.program.LumenComputeChain;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenAlphaTest;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenParticleOrdering;
import dev.elifian.chaoslumen.common.runtime.control.LumenEvents;
import dev.elifian.chaoslumen.common.runtime.control.override.LumenFamilyInjections;
import dev.elifian.chaoslumen.common.runtime.draw.LumenGbufferBinding;
import dev.elifian.chaoslumen.common.runtime.material.id.LumenVanillaShaderMap;
import dev.elifian.chaoslumen.common.runtime.pack.LumenShaderWarmup;
import dev.elifian.chaoslumen.common.runtime.pass.LumenPassStates;
import dev.elifian.chaoslumen.common.runtime.pass.LumenPassStep;
import dev.elifian.chaoslumen.common.world.LumenRuntime.TerrainLayer;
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
import net.minecraft.resources.ResourceLocation;

public final class LumenProgramLibrary {
    private static final List<LumenProgramKind> SHADOW_KINDS = List.of(LumenProgramKind.SHADOW,
            LumenProgramKind.SHADOW_SOLID, LumenProgramKind.SHADOW_CUTOUT, LumenProgramKind.SHADOW_WATER);
    private static final Map<LumenProgramKind, LumenStage> PASS_STAGES_IN_EXECUTION_ORDER =
            passStagesInExecutionOrder();

    private final LumenPack pack;
    private final LumenProgramCompiler compiler;
    private final LumenGbufferBinding gbufferBinding;
    private final LumenFamilyInjections familyInjections;
    private final Consumer<String> problemReporter;
    private final LumenElementVariantSelector variantSelector;
    private final List<LumenProgram> createdPrograms = new ArrayList<>();
    private final Map<LumenProgramSource, LumenProgram> plainPrograms = new IdentityHashMap<>();
    private final Map<LumenProgramSource, Map<List<LumenShaderInjection>, LumenProgram>> injectedPrograms =
            new IdentityHashMap<>();
    private final Map<LumenProgramKind, LumenProgram> resolvedPrograms = new EnumMap<>(LumenProgramKind.class);
    private final Map<LumenProgramKind, LumenProgram> terrainPrograms = new EnumMap<>(LumenProgramKind.class);
    private final Map<String, LumenProgram> addonPrograms = new HashMap<>();
    private final Map<LumenProgramKind, List<LumenPassStep>> stepsByKind = new EnumMap<>(LumenProgramKind.class);
    private List<LumenProgram> shadowComputePrograms;
    private ResourceLocation dimensionId;
    private ResourceLocation referenceDimensionId;
    private LumenDimension dimension;
    private LumenParticleOrdering particleOrdering;
    private boolean isShadowPassKnown;
    private boolean hasShadowPass;

    public LumenProgramLibrary(LumenPack pack, LumenProgramCompiler compiler, LumenGbufferBinding gbufferBinding,
            LumenFamilyInjections familyInjections, Consumer<String> problemReporter,
            LumenElementVariantSelector variantSelector) {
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

    public void selectElementVariantsForFrame(LumenEvents events) {
        int previousSet = this.variantSelector.currentSet();
        if (this.variantSelector.selectForFrame()) {
            events.elementVariantSwitched(this.variantSelector.optionsOf(previousSet),
                    this.variantSelector.optionsOf(this.variantSelector.currentSet()));
        }
    }

    public String dimensionFolder() {
        return this.dimension == null ? "" : this.dimension.folder();
    }

    public boolean selectDimension(ResourceLocation levelDimension, ResourceLocation referenceDimension,
            ResourceLocation dimensionEffects) {
        if (levelDimension.equals(this.dimensionId) && Objects.equals(referenceDimension, this.referenceDimensionId)) {
            return false;
        }
        this.dimensionId = levelDimension;
        this.referenceDimensionId = referenceDimension;
        LumenDimension packDimension = this.pack.dimensionFor(levelDimension.toString(),
                referenceDimension == null ? null : referenceDimension.toString(), dimensionEffects.toString());
        if (packDimension.equals(this.dimension)) {
            return false;
        }
        this.dimension = packDimension;
        this.resolvedPrograms.clear();
        this.terrainPrograms.clear();
        this.addonPrograms.clear();
        this.stepsByKind.clear();
        this.shadowComputePrograms = null;
        this.isShadowPassKnown = false;
        this.particleOrdering = LumenParticleOrdering.resolve(this.pack.properties().flags(),
                hasDeferredDrawPrograms());
        return true;
    }

    public boolean hasDimension() {
        return this.dimension != null;
    }

    public LumenDimension dimension() {
        return this.dimension;
    }

    public LumenParticleOrdering particleOrdering() {
        return this.particleOrdering;
    }

    public LumenProgram resolve(LumenProgramKind kind) {
        if (this.dimension == null) {
            return null;
        }
        if (this.resolvedPrograms.containsKey(kind)) {
            return this.resolvedPrograms.get(kind);
        }
        LumenProgram program = drawProgram(this.pack.resolve(this.dimension, kind), List.of());
        this.resolvedPrograms.put(kind, program);
        return program;
    }

    public LumenProgram program(LumenProgramKind kind, List<LumenShaderInjection> injections) {
        if (injections.isEmpty()) {
            return resolve(kind);
        }
        if (this.dimension == null) {
            return null;
        }
        return drawProgram(this.pack.resolve(this.dimension, kind), injections);
    }

    public LumenProgram terrainProgram(TerrainLayer layer, boolean isShadowPass) {
        return terrainProgram(terrainProgramKind(layer, isShadowPass));
    }

    public void collectTerrainCompilations(LumenShaderWarmup.Builder warmup, LumenVertexLayout layout) {
        for (TerrainLayer layer : TerrainLayer.values()) {
            addTerrainDraws(warmup, layout, terrainProgramKind(layer, false), layer);
            if (hasShadowPass()) {
                addTerrainDraws(warmup, layout, terrainProgramKind(layer, true), layer);
            }
        }
    }

    public static LumenAlphaTest terrainAlphaTest(LumenProgram program, TerrainLayer layer) {
        LumenAlphaTest packAlphaTest = program.alphaTest();
        if (packAlphaTest != null) {
            return packAlphaTest;
        }
        boolean isCutoutLayer = layer == TerrainLayer.CUTOUT || layer == TerrainLayer.CUTOUT_MIPPED;
        return isCutoutLayer ? LumenAlphaTest.CUTOUT : LumenAlphaTest.OFF;
    }

    private void addTerrainDraws(LumenShaderWarmup.Builder warmup, LumenVertexLayout layout, LumenProgramKind kind,
            TerrainLayer layer) {
        if (this.dimension == null) {
            return;
        }
        LumenProgramFamily family = LumenVanillaShaderMap.family(kind);
        for (List<LumenShaderInjection> injections : this.familyInjections.selections(family, kind.isShadow())) {
            LumenProgram program = program(kind, injections);
            if (program != null) {
                warmup.addDraw(program, layout, terrainAlphaTest(program, layer).canDiscard());
            }
        }
    }

    public LumenProgram syntheticProgram(LumenProgramKind kind, Map<LumenShaderStage, String> stages) {
        return programFor(LumenProgramSource.synthetic(this.dimension, kind, stages), List.of());
    }

    public boolean hasShadowPass() {
        if (!this.isShadowPassKnown) {
            this.hasShadowPass = findShadowPass();
            this.isShadowPassKnown = this.dimension != null;
        }
        return this.hasShadowPass;
    }

    private boolean findShadowPass() {
        if (!this.pack.properties().flag("shadow.enabled", true)) {
            return false;
        }
        for (LumenProgramKind kind : SHADOW_KINDS) {
            if (resolve(kind) != null) {
                return true;
            }
        }
        return false;
    }

    public List<LumenPassStep> steps(LumenProgramKind kind) {
        List<LumenPassStep> steps = this.stepsByKind.get(kind);
        if (steps == null) {
            steps = this.dimension == null ? List.of() : collectSteps(kind);
            this.stepsByKind.put(kind, steps);
        }
        return steps;
    }

    public List<LumenProgram> shadowComputePrograms() {
        if (this.shadowComputePrograms == null) {
            this.shadowComputePrograms = collectShadowComputePrograms();
        }
        return this.shadowComputePrograms;
    }

    public Map<String, LumenStage> passesInExecutionOrder() {
        Map<String, LumenStage> passes = new LinkedHashMap<>();
        for (Map.Entry<LumenProgramKind, LumenStage> pass : PASS_STAGES_IN_EXECUTION_ORDER.entrySet()) {
            addPasses(passes, pass.getKey(), pass.getValue());
        }
        return passes;
    }

    public void collectPassCompilations(LumenShaderWarmup.Builder warmup) {
        for (LumenProgramKind kind : PASS_STAGES_IN_EXECUTION_ORDER.keySet()) {
            for (LumenPassStep step : steps(kind)) {
                if (step.hasFullscreenProgram()) {
                    warmup.addDraw(step.fullscreenProgram(), LumenVertexLayouts.fullscreen());
                }
                step.computePrograms().forEach(warmup::addCompute);
            }
        }
        if (hasShadowPass()) {
            shadowComputePrograms().forEach(warmup::addCompute);
        }
    }

    public void close() {
        for (LumenProgram program : this.createdPrograms) {
            program.close();
        }
        this.createdPrograms.clear();
        this.plainPrograms.clear();
        this.injectedPrograms.clear();
        this.shadowComputePrograms = null;
        this.resolvedPrograms.clear();
        this.terrainPrograms.clear();
        this.addonPrograms.clear();
        this.stepsByKind.clear();
    }

    private LumenProgram drawProgram(LumenProgramSource source, List<LumenShaderInjection> injections) {
        if (source == null || source.isCompute()) {
            return null;
        }
        return programFor(source, injections);
    }

    private LumenProgram programFor(LumenProgramSource source, List<LumenShaderInjection> injections) {
        if (injections.isEmpty()) {
            return this.plainPrograms.computeIfAbsent(source, key -> createProgram(key, List.of()));
        }
        Map<List<LumenShaderInjection>, LumenProgram> programsByInjections =
                this.injectedPrograms.computeIfAbsent(source, key -> new HashMap<>());
        LumenProgram program = programsByInjections.get(injections);
        if (program == null) {
            program = createProgram(source, injections);
            programsByInjections.put(injections, program);
        }
        return program;
    }

    private LumenProgram createProgram(LumenProgramSource source, List<LumenShaderInjection> injections) {
        String stem = source.name();
        LumenProgram.DrawDirectives directives = new LumenProgram.DrawDirectives(alphaTestDirective(stem),
                LumenPassStates.toGpuBlend(this.pack.passes().programBlend(stem, source.id().kind())),
                this.pack.passes().scale(stem));
        LumenProgram program = new LumenProgram(source, injections, directives, this.compiler, this.gbufferBinding,
                this.variantSelector);
        this.createdPrograms.add(program);
        return program;
    }

    private LumenAlphaTest alphaTestDirective(String stem) {
        String directive = this.pack.properties().renderTargets().get("alphaTest." + stem);
        if (directive == null) {
            return null;
        }
        LumenAlphaTest test = LumenAlphaTest.parse(directive);
        if (test == null) {
            this.problemReporter.accept("Invalid alphaTest." + stem + " directive: " + directive);
        }
        return test;
    }

    private List<LumenPassStep> collectSteps(LumenProgramKind kind) {
        List<LumenPassStep> steps = new ArrayList<>();
        int lastIndex = kind == LumenProgramKind.FINAL ? 0 : LumenProgramId.MAX_INDEX;
        for (int index = 0; index <= lastIndex; index++) {
            LumenPassStep step = stepAt(new LumenProgramId(kind, index));
            if (step != null) {
                steps.add(step);
            }
        }
        return steps;
    }

    private LumenPassStep stepAt(LumenProgramId id) {
        List<LumenProgram> computePrograms = new ArrayList<>();
        LumenComputeChain chain = this.pack.computeChain(this.dimension, id);
        if (chain != null) {
            for (LumenProgramSource computeStage : chain.stages()) {
                computePrograms.add(programFor(computeStage, List.of()));
            }
        }
        LumenProgramSource fullscreenSource = this.pack.program(this.dimension, id);
        LumenProgram fullscreenProgram = drawProgram(fullscreenSource, List.of());
        if (fullscreenProgram == null && computePrograms.isEmpty()) {
            return null;
        }
        return new LumenPassStep(stepName(id, fullscreenSource, chain), fullscreenProgram, computePrograms);
    }

    private static String stepName(LumenProgramId id, LumenProgramSource fullscreenSource, LumenComputeChain chain) {
        if (fullscreenSource != null) {
            return fullscreenSource.name();
        }
        return chain != null && chain.stages().size() == 1 ? chain.stages().get(0).name() : id.fileStem();
    }

    private List<LumenProgram> collectShadowComputePrograms() {
        LumenComputeChain chain = this.dimension == null ? null
                : this.pack.computeChain(this.dimension, new LumenProgramId(LumenProgramKind.SHADOW, 0));
        if (chain == null) {
            return List.of();
        }
        List<LumenProgram> programs = new ArrayList<>();
        for (LumenProgramSource computeStage : chain.stages()) {
            programs.add(programFor(computeStage, List.of()));
        }
        return programs;
    }

    private boolean hasDeferredDrawPrograms() {
        for (int index = 0; index <= LumenProgramId.MAX_INDEX; index++) {
            LumenProgramId id = new LumenProgramId(LumenProgramKind.DEFERRED, index);
            LumenProgramSource source = this.pack.program(this.dimension, id);
            if (source != null && !source.isCompute()) {
                return true;
            }
        }
        return false;
    }

    private void addPasses(Map<String, LumenStage> passes, LumenProgramKind kind, LumenStage stage) {
        for (LumenPassStep step : steps(kind)) {
            for (LumenProgram compute : step.computePrograms()) {
                passes.put(compute.stem(), stage);
            }
            if (step.hasFullscreenProgram()) {
                passes.put(step.name(), stage);
            }
        }
    }

    private LumenProgram terrainProgram(LumenProgramKind kind) {
        if (this.dimension == null) {
            return null;
        }
        if (this.terrainPrograms.containsKey(kind)) {
            return this.terrainPrograms.get(kind);
        }
        List<LumenShaderInjection> familyInjected =
                this.familyInjections.get(LumenVanillaShaderMap.family(kind), kind.isShadow());
        LumenProgram program = program(kind, familyInjected);
        this.terrainPrograms.put(kind, program);
        return program;
    }

    public LumenProgram addonProgram(String name) {
        if (this.dimension == null) {
            return null;
        }
        if (this.addonPrograms.containsKey(name)) {
            return this.addonPrograms.get(name);
        }
        LumenProgramId id = LumenProgramId.addon(name);
        LumenProgram program = null;
        if (id != null) {
            LumenProgramKind kind = id.kind();
            LumenProgramSource source = this.pack.program(this.dimension, id);
            if (source == null) {
                source = this.pack.resolve(this.dimension, kind);
            }
            program = drawProgram(source,
                    this.familyInjections.get(LumenVanillaShaderMap.family(kind), kind.isShadow()));
        }
        this.addonPrograms.put(name, program);
        return program;
    }

    public LumenProgram packAddonProgram(String name, List<LumenShaderInjection> injections) {
        LumenProgramId id = LumenProgramId.addon(name);
        return this.dimension == null || id == null ? null
                : drawProgram(this.pack.program(this.dimension, id), injections);
    }

    public boolean isPackAddonProgram(String name) {
        LumenProgramId id = LumenProgramId.addon(name);
        return this.dimension != null && id != null && this.pack.program(this.dimension, id) != null;
    }

    private static LumenProgramKind terrainProgramKind(TerrainLayer layer, boolean isShadowPass) {
        if (isShadowPass) {
            return switch (layer) {
                case SOLID -> LumenProgramKind.SHADOW_SOLID;
                case CUTOUT_MIPPED, CUTOUT -> LumenProgramKind.SHADOW_CUTOUT;
                case TRANSLUCENT, TRIPWIRE -> LumenProgramKind.SHADOW_WATER;
            };
        }
        return switch (layer) {
            case SOLID -> LumenProgramKind.GBUFFERS_TERRAIN_SOLID;
            case CUTOUT_MIPPED -> LumenProgramKind.GBUFFERS_TERRAIN_CUTOUT_MIP;
            case CUTOUT -> LumenProgramKind.GBUFFERS_TERRAIN_CUTOUT;
            case TRANSLUCENT, TRIPWIRE -> LumenProgramKind.GBUFFERS_WATER;
        };
    }

    private static Map<LumenProgramKind, LumenStage> passStagesInExecutionOrder() {
        Map<LumenProgramKind, LumenStage> stages = new LinkedHashMap<>();
        stages.put(LumenProgramKind.SETUP, LumenStage.SETUP);
        stages.put(LumenProgramKind.BEGIN, LumenStage.BEGIN);
        stages.put(LumenProgramKind.SHADOWCOMP, LumenStage.SHADOW_COMPUTE);
        stages.put(LumenProgramKind.PREPARE, LumenStage.PREPARE);
        stages.put(LumenProgramKind.DEFERRED, LumenStage.DEFERRED);
        stages.put(LumenProgramKind.COMPOSITE, LumenStage.COMPOSITE);
        stages.put(LumenProgramKind.FINAL, LumenStage.FINAL);
        return Collections.unmodifiableMap(stages);
    }
}
