package dev.elifian.avel.common.pack;

import dev.elifian.avel.common.api.menu.AvelMenuStyle;
import dev.elifian.avel.common.glsl.program.AvelDimension;
import dev.elifian.avel.common.glsl.program.AvelProgramId;
import dev.elifian.avel.common.glsl.program.AvelProgramKind;
import dev.elifian.avel.common.glsl.program.AvelProgramSource;
import dev.elifian.avel.common.pack.material.AvelMaterials;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.pack.properties.AvelPackConstants;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * @param texts menu texts an AvelSL pack declares, by language ({@code en_us}) and lang key; they win over the pack's lang files
 */
public record AvelPack(String name, AvelPackProperties properties, AvelPackConstants constants, Map<AvelDimension, Map<AvelProgramId, AvelProgramSource>> programs, AvelOptionSet options, AvelMaterials materials, List<AvelDimension> dimensions, Map<AvelDimension, Map<AvelProgramId, AvelComputeChain>> computeChains, AvelPassDirectives passes, List<String> diagnostics, AvelPackContents contents, boolean isNative, AvelMenuStyle menu, Map<String, Map<String, String>> texts) {

    private static final String ANY_DIMENSION = "*";
    private static final String VANILLA_NAMESPACE = "minecraft:";

    public AvelDimension dimensionFor(String dimensionId) {
        return dimensionFor(dimensionId, null, null);
    }

    public AvelDimension dimensionFor(String dimensionId, String referenceDimensionId, String effectsId) {
        AvelDimension listed = dimensionListedByPack(dimensionId);
        if (listed != null) return listed;
        AvelDimension reference = referenceDimensionId == null ? null : referenceDimension(referenceDimensionId);
        if (reference != null) return reference;
        AvelDimension wildcard = wildcardDimension();
        if (wildcard != null) return wildcard;
        AvelDimension vanilla = AvelDimension.vanilla(dimensionId);
        if (vanilla != null) return vanilla;
        AvelDimension lookalike = effectsId == null ? null : AvelDimension.vanilla(effectsId);
        if (lookalike != null && this.dimensions.contains(lookalike)) return lookalike;
        return this.dimensions.contains(AvelDimension.OVERWORLD) ? AvelDimension.OVERWORLD : AvelDimension.ROOT;
    }

    public AvelProgramSource program(AvelDimension dimension, AvelProgramId id) {
        return findWithRootFallback(this.programs, dimension, id);
    }

    public AvelComputeChain computeChain(AvelDimension dimension, AvelProgramId id) {
        return findWithRootFallback(this.computeChains, dimension, id);
    }

    public AvelProgramSource resolve(AvelDimension dimension, AvelProgramKind kind) {
        return resolve(dimension, kind, source -> true);
    }

    public AvelProgramSource resolve(AvelDimension dimension, AvelProgramKind kind, Predicate<AvelProgramSource> accept) {
        return resolve(this.programs, dimension, kind, accept);
    }

    static AvelProgramSource resolve(Map<AvelDimension, Map<AvelProgramId, AvelProgramSource>> programs, AvelDimension dimension, AvelProgramKind kind, Predicate<AvelProgramSource> accept) {
        for (AvelProgramKind candidate = kind; candidate != null; candidate = candidate.fallback()) {
            AvelProgramSource source = findWithRootFallback(programs, dimension, AvelProgramId.of(candidate));
            if (source != null && accept.test(source)) return source;
        }
        return null;
    }

    private AvelDimension referenceDimension(String referenceDimensionId) {
        AvelDimension listed = dimensionListedByPack(referenceDimensionId);
        if (listed != null) return listed;
        AvelDimension vanilla = AvelDimension.vanilla(referenceDimensionId);
        return vanilla != null && this.dimensions.contains(vanilla) ? vanilla : null;
    }

    private AvelDimension dimensionListedByPack(String dimensionId) {
        for (Map.Entry<String, List<String>> mapping : this.properties.dimensions().entrySet()) {
            for (String listedId : mapping.getValue()) {
                if (!listedId.equals(ANY_DIMENSION) && isSameDimension(listedId, dimensionId)) {
                    return new AvelDimension(mapping.getKey());
                }
            }
        }
        return null;
    }

    private AvelDimension wildcardDimension() {
        for (Map.Entry<String, List<String>> mapping : this.properties.dimensions().entrySet()) {
            if (mapping.getValue().contains(ANY_DIMENSION)) return new AvelDimension(mapping.getKey());
        }
        return null;
    }

    private static boolean isSameDimension(String listedId, String dimensionId) {
        if (listedId.equals(dimensionId)) return true;
        boolean hasNamespace = listedId.indexOf(':') >= 0;
        return !hasNamespace && (VANILLA_NAMESPACE + listedId).equals(dimensionId);
    }

    private static <K, T> T findWithRootFallback(Map<AvelDimension, Map<K, T>> byDimension, AvelDimension dimension, K id) {
        T found = findIn(byDimension, dimension, id);
        if (found == null && !AvelDimension.ROOT.equals(dimension)) return findIn(byDimension, AvelDimension.ROOT, id);
        return found;
    }

    private static <K, T> T findIn(Map<AvelDimension, Map<K, T>> byDimension, AvelDimension dimension, K id) {
        Map<K, T> byId = byDimension.get(dimension);
        return byId == null ? null : byId.get(id);
    }
}
