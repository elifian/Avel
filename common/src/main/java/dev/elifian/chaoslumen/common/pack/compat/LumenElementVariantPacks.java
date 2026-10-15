package dev.elifian.chaoslumen.common.pack.compat;

import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.LumenPackException;
import dev.elifian.chaoslumen.common.pack.program.LumenComputeChain;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackProperties;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenProgramDirectives;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.function.IntFunction;

public final class LumenElementVariantPacks {
    public static final Set<String> ELEMENT_FLAGS = Set.of("sun", "moon", "stars", "sky", "clouds");
    private static final String TEXTURE_PREFIX = "texture.";
    private static final String SCREEN_KEY = "screen";
    private static final String SCREEN_PREFIX = "screen.";
    private static final String SLIDERS_KEY = "sliders";
    private static final String PROFILE_PREFIX = "profile.";

    private final LumenElementVariantPlan plan;
    private final Map<LumenProgramSource, LumenProgramSource[]> sourcesBySetByBaseSource;
    private final List<Map<String, String>> elementFlagsBySet;
    private final int extraProgramVariantCount;

    @FunctionalInterface
    public interface VariantLoader {
        LumenPack load(Map<String, String> optionOverrides) throws LumenPackException;
    }

    private LumenElementVariantPacks(LumenElementVariantPlan plan,
            Map<LumenProgramSource, LumenProgramSource[]> sourcesBySetByBaseSource,
            List<Map<String, String>> elementFlagsBySet) {
        this.plan = plan;
        this.sourcesBySetByBaseSource = sourcesBySetByBaseSource;
        this.elementFlagsBySet = elementFlagsBySet;
        this.extraProgramVariantCount = countExtraProgramVariants(sourcesBySetByBaseSource);
    }

    public static LumenElementVariantPacks load(LumenPack base, LumenElementVariantPlan plan, VariantLoader loader,
            Executor executor) throws LumenPackException {
        List<LumenPack> packsBySet = loadPacksBySet(base, plan, loader, executor);
        for (int set = LumenElementVariantPlan.BASE_SET + 1; set < packsBySet.size(); set++) {
            String difference = structuralDifference(base, packsBySet.get(set));
            if (difference != null) {
                String message = "options " + plan.overridesBySet().get(set) + " " + difference;
                throw new LumenPackException(message, List.of(message));
            }
        }
        List<Map<String, String>> elementFlagsBySet = new ArrayList<>();
        for (LumenPack pack : packsBySet) {
            Map<String, String> elementFlags = new HashMap<>(pack.properties().flags());
            elementFlags.keySet().retainAll(ELEMENT_FLAGS);
            elementFlagsBySet.add(Map.copyOf(elementFlags));
        }
        return new LumenElementVariantPacks(plan, alternativeSources(packsBySet), List.copyOf(elementFlagsBySet));
    }

    public LumenElementVariantPlan plan() {
        return this.plan;
    }

    public LumenProgramSource[] sourcesBySet(LumenProgramSource baseSource) {
        return this.sourcesBySetByBaseSource.get(baseSource);
    }

    public Map<String, String> elementFlags(int set) {
        return this.elementFlagsBySet.get(set);
    }

    public int extraProgramVariantCount() {
        return this.extraProgramVariantCount;
    }

    private static List<LumenPack> loadPacksBySet(LumenPack base, LumenElementVariantPlan plan, VariantLoader loader,
            Executor executor) throws LumenPackException {
        List<CompletableFuture<LumenPack>> variantLoads = new ArrayList<>();
        for (int set = LumenElementVariantPlan.BASE_SET + 1; set < plan.setCount(); set++) {
            Map<String, String> overrides = plan.overridesBySet().get(set);
            variantLoads.add(CompletableFuture.supplyAsync(() -> loadOrThrowUnchecked(loader, overrides), executor));
        }
        List<LumenPack> packsBySet = new ArrayList<>();
        packsBySet.add(base);
        for (CompletableFuture<LumenPack> variantLoad : variantLoads) {
            packsBySet.add(join(variantLoad));
        }
        return packsBySet;
    }

    private static LumenPack loadOrThrowUnchecked(VariantLoader loader, Map<String, String> overrides) {
        try {
            return loader.load(overrides);
        } catch (LumenPackException exception) {
            throw new CompletionException(exception);
        }
    }

    private static LumenPack join(CompletableFuture<LumenPack> variantLoad) throws LumenPackException {
        try {
            return variantLoad.join();
        } catch (CompletionException exception) {
            if (exception.getCause() instanceof LumenPackException packException) {
                throw packException;
            }
            throw new LumenPackException("Cannot load an element variant: " + exception.getCause(), exception);
        }
    }

    private static String structuralDifference(LumenPack base, LumenPack variant) {
        String propertiesDifference = propertiesDifference(base.properties(), variant.properties());
        if (propertiesDifference != null) {
            return propertiesDifference;
        }
        Map<String, String> basePipelineSettings = base.constants().pipelineSettings();
        Map<String, String> variantPipelineSettings = variant.constants().pipelineSettings();
        if (!basePipelineSettings.equals(variantPipelineSettings)) {
            return "change the pipeline constants " + differingKeys(basePipelineSettings, variantPipelineSettings);
        }
        if (!base.programs().keySet().equals(variant.programs().keySet())
                || !base.computeChains().keySet().equals(variant.computeChains().keySet())) {
            return "change the pack's dimensions";
        }
        for (LumenDimension dimension : base.programs().keySet()) {
            String difference = programDifference(base.programs().get(dimension), variant.programs().get(dimension));
            if (difference == null) {
                difference = chainDifference(base.computeChains().get(dimension),
                        variant.computeChains().get(dimension));
            }
            if (difference != null) {
                return difference;
            }
        }
        return null;
    }

    private static Set<String> differingKeys(Map<String, String> base, Map<String, String> variant) {
        Set<String> keys = new TreeSet<>(base.keySet());
        keys.addAll(variant.keySet());
        keys.removeIf(key -> Objects.equals(base.get(key), variant.get(key)));
        return keys;
    }

    private static String propertiesDifference(LumenPackProperties base, LumenPackProperties variant) {
        if (!withoutElementFlags(base.flags()).equals(withoutElementFlags(variant.flags()))
                || !base.programToggles().equals(variant.programToggles())
                || !base.customUniforms().equals(variant.customUniforms())
                || !base.variables().equals(variant.variables())
                || !base.renderTargets().equals(variant.renderTargets())
                || !base.dimensions().equals(variant.dimensions())
                || !renderingKeys(base.raw()).equals(renderingKeys(variant.raw()))) {
            return "change shaders.properties";
        }
        for (Map.Entry<String, String> texture : variant.textures().entrySet()) {
            if (!texture.getValue().equals(base.textures().get(texture.getKey()))) {
                return "add custom texture " + texture.getKey();
            }
        }
        return null;
    }

    private static Map<String, String> withoutElementFlags(Map<String, String> flags) {
        Map<String, String> kept = new HashMap<>(flags);
        kept.keySet().removeAll(ELEMENT_FLAGS);
        return kept;
    }

    private static Map<String, String> renderingKeys(Map<String, String> raw) {
        Map<String, String> kept = new HashMap<>();
        for (Map.Entry<String, String> entry : raw.entrySet()) {
            String key = entry.getKey();
            if (!ELEMENT_FLAGS.contains(key) && !key.startsWith(TEXTURE_PREFIX) && !key.equals(SCREEN_KEY)
                    && !key.startsWith(SCREEN_PREFIX) && !key.equals(SLIDERS_KEY) && !key.startsWith(PROFILE_PREFIX)) {
                kept.put(key, entry.getValue());
            }
        }
        return kept;
    }

    private static String programDifference(Map<LumenProgramId, LumenProgramSource> basePrograms,
            Map<LumenProgramId, LumenProgramSource> variantPrograms) {
        if (!basePrograms.keySet().equals(variantPrograms.keySet())) {
            return "change which programs exist";
        }
        for (Map.Entry<LumenProgramId, LumenProgramSource> program : basePrograms.entrySet()) {
            LumenProgramSource variantProgram = variantPrograms.get(program.getKey());
            if (!haveSameDirectives(program.getValue().directives(), variantProgram.directives())) {
                return "change the directives of " + program.getKey().fileStem();
            }
        }
        return null;
    }

    private static String chainDifference(Map<LumenProgramId, LumenComputeChain> baseChains,
            Map<LumenProgramId, LumenComputeChain> variantChains) {
        if (baseChains == null || variantChains == null) {
            return baseChains == variantChains ? null : "change which compute programs exist";
        }
        if (!baseChains.keySet().equals(variantChains.keySet())) {
            return "change which compute programs exist";
        }
        for (Map.Entry<LumenProgramId, LumenComputeChain> chain : baseChains.entrySet()) {
            List<LumenProgramSource> baseStages = chain.getValue().stages();
            List<LumenProgramSource> variantStages = variantChains.get(chain.getKey()).stages();
            if (!haveSameDirectives(baseStages, variantStages)) {
                return "change the compute programs of " + chain.getKey().fileStem();
            }
        }
        return null;
    }

    private static boolean haveSameDirectives(List<LumenProgramSource> baseStages,
            List<LumenProgramSource> variantStages) {
        if (baseStages.size() != variantStages.size()) {
            return false;
        }
        for (int i = 0; i < baseStages.size(); i++) {
            if (!haveSameDirectives(baseStages.get(i).directives(), variantStages.get(i).directives())) {
                return false;
            }
        }
        return true;
    }

    private static boolean haveSameDirectives(LumenProgramDirectives base, LumenProgramDirectives variant) {
        return Arrays.equals(base.workGroups(), variant.workGroups())
                && Arrays.equals(base.workGroupsRender(), variant.workGroupsRender())
                && Arrays.equals(base.localSize(), variant.localSize())
                && Arrays.equals(base.mipmappedBuffers(), variant.mipmappedBuffers());
    }

    private static Map<LumenProgramSource, LumenProgramSource[]> alternativeSources(List<LumenPack> packsBySet) {
        Map<LumenProgramSource, LumenProgramSource[]> sourcesBySetByBaseSource = new IdentityHashMap<>();
        LumenPack base = packsBySet.get(LumenElementVariantPlan.BASE_SET);
        for (LumenDimension dimension : base.programs().keySet()) {
            for (Map.Entry<LumenProgramId, LumenProgramSource> program : base.programs().get(dimension).entrySet()) {
                addIfAnySetDiffers(sourcesBySetByBaseSource, packsBySet.size(), program.getValue(),
                        set -> packsBySet.get(set).programs().get(dimension).get(program.getKey()));
            }
        }
        for (LumenDimension dimension : base.computeChains().keySet()) {
            for (LumenComputeChain chain : base.computeChains().get(dimension).values()) {
                addChainStagesIfAnySetDiffers(sourcesBySetByBaseSource, packsBySet, dimension, chain);
            }
        }
        return sourcesBySetByBaseSource;
    }

    private static void addChainStagesIfAnySetDiffers(Map<LumenProgramSource, LumenProgramSource[]> sourcesBySetByBase,
            List<LumenPack> packsBySet, LumenDimension dimension, LumenComputeChain chain) {
        for (int stage = 0; stage < chain.stages().size(); stage++) {
            int stageIndex = stage;
            addIfAnySetDiffers(sourcesBySetByBase, packsBySet.size(), chain.stages().get(stage),
                    set -> packsBySet.get(set).computeChains().get(dimension).get(chain.id()).stages().get(stageIndex));
        }
    }

    private static void addIfAnySetDiffers(Map<LumenProgramSource, LumenProgramSource[]> sourcesBySetByBase,
            int setCount, LumenProgramSource baseSource, IntFunction<LumenProgramSource> sourceOfSet) {
        List<LumenProgramSource> distinctSources = new ArrayList<>();
        distinctSources.add(baseSource);
        LumenProgramSource[] sourcesBySet = new LumenProgramSource[setCount];
        sourcesBySet[LumenElementVariantPlan.BASE_SET] = baseSource;
        for (int set = LumenElementVariantPlan.BASE_SET + 1; set < setCount; set++) {
            sourcesBySet[set] = sameCodeOrAdded(distinctSources, sourceOfSet.apply(set));
        }
        if (distinctSources.size() > 1) {
            sourcesBySetByBase.put(baseSource, sourcesBySet);
        }
    }

    private static LumenProgramSource sameCodeOrAdded(List<LumenProgramSource> distinctSources,
            LumenProgramSource candidate) {
        for (LumenProgramSource known : distinctSources) {
            if (LumenSourceComparison.isSameCode(known, candidate)) {
                return known;
            }
        }
        distinctSources.add(candidate);
        return candidate;
    }

    private static int countExtraProgramVariants(Map<LumenProgramSource, LumenProgramSource[]> sourcesBySetByBase) {
        int count = 0;
        for (LumenProgramSource[] sourcesBySet : sourcesBySetByBase.values()) {
            Set<LumenProgramSource> distinctSources = Collections.newSetFromMap(new IdentityHashMap<>());
            distinctSources.addAll(Arrays.asList(sourcesBySet));
            count += distinctSources.size() - 1;
        }
        return count;
    }
}
