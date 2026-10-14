package dev.elifian.chaoslumen.common.pack.properties;

import dev.elifian.chaoslumen.common.pack.properties.LumenPackProperties.LumenExpressionBinding;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;

final class LumenPackPropertiesBuilder {
    private static final String PROGRAM_PREFIX = "program.";
    private static final String ENABLED_SUFFIX = ".enabled";
    private static final String DISABLED_PROGRAM = "false";
    private static final String TEXTURE_PREFIX = "texture.";
    private static final String CUSTOM_TEXTURE_PREFIX = "customTexture.";
    private static final String CUSTOM_UNIFORM_PREFIX = "uniform.";
    private static final String VARIABLE_PREFIX = "variable.";
    private static final char KEY_SEPARATOR = '.';
    private static final List<String> RENDER_TARGET_PREFIXES = List.of("flip.", "scale.", "size.buffer.", "blend.",
            "alphaTest.");
    private static final String SLIDERS_KEY = "sliders";
    private static final String MAIN_SCREEN_KEY = "screen";
    private static final String MAIN_SCREEN_COLUMNS_KEY = "screen.columns";
    private static final String MAIN_SCREEN_NAME = "";
    private static final String SCREEN_PREFIX = "screen.";
    private static final String COLUMNS_SUFFIX = ".columns";
    private static final String DIMENSION_PREFIX = "dimension.";
    private static final String WEATHER_KEY = "weather";
    private static final String WEATHER_PARTICLES_KEY = "weatherParticles";

    private final Predicate<String> isProgramEnabled;
    private Map<String, String> toggleConditions = Map.of();
    private final Map<String, Map<String, String>> profiles;
    private final Map<String, String> flags = new LinkedHashMap<>();
    private final Map<String, String> programToggles = new LinkedHashMap<>();
    private final Map<String, String> textures = new LinkedHashMap<>();
    private final List<LumenExpressionBinding> customUniforms = new ArrayList<>();
    private final List<LumenExpressionBinding> variables = new ArrayList<>();
    private final Map<String, String> renderTargets = new LinkedHashMap<>();
    private final Map<String, List<String>> screens = new LinkedHashMap<>();
    private final Map<String, Integer> screenColumns = new LinkedHashMap<>();
    private final Map<String, List<String>> dimensions = new LinkedHashMap<>();
    private final Map<String, String> raw;
    private List<String> sliders = List.of();

    private LumenPackPropertiesBuilder(Map<String, String> preprocessed, Map<String, Map<String, String>> profiles,
            Predicate<String> isProgramEnabled) {
        this.isProgramEnabled = isProgramEnabled;
        this.profiles = profiles;
        this.raw = new LinkedHashMap<>(preprocessed);
    }

    static LumenPackProperties build(Map<String, String> original, Map<String, String> toggleConditions,
            Map<String, String> preprocessed, Map<String, String> dimensionEntries,
            Map<String, Map<String, String>> profiles, Predicate<String> isProgramEnabled,
            Set<String> disabledPrograms) {
        LumenPackPropertiesBuilder builder = new LumenPackPropertiesBuilder(preprocessed, profiles, isProgramEnabled);
        builder.toggleConditions = toggleConditions;
        preprocessed.forEach(builder::readPreprocessedEntry);
        builder.disablePrograms(disabledPrograms);
        original.forEach(builder::readLayoutEntry);
        dimensionEntries.forEach(builder::readDimension);
        return builder.toProperties();
    }

    private void readPreprocessedEntry(String key, String untrimmedValue) {
        if (isLayoutKey(key)) {
            return;
        }
        String value = untrimmedValue.trim();
        if (isProgramToggleKey(key)) {
            readProgramToggle(key, value);
        } else if (key.startsWith(TEXTURE_PREFIX) || key.startsWith(CUSTOM_TEXTURE_PREFIX)) {
            this.textures.put(key, value);
        } else if (!tryReadExpressionBinding(key, value)) {
            readRenderTargetOrFlag(key, value);
        }
    }

    private static boolean isLayoutKey(String key) {
        boolean isScreenKey = key.equals(MAIN_SCREEN_KEY) || key.startsWith(SCREEN_PREFIX);
        return key.equals(SLIDERS_KEY) || isScreenKey || LumenProfileFlattener.hasProfilePrefix(key);
    }

    private static boolean isProgramToggleKey(String key) {
        boolean hasProgramPath = key.length() > PROGRAM_PREFIX.length() + ENABLED_SUFFIX.length();
        return key.startsWith(PROGRAM_PREFIX) && key.endsWith(ENABLED_SUFFIX) && hasProgramPath;
    }

    private void readProgramToggle(String key, String expandedCondition) {
        String programPath = key.substring(PROGRAM_PREFIX.length(), key.length() - ENABLED_SUFFIX.length());
        String condition = this.toggleConditions.getOrDefault(key, expandedCondition).trim();
        this.programToggles.put(programPath, Boolean.toString(this.isProgramEnabled.test(condition)));
    }

    private boolean tryReadExpressionBinding(String key, String expression) {
        if (!isExpressionBindingKey(key)) {
            return false;
        }
        LumenExpressionBinding binding = parseExpressionBinding(key, expression);
        if (binding == null) {
            return false;
        }
        if (key.startsWith(CUSTOM_UNIFORM_PREFIX)) {
            this.customUniforms.add(binding);
        } else {
            this.variables.add(binding);
        }
        return true;
    }

    private static boolean isExpressionBindingKey(String key) {
        return key.startsWith(CUSTOM_UNIFORM_PREFIX) || key.startsWith(VARIABLE_PREFIX);
    }

    private static LumenExpressionBinding parseExpressionBinding(String key, String expression) {
        int typeStart = key.indexOf(KEY_SEPARATOR) + 1;
        int typeEnd = key.indexOf(KEY_SEPARATOR, typeStart);
        boolean hasType = typeEnd > typeStart;
        boolean hasName = typeEnd + 1 < key.length();
        if (!hasType || !hasName) {
            return null;
        }
        return new LumenExpressionBinding(key.substring(typeStart, typeEnd), key.substring(typeEnd + 1), expression);
    }

    private void readRenderTargetOrFlag(String key, String value) {
        if (isRenderTargetKey(key)) {
            this.renderTargets.put(key, value);
        } else if (key.equals(WEATHER_KEY)) {
            List<String> weather = LumenPropertiesReader.splitWords(value);
            this.flags.put(WEATHER_KEY, weather.isEmpty() ? value : weather.get(0));
            if (weather.size() > 1) {
                this.flags.put(WEATHER_PARTICLES_KEY, weather.get(1));
            }
        } else {
            this.flags.put(key, value);
        }
    }

    private static boolean isRenderTargetKey(String key) {
        for (String prefix : RENDER_TARGET_PREFIXES) {
            if (key.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    private void disablePrograms(Set<String> disabledPrograms) {
        for (String programPath : disabledPrograms) {
            this.programToggles.put(programPath, DISABLED_PROGRAM);
        }
    }

    private void readLayoutEntry(String key, String value) {
        if (!isLayoutKey(key)) {
            return;
        }
        this.raw.put(key, value);
        if (key.equals(SLIDERS_KEY)) {
            this.sliders = List.copyOf(LumenPropertiesReader.splitWords(value));
        } else if (key.equals(MAIN_SCREEN_KEY)) {
            readScreen(MAIN_SCREEN_NAME, value);
        } else if (key.equals(MAIN_SCREEN_COLUMNS_KEY)) {
            readScreenColumns(MAIN_SCREEN_NAME, value);
        } else if (isSubScreenColumnsKey(key)) {
            readScreenColumns(key.substring(SCREEN_PREFIX.length(), key.length() - COLUMNS_SUFFIX.length()), value);
        } else if (isSubScreenKey(key)) {
            readScreen(key.substring(SCREEN_PREFIX.length()), value);
        }
    }

    private void readScreen(String screen, String elements) {
        this.screens.put(screen, List.copyOf(LumenPropertiesReader.splitWords(elements)));
    }

    private void readScreenColumns(String screen, String columns) {
        Integer columnCount = parseColumnCount(columns);
        if (columnCount != null) {
            this.screenColumns.put(screen, columnCount);
        }
    }

    private static Integer parseColumnCount(String columns) {
        try {
            return Integer.parseInt(columns.trim());
        } catch (NumberFormatException malformedCountKeepsDefaultColumns) {
            return null;
        }
    }

    private static boolean isSubScreenColumnsKey(String key) {
        return key.startsWith(SCREEN_PREFIX) && key.endsWith(COLUMNS_SUFFIX);
    }

    private static boolean isSubScreenKey(String key) {
        return key.startsWith(SCREEN_PREFIX) && key.indexOf(KEY_SEPARATOR, SCREEN_PREFIX.length()) < 0;
    }

    private void readDimension(String key, String worlds) {
        if (key.startsWith(DIMENSION_PREFIX)) {
            String dimension = key.substring(DIMENSION_PREFIX.length());
            this.dimensions.put(dimension, List.copyOf(LumenPropertiesReader.splitWords(worlds)));
        }
    }

    private LumenPackProperties toProperties() {
        return new LumenPackProperties(Collections.unmodifiableMap(this.flags),
                Collections.unmodifiableMap(this.programToggles), Collections.unmodifiableMap(this.textures),
                List.copyOf(this.customUniforms), List.copyOf(this.variables),
                Collections.unmodifiableMap(this.renderTargets), this.sliders, this.profiles,
                Collections.unmodifiableMap(this.screens), Collections.unmodifiableMap(this.screenColumns),
                Collections.unmodifiableMap(this.dimensions), Collections.unmodifiableMap(this.raw));
    }
}
