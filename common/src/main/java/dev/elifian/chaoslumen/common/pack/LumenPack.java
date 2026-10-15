package dev.elifian.chaoslumen.common.pack;

import dev.elifian.chaoslumen.common.api.menu.LumenMenuStyle;
import dev.elifian.chaoslumen.common.pack.material.LumenMaterials;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import dev.elifian.chaoslumen.common.pack.program.LumenComputeChain;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackConstants;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackProperties;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

public record LumenPack(String name, LumenPackProperties properties, LumenPackConstants constants,
        Map<LumenDimension, Map<LumenProgramId, LumenProgramSource>> programs, LumenOptionSet options,
        LumenMaterials materials, List<LumenDimension> dimensions,
        Map<LumenDimension, Map<LumenProgramId, LumenComputeChain>> computeChains, LumenPassDirectives passes,
        List<String> diagnostics, boolean isNative, LumenMenuStyle menu) {

    private static final String ANY_DIMENSION = "*";
    private static final String VANILLA_NAMESPACE = "minecraft:";

    public LumenDimension dimensionFor(String dimensionId) {
        return dimensionFor(dimensionId, null, null);
    }

    public LumenDimension dimensionFor(String dimensionId, String referenceDimensionId, String effectsId) {
        LumenDimension listed = dimensionListedByPack(dimensionId);
        if (listed != null) {
            return listed;
        }
        LumenDimension reference = referenceDimensionId == null ? null : referenceDimension(referenceDimensionId);
        if (reference != null) {
            return reference;
        }
        LumenDimension wildcard = wildcardDimension();
        if (wildcard != null) {
            return wildcard;
        }
        LumenDimension vanilla = LumenDimension.vanilla(dimensionId);
        if (vanilla != null) {
            return vanilla;
        }
        LumenDimension lookalike = effectsId == null ? null : LumenDimension.vanilla(effectsId);
        if (lookalike != null && this.dimensions.contains(lookalike)) {
            return lookalike;
        }
        return this.dimensions.contains(LumenDimension.OVERWORLD) ? LumenDimension.OVERWORLD : LumenDimension.ROOT;
    }

    public LumenProgramSource program(LumenDimension dimension, LumenProgramId id) {
        return findWithRootFallback(this.programs, dimension, id);
    }

    public LumenComputeChain computeChain(LumenDimension dimension, LumenProgramId id) {
        return findWithRootFallback(this.computeChains, dimension, id);
    }

    public LumenProgramSource resolve(LumenDimension dimension, LumenProgramKind kind) {
        return resolve(dimension, kind, source -> true);
    }

    public LumenProgramSource resolve(LumenDimension dimension, LumenProgramKind kind,
            Predicate<LumenProgramSource> accept) {
        for (LumenProgramKind candidate = kind; candidate != null; candidate = candidate.fallback()) {
            LumenProgramSource source = program(dimension, LumenProgramId.of(candidate));
            if (source != null && accept.test(source)) {
                return source;
            }
        }
        return null;
    }

    private LumenDimension referenceDimension(String referenceDimensionId) {
        LumenDimension listed = dimensionListedByPack(referenceDimensionId);
        if (listed != null) {
            return listed;
        }
        LumenDimension vanilla = LumenDimension.vanilla(referenceDimensionId);
        return vanilla != null && this.dimensions.contains(vanilla) ? vanilla : null;
    }

    private LumenDimension dimensionListedByPack(String dimensionId) {
        for (Map.Entry<String, List<String>> mapping : this.properties.dimensions().entrySet()) {
            for (String listedId : mapping.getValue()) {
                if (!listedId.equals(ANY_DIMENSION) && isSameDimension(listedId, dimensionId)) {
                    return new LumenDimension(mapping.getKey());
                }
            }
        }
        return null;
    }

    private LumenDimension wildcardDimension() {
        for (Map.Entry<String, List<String>> mapping : this.properties.dimensions().entrySet()) {
            if (mapping.getValue().contains(ANY_DIMENSION)) {
                return new LumenDimension(mapping.getKey());
            }
        }
        return null;
    }

    private static boolean isSameDimension(String listedId, String dimensionId) {
        if (listedId.equals(dimensionId)) {
            return true;
        }
        boolean hasNamespace = listedId.indexOf(':') >= 0;
        return !hasNamespace && (VANILLA_NAMESPACE + listedId).equals(dimensionId);
    }

    private static <K, T> T findWithRootFallback(Map<LumenDimension, Map<K, T>> byDimension,
            LumenDimension dimension, K id) {
        T found = findIn(byDimension, dimension, id);
        if (found == null && !LumenDimension.ROOT.equals(dimension)) {
            return findIn(byDimension, LumenDimension.ROOT, id);
        }
        return found;
    }

    private static <K, T> T findIn(Map<LumenDimension, Map<K, T>> byDimension, LumenDimension dimension, K id) {
        Map<K, T> byId = byDimension.get(dimension);
        return byId == null ? null : byId.get(id);
    }
}
