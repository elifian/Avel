package dev.elifian.chaoslumen.common.pack.load.manifest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuStyle;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.LumenPackException;
import dev.elifian.chaoslumen.common.pack.load.LumenOptionSelection;
import dev.elifian.chaoslumen.common.pack.load.LumenPackLoading;
import dev.elifian.chaoslumen.common.pack.load.include.LumenIncludeResolver;
import dev.elifian.chaoslumen.common.pack.load.include.LumenStageSourceReader;
import dev.elifian.chaoslumen.common.pack.material.LumenMaterials;
import dev.elifian.chaoslumen.common.pack.material.LumenMaterialsParser;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import dev.elifian.chaoslumen.common.pack.program.LumenComputeChain;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackConstants;
import dev.elifian.chaoslumen.common.pack.properties.LumenPackProperties;
import dev.elifian.chaoslumen.common.pack.properties.LumenPropertiesParser;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

public final class LumenManifestLoading {
    static final String MANIFEST_FILE = "lumen.json5";
    static final String MANIFEST_PATH = "shaders/" + MANIFEST_FILE;
    private static final String SHADERS_FOLDER = "shaders";
    private static final int FORMAT = 1;
    private static final Set<String> ROOT_KEYS = Set.of("format", "options", "profiles", "screens", "world",
            "shadow", "uniforms", "variables", "targets", "images", "buffers", "textures", "dimensions", "passes",
            "menu", "roles");
    private static final Map<String, String> WORLD_SETTINGS = sameNames("sun", "moon", "stars", "sky", "clouds",
            "weather", "weatherParticles", "dynamicHandLight", "vignette", "underwaterOverlay", "separateAo",
            "oldLighting", "sunPathRotation");
    private static final Map<String, String> SHADOW_SETTINGS = Map.ofEntries(
            Map.entry("resolution", "shadowMapResolution"),
            Map.entry("distance", "shadowDistance"),
            Map.entry("renderDistanceMul", "shadowDistanceRenderMul"),
            Map.entry("entityDistanceMul", "entityShadowDistanceMul"),
            Map.entry("hardwareFiltering", "shadowHardwareFiltering"),
            Map.entry("terrain", "shadowTerrain"),
            Map.entry("translucent", "shadowTranslucent"),
            Map.entry("entities", "shadowEntities"),
            Map.entry("player", "shadowPlayer"),
            Map.entry("blockEntities", "shadowBlockEntities"));
    private static final Set<String> CONSTANT_SETTINGS = Set.of("sunPathRotation", "shadowMapResolution",
            "shadowDistance", "shadowDistanceRenderMul", "entityShadowDistanceMul", "shadowHardwareFiltering");
    private static final Set<String> NUMBER_SETTINGS = Set.of("sunPathRotation", "shadowMapResolution",
            "shadowDistance", "shadowDistanceRenderMul", "entityShadowDistanceMul");
    private static final Set<String> BOOLEANS = Set.of("true", "false");
    private static final String CLOUDS = "clouds";
    private static final Set<String> CLOUD_MODES = Set.of("off", "fast", "fancy");
    private static final Set<String> EXPRESSION_KEYS = Set.of("type", "value");
    private static final Pattern FOLDER_NAME = Pattern.compile("[A-Za-z0-9_-]+");
    private static final List<String> EXPRESSION_TYPES = List.of("bool", "int", "float", "vec2", "vec3", "vec4",
            "ivec2", "ivec3", "ivec4");

    private final LumenPackSource source;
    private final Map<String, String> environment;
    private final List<String> problems = new ArrayList<>();

    public LumenManifestLoading(LumenPackSource source, Map<String, String> environment) {
        this.source = source;
        this.environment = environment;
    }

    private static Map<String, String> sameNames(String... names) {
        Map<String, String> settings = new LinkedHashMap<>();
        for (String name : names) {
            settings.put(name, name);
        }
        return Collections.unmodifiableMap(settings);
    }

    public static boolean isManifestPack(LumenPackSource source) {
        return source.exists(MANIFEST_PATH);
    }

    public LumenPack load(Map<String, String> optionDefaults, Map<String, String> userValues, String requestedProfile)
            throws IOException, LumenPackException {
        LumenManifestObject root = LumenManifestObject.root(parseManifest(), this.problems);
        root.rejectKeysOtherThan(ROOT_KEYS);
        String format = root.literal("format", null);
        if (!Integer.toString(FORMAT).equals(format)) {
            root.problem("format", "must be " + FORMAT + ", got " + format);
        }
        LumenManifestOptions options = LumenManifestOptions.parse(root);
        LumenPackLoading.throwIfAnyProblem(this.source.name(), this.problems);
        LumenOptionSelection selection = LumenOptionSelection.select(options.options(), options.profiles(),
                requestedProfile, optionDefaults, userValues);
        LumenOptionSet optionSet = selection.toOptionSet();
        Map<String, String> macros = selection.propertyMacros(this.environment);
        Map<String, String> entries = new LinkedHashMap<>(options.layoutEntries());
        Map<String, String> constants = new TreeMap<>();
        readSettings(root.object("world"), WORLD_SETTINGS, optionSet, entries, constants);
        readSettings(root.object("shadow"), SHADOW_SETTINGS, optionSet, entries, constants);
        readExpressions(root.object("uniforms"), "uniform.", entries);
        readExpressions(root.object("variables"), "variable.", entries);
        LumenStageSourceReader stageReader = new LumenStageSourceReader(
                new LumenIncludeResolver(this.source, Map.of(), Map.of()), macros, this.problems);
        List<String> shaderPaths = this.source.list(SHADERS_FOLDER);
        LumenManifestPasses passes = new LumenManifestPasses(root, stageReader, shaderPaths, macros);
        passes.read(entries, constants);
        LumenMenuStyle menu = new LumenManifestMenu(root, stageReader, this.source, Set.copyOf(shaderPaths)).read();
        LumenManifestObject dimensionSection = root.object("dimensions");
        List<LumenDimension> dimensions = new ArrayList<>(List.of(LumenDimension.ROOT));
        Map<LumenDimension, Map<LumenProgramId, LumenProgramSource>> drawPrograms = new LinkedHashMap<>();
        Map<LumenDimension, Map<LumenProgramId, LumenComputeChain>> computeChains = new LinkedHashMap<>();
        drawPrograms.put(LumenDimension.ROOT, passes.drawPrograms());
        computeChains.put(LumenDimension.ROOT, passes.computeChains());
        Map<String, String> dimensionEntries = new LinkedHashMap<>();
        for (String folder : readDimensions(dimensionSection, dimensionEntries)) {
            LumenManifestPasses.FolderPrograms programs = passes.programsIn(folder, dimensionSection);
            LumenDimension dimension = new LumenDimension(folder);
            dimensions.add(dimension);
            drawPrograms.put(dimension, programs.drawPrograms());
            computeChains.put(dimension, programs.computeChains());
        }
        LumenPackProperties properties = LumenPropertiesParser.buildProperties(entries, Map.of(), entries,
                dimensionEntries, options.profiles(), condition -> true, Set.of());
        LumenPassDirectives directives = LumenPassDirectives.parse(properties, this.problems);
        LumenMaterials materials = LumenMaterialsParser.parse(this.source, macros, this.problems);
        LumenPackLoading.throwIfAnyProblem(this.source.name(), this.problems);
        return new LumenPack(this.source.name(), properties,
                new LumenPackConstants(Collections.unmodifiableMap(constants)),
                Collections.unmodifiableMap(drawPrograms), optionSet, materials, List.copyOf(dimensions),
                Collections.unmodifiableMap(computeChains), directives, List.of(), true, menu);
    }

    private JsonObject parseManifest() throws IOException, LumenPackException {
        String text = withoutTrailingCommas(this.source.read(MANIFEST_PATH));
        try (JsonReader reader = new JsonReader(new StringReader(text))) {
            reader.setLenient(true);
            JsonElement element = JsonParser.parseReader(reader);
            if (!element.isJsonObject()) {
                throw invalid("the top level must be an object");
            }
            return element.getAsJsonObject();
        } catch (JsonParseException exception) {
            Throwable cause = exception.getCause() == null ? exception : exception.getCause();
            throw invalid(cause.getMessage());
        }
    }

    static String withoutTrailingCommas(String text) {
        StringBuilder result = new StringBuilder(text.length());
        int pendingComma = -1;
        for (int i = 0; i < text.length(); i++) {
            char character = text.charAt(i);
            if (character == '"' || character == '\'') {
                int end = stringEnd(text, i);
                result.append(text, i, end);
                pendingComma = -1;
                i = end - 1;
            } else if (text.startsWith("//", i) || text.startsWith("/*", i)) {
                int end = text.startsWith("//", i) ? lineEnd(text, i) : commentEnd(text, i);
                result.append(text, i, end);
                i = end - 1;
            } else if (character == ',') {
                pendingComma = result.length();
                result.append(character);
            } else if ((character == ']' || character == '}') && pendingComma >= 0) {
                result.setCharAt(pendingComma, ' ');
                pendingComma = -1;
                result.append(character);
            } else {
                if (!Character.isWhitespace(character)) {
                    pendingComma = -1;
                }
                result.append(character);
            }
        }
        return result.toString();
    }

    private static int stringEnd(String text, int quote) {
        char delimiter = text.charAt(quote);
        for (int i = quote + 1; i < text.length(); i++) {
            if (text.charAt(i) == '\\') {
                i++;
            } else if (text.charAt(i) == delimiter) {
                return i + 1;
            }
        }
        return text.length();
    }

    private static int lineEnd(String text, int from) {
        int newline = text.indexOf('\n', from);
        return newline < 0 ? text.length() : newline;
    }

    private static int commentEnd(String text, int from) {
        int end = text.indexOf("*/", from + 2);
        return end < 0 ? text.length() : end + 2;
    }

    private LumenPackException invalid(String reason) {
        String message = "Shader pack " + this.source.name() + ": " + MANIFEST_FILE + " is not valid JSON5: "
                + reason;
        return new LumenPackException(message, List.of(message));
    }

    private static void readSettings(LumenManifestObject section, Map<String, String> settings,
            LumenOptionSet options, Map<String, String> entries, Map<String, String> constants) {
        for (String key : section.keys()) {
            String setting = settings.get(key);
            if (setting == null) {
                section.problem(key, "is not a known setting");
                continue;
            }
            String value = setting.equals(CLOUDS) ? section.string(key, null) : settingValue(section, key, options);
            if (value == null) {
                continue;
            }
            String expected = setting.equals(CLOUDS) ? "off, fast or fancy"
                    : NUMBER_SETTINGS.contains(setting) ? "a number" : "true or false";
            boolean isValid = setting.equals(CLOUDS) ? CLOUD_MODES.contains(value)
                    : NUMBER_SETTINGS.contains(setting) ? isNumber(value) : BOOLEANS.contains(value);
            if (!isValid) {
                section.problem(key, "must be " + expected + ", got " + value);
            } else if (CONSTANT_SETTINGS.contains(setting)) {
                constants.put(setting, value);
            } else {
                entries.put(setting, value);
            }
        }
    }

    private static String settingValue(LumenManifestObject section, String key, LumenOptionSet options) {
        if (!section.isString(key)) {
            return section.literal(key, null);
        }
        String option = section.string(key, null);
        if (!options.options().containsKey(option)) {
            section.problem(key, "names " + option + ", which is not an option");
            return null;
        }
        return options.value(option);
    }

    private static boolean isNumber(String value) {
        try {
            Double.parseDouble(value);
            return true;
        } catch (NumberFormatException notANumber) {
            return false;
        }
    }

    private static List<String> readDimensions(LumenManifestObject section, Map<String, String> dimensionEntries) {
        List<String> folders = new ArrayList<>();
        for (String folder : section.keys()) {
            List<String> ids = section.strings(folder);
            if (!FOLDER_NAME.matcher(folder).matches()) {
                section.problem(folder, "is not a usable folder name; use letters, digits, _ and -");
            } else if (ids.isEmpty()) {
                section.problem(folder, "must list dimension ids, such as minecraft:the_nether");
            } else {
                dimensionEntries.put("dimension." + folder, String.join(" ", ids));
                folders.add(folder);
            }
        }
        return folders;
    }

    private static void readExpressions(LumenManifestObject section, String keyPrefix, Map<String, String> entries) {
        for (String name : section.keys()) {
            LumenManifestObject definition = section.object(name);
            definition.rejectKeysOtherThan(EXPRESSION_KEYS);
            String type = definition.string("type", null);
            String value = definition.string("value", null);
            if (!LumenManifestOptions.isName(name)) {
                section.problem(name, "is not a valid GLSL name");
            } else if (type == null || !EXPRESSION_TYPES.contains(type)) {
                definition.problem("type", "must be one of " + String.join(", ", EXPRESSION_TYPES));
            } else if (value == null) {
                definition.problem("value", "is required");
            } else {
                entries.put(keyPrefix + type + "." + name, value);
            }
        }
    }
}
