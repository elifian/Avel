package dev.elifian.chaoslumen.common.pack.properties;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.pack.program.LumenComputeChain;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind.Group;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Pattern;

public final class LumenPackFeatures {
    private static final String UNSUPPORTED = "Unsupported: ";
    private static final String LIST_SEPARATOR = ", ";
    private static final String SHADOWCOMP_FLIP_PREFIX = "flip.shadowcomp";
    private static final String INDIRECT_DISPATCH_PREFIX = "indirect.";
    private static final String REQUIRED_IRIS_FEATURES_KEY = "iris.features.required";
    private static final Pattern WHITESPACE = Pattern.compile("\\s+");
    private static final List<String> TESSELLATION_EXTENSIONS = List.of(".tcs", ".tes");

    private static final List<UnsupportedFlag> UNSUPPORTED_FLAGS = List.of(
            UnsupportedFlag.whenEquals("oldLighting", "true", "vanilla directional block shading"),
            UnsupportedFlag.whenEquals("frustum.culling", "false", "disabling frustum culling"),
            UnsupportedFlag.whenEquals("separateEntityDraws", "true", "separate entity draws"),
            UnsupportedFlag.whenEquals("voxelizeLightBlocks", "true", "light block voxelization"),
            UnsupportedFlag.whenEquals("rain.depth", "true", "weather depth writes"));
    private static final List<UnsupportedFlag> DISTANT_HORIZONS_FLAGS = List.of(
            UnsupportedFlag.whenPresent("dhShadow.enabled", "Distant Horizons shadows"));

    private LumenPackFeatures() {
    }

    public static List<String> diagnose(LumenPackProperties properties, Collection<String> files,
            Map<LumenDimension, Map<LumenProgramId, LumenComputeChain>> computeChains,
            boolean isDistantHorizonsPresent) {
        List<String> diagnostics = new ArrayList<>();
        reportTessellationStages(diagnostics, files);
        reportDistantHorizonsSupport(diagnostics, properties, files, isDistantHorizonsPresent);
        reportGeometryComputeStages(diagnostics, computeChains);
        reportIgnoredDirectives(diagnostics, properties, SHADOWCOMP_FLIP_PREFIX, "shadowcomp buffer flips");
        reportIgnoredDirectives(diagnostics, properties, INDIRECT_DISPATCH_PREFIX, "indirect compute dispatches");
        reportUnsupportedFlags(diagnostics, properties, UNSUPPORTED_FLAGS);
        reportUnknownRequiredFeatures(diagnostics, properties);
        return List.copyOf(diagnostics);
    }

    public static Set<LumenIrisFeature> missingRequiredFeatures(LumenPackProperties properties,
            Set<LumenIrisFeature> supportedFeatures) {
        Set<LumenIrisFeature> missingFeatures = EnumSet.noneOf(LumenIrisFeature.class);
        for (String name : requiredFeatureNames(properties)) {
            LumenIrisFeature feature = LumenIrisFeature.named(name);
            if (feature != null && !supportedFeatures.contains(feature)) {
                missingFeatures.add(feature);
            }
        }
        return missingFeatures;
    }

    private static void reportTessellationStages(List<String> diagnostics, Collection<String> files) {
        Set<String> tessellationFiles = new TreeSet<>();
        for (String path : files) {
            String fileName = fileNameOf(path);
            if (isTessellationStage(fileName)) {
                tessellationFiles.add(fileName);
            }
        }
        reportIfAny(diagnostics, "tessellation stages are ignored (programs render untessellated): ",
                tessellationFiles);
    }

    private static void reportDistantHorizonsSupport(List<String> diagnostics, LumenPackProperties properties,
            Collection<String> files, boolean isDistantHorizonsPresent) {
        if (!isDistantHorizonsPresent) {
            return;
        }
        reportUnsupportedFlags(diagnostics, properties, DISTANT_HORIZONS_FLAGS);
    }


    private static void reportGeometryComputeStages(List<String> diagnostics,
            Map<LumenDimension, Map<LumenProgramId, LumenComputeChain>> computeChains) {
        Set<String> geometryPrograms = new TreeSet<>();
        for (Map<LumenProgramId, LumenComputeChain> chains : computeChains.values()) {
            for (LumenProgramId id : chains.keySet()) {
                if (isGeometryProgram(id)) {
                    geometryPrograms.add(id.fileStem());
                }
            }
        }
        reportIfAny(diagnostics, "compute stages of geometry programs are not dispatched: ", geometryPrograms);
    }

    private static void reportIgnoredDirectives(List<String> diagnostics, LumenPackProperties properties,
            String keyPrefix, String feature) {
        Set<String> keys = new TreeSet<>();
        for (Map<String, String> directives : List.of(properties.renderTargets(), properties.flags())) {
            for (String key : directives.keySet()) {
                if (key.startsWith(keyPrefix)) {
                    keys.add(key);
                }
            }
        }
        reportIfAny(diagnostics, feature + " are ignored: ", keys);
    }

    private static void reportUnsupportedFlags(List<String> diagnostics, LumenPackProperties properties,
            List<UnsupportedFlag> flags) {
        for (UnsupportedFlag flag : flags) {
            String value = properties.flags().get(flag.key());
            if (value != null && flag.isTriggeredBy(value.trim())) {
                diagnostics.add(UNSUPPORTED + flag.feature() + " (" + flag.key() + " = " + value.trim() + ")");
            }
        }
    }

    private static void reportUnknownRequiredFeatures(List<String> diagnostics, LumenPackProperties properties) {
        Set<String> unknownFeatures = new TreeSet<>();
        for (String name : requiredFeatureNames(properties)) {
            if (LumenIrisFeature.named(name) == null) {
                unknownFeatures.add(name);
            }
        }
        reportIfAny(diagnostics, "required Iris features ", unknownFeatures);
    }

    private static List<String> requiredFeatureNames(LumenPackProperties properties) {
        String required = properties.raw().get(REQUIRED_IRIS_FEATURES_KEY);
        if (required == null || required.isBlank()) {
            return List.of();
        }
        return List.of(WHITESPACE.split(required.trim()));
    }

    private static void reportIfAny(List<String> diagnostics, String message, Set<String> subjects) {
        if (!subjects.isEmpty()) {
            diagnostics.add(UNSUPPORTED + message + String.join(LIST_SEPARATOR, subjects));
        }
    }

    private static boolean isTessellationStage(String fileName) {
        for (String extension : TESSELLATION_EXTENSIONS) {
            if (fileName.endsWith(extension)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isGeometryProgram(LumenProgramId id) {
        Group group = id.kind().group();
        return group == Group.SHADOW || group == Group.GBUFFERS;
    }

    private static String fileNameOf(String path) {
        return path.substring(path.lastIndexOf('/') + 1);
    }


    private record UnsupportedFlag(String key, String triggeringValue, String feature) {
        private static final String ANY_VALUE = "*";

        static UnsupportedFlag whenEquals(String key, String triggeringValue, String feature) {
            return new UnsupportedFlag(key, triggeringValue, feature);
        }

        static UnsupportedFlag whenPresent(String key, String feature) {
            return new UnsupportedFlag(key, ANY_VALUE, feature);
        }

        boolean isTriggeredBy(String value) {
            return this.triggeringValue.equals(ANY_VALUE) || this.triggeringValue.equals(value);
        }
    }
}
