package dev.elifian.avel.common.pack.load.preprocess;

import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.program.AvelAddonPrograms;
import dev.elifian.avel.common.pack.properties.AvelPackFeature;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class AvelEnvironmentMacros {
    private static final String DEFINED_WITHOUT_VALUE = "";
    private static final String DEFAULT_GL_VERSION = "430";
    private static final String RENDER_QUALITY = "1.0";
    private static final String SHADOW_QUALITY = "1.0";
    private static final String HAND_DEPTH = "0.125";
    private static final String GL_VENDOR_PREFIX = "MC_GL_VENDOR_";
    private static final String GL_RENDERER_PREFIX = "MC_GL_RENDERER_";
    private static final String OTHER_GL_VENDOR = GL_VENDOR_PREFIX + "OTHER";
    private static final String OTHER_GL_RENDERER = GL_RENDERER_PREFIX + "OTHER";
    private static final String RENDER_STAGE_PREFIX = "MC_RENDER_STAGE_";
    private static final String FEATURE_MACRO_PREFIX = "IRIS_FEATURE_";
    private static final String UNKNOWN_OPERATING_SYSTEM = "MC_OS_UNKNOWN";

    private static final List<String> RENDER_STAGES = List.of("NONE", "SKY", "SUNSET", "CUSTOM_SKY", "SUN", "MOON",
            "STARS", "VOID", "TERRAIN_SOLID", "TERRAIN_CUTOUT_MIPPED", "TERRAIN_CUTOUT", "ENTITIES", "BLOCK_ENTITIES",
            "DESTROY", "OUTLINE", "DEBUG", "HAND_SOLID", "TERRAIN_TRANSLUCENT", "TRIPWIRE", "PARTICLES", "CLOUDS",
            "RAIN_SNOW", "WORLD_BORDER", "HAND_TRANSLUCENT");

    private static final List<NameRule> OPERATING_SYSTEM_RULES = List.of(
            new NameRule("MC_OS_WINDOWS", List.of("win")),
            new NameRule("MC_OS_MAC", List.of("mac", "darwin")),
            new NameRule("MC_OS_LINUX", List.of("linux")));

    private static final List<NameRule> GL_VENDOR_RULES = List.of(
            new NameRule(GL_VENDOR_PREFIX + "ATI", List.of("ati")),
            new NameRule(GL_VENDOR_PREFIX + "INTEL", List.of("intel")),
            new NameRule(GL_VENDOR_PREFIX + "NVIDIA", List.of("nvidia")),
            new NameRule(GL_VENDOR_PREFIX + "AMD", List.of("amd")),
            new NameRule(GL_VENDOR_PREFIX + "XORG", List.of("x.org")));

    private static final List<NameRule> GL_RENDERER_RULES = List.of(
            new NameRule(GL_RENDERER_PREFIX + "RADEON", List.of("amd", "ati", "radeon")),
            new NameRule(GL_RENDERER_PREFIX + "GALLIUM", List.of("gallium")),
            new NameRule(GL_RENDERER_PREFIX + "INTEL", List.of("intel")),
            new NameRule(GL_RENDERER_PREFIX + "GEFORCE", List.of("geforce", "nvidia")),
            new NameRule(GL_RENDERER_PREFIX + "QUADRO", List.of("quadro", "nvs")),
            new NameRule(GL_RENDERER_PREFIX + "MESA", List.of("mesa")),
            new NameRule(GL_RENDERER_PREFIX + "APPLE", List.of("apple")));

    private AvelEnvironmentMacros() {
    }

    static Map<String, String> standard(Set<AvelPackFeature> supportedFeatures) {
        Map<String, String> macros = new LinkedHashMap<>();
        macros.put("MC_VERSION", Integer.toString(AvelPackLoader.MC_VERSION));
        macros.put("MC_GL_VERSION", DEFAULT_GL_VERSION);
        macros.put("MC_GLSL_VERSION", DEFAULT_GL_VERSION);
        macros.put("__VERSION__", DEFAULT_GL_VERSION);
        macros.put(operatingSystemMacro(System.getProperty("os.name", "")), DEFINED_WITHOUT_VALUE);
        macros.put(OTHER_GL_VENDOR, DEFINED_WITHOUT_VALUE);
        macros.put(OTHER_GL_RENDERER, DEFINED_WITHOUT_VALUE);
        macros.put("MC_RENDER_QUALITY", RENDER_QUALITY);
        macros.put("MC_SHADOW_QUALITY", SHADOW_QUALITY);
        macros.put("MC_HAND_DEPTH", HAND_DEPTH);
        macros.put("MC_NORMAL_MAP", DEFINED_WITHOUT_VALUE);
        macros.put("MC_SPECULAR_MAP", DEFINED_WITHOUT_VALUE);
        macros.put("MC_GL_ARB_shader_texture_lod", DEFINED_WITHOUT_VALUE);
        macros.put("MC_TEXTURE_FORMAT_LAB_PBR", DEFINED_WITHOUT_VALUE);
        defineRenderStages(macros);
        defineSupportedFeatures(macros, supportedFeatures);
        declareCompatibilityWithoutVersion(macros);
        macros.put("AVEL", DEFINED_WITHOUT_VALUE);
        for (AvelSkyElement element : AvelSkyElement.values()) {
            macros.put("AVEL_ELEMENT_" + element.name(), Integer.toString(1 << element.ordinal()));
        }
        macros.putAll(AvelAddonPrograms.macros());
        return macros;
    }

    public static Map<String, String> forDriver(String vendor, String renderer, int glVersion, int glslVersion) {
        Map<String, String> macros = new LinkedHashMap<>();
        macros.put("MC_GL_VERSION", Integer.toString(glVersion));
        macros.put("MC_GLSL_VERSION", Integer.toString(glslVersion));
        macros.put("__VERSION__", Integer.toString(glslVersion));
        macros.put(firstPrefixMatch(GL_VENDOR_RULES, lowerCase(vendor), OTHER_GL_VENDOR), DEFINED_WITHOUT_VALUE);
        macros.put(firstPrefixMatch(GL_RENDERER_RULES, lowerCase(renderer), OTHER_GL_RENDERER), DEFINED_WITHOUT_VALUE);
        return macros;
    }

    public static Map<String, String> standardWithOverrides(Map<String, String> overrides, Set<AvelPackFeature> supportedFeatures) {
        Map<String, String> macros = standard(supportedFeatures);
        if (namesAnyMacroStartingWith(overrides, GL_VENDOR_PREFIX)) {
            macros.remove(OTHER_GL_VENDOR);
        }
        if (namesAnyMacroStartingWith(overrides, GL_RENDERER_PREFIX)) {
            macros.remove(OTHER_GL_RENDERER);
        }
        macros.putAll(overrides);
        return Collections.unmodifiableMap(macros);
    }

    public static Map<String, String> withOptionalFeatures(Map<String, String> environment, List<String> featureNames) {
        Map<String, String> macros = new LinkedHashMap<>();
        environment.forEach((name, value) -> {
            if (!name.startsWith(FEATURE_MACRO_PREFIX)) {
                macros.put(name, value);
            }
        });
        for (String feature : featureNames) {
            macros.put(FEATURE_MACRO_PREFIX + feature, DEFINED_WITHOUT_VALUE);
        }
        return Collections.unmodifiableMap(macros);
    }

    private static String operatingSystemMacro(String operatingSystemName) {
        String name = lowerCase(operatingSystemName);
        for (NameRule rule : OPERATING_SYSTEM_RULES) {
            if (rule.isContainedIn(name)) {
                return rule.macro();
            }
        }
        return UNKNOWN_OPERATING_SYSTEM;
    }

    private static void defineRenderStages(Map<String, String> macros) {
        for (int stageIndex = 0; stageIndex < RENDER_STAGES.size(); stageIndex++) {
            macros.put(RENDER_STAGE_PREFIX + RENDER_STAGES.get(stageIndex), Integer.toString(stageIndex));
        }
    }

    private static void defineSupportedFeatures(Map<String, String> macros, Set<AvelPackFeature> supportedFeatures) {
        for (AvelPackFeature feature : supportedFeatures) {
            macros.put(FEATURE_MACRO_PREFIX + feature.name(), DEFINED_WITHOUT_VALUE);
        }
    }

    private static void declareCompatibilityWithoutVersion(Map<String, String> macros) {
        macros.put("IS_IRIS", DEFINED_WITHOUT_VALUE);
    }

    private static String firstPrefixMatch(List<NameRule> rules, String name, String fallbackMacro) {
        for (NameRule rule : rules) {
            if (rule.isPrefixOf(name)) {
                return rule.macro();
            }
        }
        return fallbackMacro;
    }

    private static boolean namesAnyMacroStartingWith(Map<String, String> macros, String prefix) {
        for (String name : macros.keySet()) {
            if (name.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private static String lowerCase(String text) {
        return text.toLowerCase(Locale.ROOT);
    }

    private record NameRule(String macro, List<String> nameFragments) {
        boolean isPrefixOf(String name) {
            for (String fragment : this.nameFragments) {
                if (name.startsWith(fragment)) {
                    return true;
                }
            }
            return false;
        }

        boolean isContainedIn(String name) {
            for (String fragment : this.nameFragments) {
                if (name.contains(fragment)) {
                    return true;
                }
            }
            return false;
        }
    }
}
