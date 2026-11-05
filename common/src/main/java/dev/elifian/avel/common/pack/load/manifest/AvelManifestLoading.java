package dev.elifian.avel.common.pack.load.manifest;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.google.gson.stream.JsonReader;
import dev.elifian.avel.common.api.menu.AvelMenuStyle;
import dev.elifian.avel.common.avsl.compile.AvslCompiler;
import dev.elifian.avel.common.avsl.compile.AvslPackSource;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.load.AvelOptionSelection;
import dev.elifian.avel.common.pack.load.AvelPackLoading;
import dev.elifian.avel.common.pack.load.include.AvelIncludeResolver;
import dev.elifian.avel.common.pack.load.include.AvelStageSourceReader;
import dev.elifian.avel.common.pack.load.reuse.AvelPackLoadReuse;
import dev.elifian.avel.common.pack.material.AvelMaterials;
import dev.elifian.avel.common.pack.material.AvelMaterialsParser;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramId;
import dev.elifian.avel.common.pack.program.AvelProgramSource;
import dev.elifian.avel.common.pack.properties.AvelPackConstants;
import dev.elifian.avel.common.pack.properties.AvelPackFeature;
import dev.elifian.avel.common.pack.properties.AvelPackFeatures;
import dev.elifian.avel.common.pack.program.AvelDistantHorizonsPrograms;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import dev.elifian.avel.common.pack.properties.AvelPropertiesParser;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.regex.Pattern;

public final class AvelManifestLoading {
    static final String MANIFEST_FILE = "avel.json5";
    static final String MANIFEST_PATH = "shaders/" + MANIFEST_FILE;
    private static final String SHADERS_FOLDER = "shaders";
    private static final int FORMAT = 1;
    private static final int AVSL_FORMAT = 2;
    private static final Set<String> ROOT_KEYS = Set.of("format", "options", "profiles", "screens", "world", "shadow", "uniforms", "variables", "targets", "images", "buffers", "textures", "dimensions", "passes", "menu", "roles");
    private static final Set<String> AVSL_ROOT_KEYS = Set.of("format", "source", "profiles", "screens");
    private static final Map<String, String> WORLD_SETTINGS = sameNames("sun", "moon", "stars", "sky", "clouds", "weather", "weatherParticles", "dynamicHandLight", "vignette", "underwaterOverlay", "separateAo", "oldLighting", "separateEntityDraws", "sunPathRotation");
    private static final Map<String, String> SHADOW_SETTINGS = Map.ofEntries(Map.entry("resolution", "shadowMapResolution"), Map.entry("distance", "shadowDistance"), Map.entry("renderDistanceMul", "shadowDistanceRenderMul"), Map.entry("entityDistanceMul", "entityShadowDistanceMul"), Map.entry("distortion", "shadowDistortion"), Map.entry("hardwareFiltering", "shadowHardwareFiltering"), Map.entry("terrain", "shadowTerrain"), Map.entry("translucent", "shadowTranslucent"), Map.entry("entities", "shadowEntities"), Map.entry("player", "shadowPlayer"), Map.entry("blockEntities", "shadowBlockEntities"), Map.entry("distant", AvelDistantHorizonsPrograms.SHADOW_FLAG));
    private static final Set<String> CONSTANT_SETTINGS = Set.of("sunPathRotation", "shadowMapResolution", "shadowDistance", "shadowDistanceRenderMul", "entityShadowDistanceMul", "shadowDistortion", "shadowHardwareFiltering");
    private static final Set<String> NUMBER_SETTINGS = Set.of("sunPathRotation", "shadowMapResolution", "shadowDistance", "shadowDistanceRenderMul", "entityShadowDistanceMul", "shadowDistortion");
    private static final Set<String> BOOLEANS = Set.of("true", "false");
    private static final String CLOUDS = "clouds";
    private static final Set<String> CLOUD_MODES = Set.of("off", "fast", "fancy");
    private static final Set<String> EXPRESSION_KEYS = Set.of("type", "value");
    private static final Pattern FOLDER_NAME = Pattern.compile("[A-Za-z0-9_-]+");
    private static final List<String> EXPRESSION_TYPES = List.of("bool", "int", "float", "vec2", "vec3", "vec4", "ivec2", "ivec3", "ivec4");

    private final AvelPackSource source;
    private final Map<String, String> environment;
    private final List<String> problems = new ArrayList<>();

    public AvelManifestLoading(AvelPackSource source, Map<String, String> environment) {
        this.source = source;
        this.environment = environment;
    }

    private static Map<String, String> sameNames(String... names) {
        Map<String, String> settings = new LinkedHashMap<>();
        for (String name : names) settings.put(name, name);
        return Collections.unmodifiableMap(settings);
    }

    public static boolean isManifestPack(AvelPackSource source) {
        return source.exists(MANIFEST_PATH);
    }

    public AvelPack load(Map<String, String> optionDefaults, Map<String, String> userValues, String requestedProfile) throws IOException, AvelPackException {
        JsonObject manifest = parseManifest();
        AvelPackSource source = this.source;
        AvslCompiler.Compilation compilation = null;
        JsonElement declaredFormat = manifest.get("format");
        if (declaredFormat != null && declaredFormat.isJsonPrimitive() && Integer.toString(AVSL_FORMAT).equals(declaredFormat.getAsString())) {
            compilation = compileAvsl(manifest);
            manifest = withCompiledSections(manifest, compilation.manifest());
        }
        AvelManifestObject root = AvelManifestObject.root(manifest, this.problems);
        root.rejectKeysOtherThan(ROOT_KEYS);
        String format = root.literal("format", null);
        if (!Integer.toString(FORMAT).equals(format)) root.problem("format", "must be " + FORMAT + ", got " + format);
        AvelManifestOptions options = AvelManifestOptions.parse(root);
        AvelPackLoading.throwIfAnyProblem(this.source.name(), this.problems);
        AvelOptionSelection selection = AvelOptionSelection.select(options.options(), options.profiles(), requestedProfile, optionDefaults, userValues);
        AvelOptionSet optionSet = selection.toOptionSet();
        Map<String, String> macros = selection.propertyMacros(this.environment);
        if (compilation != null) {
            compilation = compilation.withoutUnreadTargets(AvelManifestPasses.conditions(macros, this.problems)::evaluate);
            manifest.add("passes", compilation.manifest().get("passes"));
            if (manifest.has("dimensions")) manifest.add("dimensions", compilation.manifest().get("dimensions"));
            source = new AvslPackSource(this.source, compilation.files());
        }
        Map<String, String> entries = new LinkedHashMap<>(options.layoutEntries());
        if (compilation != null && compilation.samplesRawShadowDepth()) {
            entries.put(AvelPackFeatures.REQUIRED_FEATURES_KEY, AvelPackFeature.SEPARATE_HARDWARE_SAMPLERS.name());
        }
        Map<String, String> constants = new TreeMap<>();
        readSettings(root.object("world"), WORLD_SETTINGS, optionSet, entries, constants);
        readSettings(root.object("shadow"), SHADOW_SETTINGS, optionSet, entries, constants);
        readExpressions(root.object("uniforms"), "uniform.", entries);
        readExpressions(root.object("variables"), "variable.", entries);
        AvelIncludeResolver includeResolver = new AvelIncludeResolver(source, Map.of(), Map.of(), AvelPackLoadReuse.DISABLED);
        AvelStageSourceReader stageReader = new AvelStageSourceReader(includeResolver, macros, this.problems);
        List<String> shaderPaths = source.list(SHADERS_FOLDER);
        AvelManifestPasses passes = new AvelManifestPasses(root, stageReader, shaderPaths, macros);
        passes.read(entries, constants);
        AvelMenuStyle menu = new AvelManifestMenu(root, stageReader, source, Set.copyOf(shaderPaths)).read();
        AvelManifestObject dimensionSection = root.object("dimensions");
        List<AvelDimension> dimensions = new ArrayList<>(List.of(AvelDimension.ROOT));
        Map<AvelDimension, Map<AvelProgramId, AvelProgramSource>> drawPrograms = new LinkedHashMap<>();
        Map<AvelDimension, Map<AvelProgramId, AvelComputeChain>> computeChains = new LinkedHashMap<>();
        drawPrograms.put(AvelDimension.ROOT, passes.drawPrograms());
        computeChains.put(AvelDimension.ROOT, passes.computeChains());
        Map<String, String> dimensionEntries = new LinkedHashMap<>();
        for (String folder : readDimensions(dimensionSection, dimensionEntries)) {
            AvelManifestPasses.FolderPrograms programs = passes.programsIn(folder, dimensionSection);
            AvelDimension dimension = new AvelDimension(folder);
            dimensions.add(dimension);
            drawPrograms.put(dimension, programs.drawPrograms());
            computeChains.put(dimension, programs.computeChains());
        }
        AvelPackProperties properties = AvelPropertiesParser.buildProperties(entries, Map.of(), entries, dimensionEntries, options.profiles(), condition -> true, Set.of());
        AvelPassDirectives directives = AvelPassDirectives.parse(properties, this.problems);
        AvelMaterials materials = AvelMaterialsParser.parse(source, macros, this.problems);
        AvelPackLoading.throwIfAnyProblem(this.source.name(), this.problems);
        return new AvelPack(this.source.name(), properties, new AvelPackConstants(Collections.unmodifiableMap(constants)), Collections.unmodifiableMap(drawPrograms), optionSet, materials, List.copyOf(dimensions), Collections.unmodifiableMap(computeChains), directives, List.of(), true, menu);
    }

    private AvslCompiler.Compilation compileAvsl(JsonObject manifest) throws IOException, AvelPackException {
        for (String key : manifest.keySet()) {
            if (!AVSL_ROOT_KEYS.contains(key)) {
                this.problems.add(MANIFEST_FILE + ": " + key + " belongs in the AvelSL source when format is " + AVSL_FORMAT);
            }
        }
        JsonElement file = manifest.get("source");
        if (file == null || !file.isJsonPrimitive() || !file.getAsJsonPrimitive().isString()) {
            this.problems.add(MANIFEST_FILE + ": source must name the AvelSL file, like \"pack.avsl\"");
        }
        AvelPackLoading.throwIfAnyProblem(this.source.name(), this.problems);
        Set<String> pages = new HashSet<>(Set.of(AvelManifestMenu.MAIN_PAGE));
        JsonElement screens = manifest.get("screens");
        if (screens != null && screens.isJsonObject()) pages.addAll(screens.getAsJsonObject().keySet());
        AvslCompiler.Compilation compilation = AvslCompiler.compile(file.getAsString(), path -> this.source.read(SHADERS_FOLDER + "/" + path), pages, this.problems);
        AvelPackLoading.throwIfAnyProblem(this.source.name(), this.problems);
        return compilation;
    }

    private static JsonObject withCompiledSections(JsonObject manifest, JsonObject compiled) {
        JsonObject merged = manifest.deepCopy();
        merged.remove("source");
        merged.addProperty("format", FORMAT);
        compiled.entrySet().forEach(section -> merged.add(section.getKey(), section.getValue()));
        return merged;
    }

    private JsonObject parseManifest() throws IOException, AvelPackException {
        String text = withoutTrailingCommas(this.source.read(MANIFEST_PATH));
        try (JsonReader reader = new JsonReader(new StringReader(text))) {
            reader.setLenient(true);
            JsonElement element = JsonParser.parseReader(reader);
            if (!element.isJsonObject()) throw invalid("the top level must be an object");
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
                if (!Character.isWhitespace(character)) pendingComma = -1;
                result.append(character);
            }
        }
        return result.toString();
    }

    private static int stringEnd(String text, int quote) {
        char delimiter = text.charAt(quote);
        for (int i = quote + 1; i < text.length(); i++) {
            if (text.charAt(i) == '\\') i++;
            else if (text.charAt(i) == delimiter) return i + 1;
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

    private AvelPackException invalid(String reason) {
        String message = "Shader pack " + this.source.name() + ": " + MANIFEST_FILE + " is not valid JSON5: " + reason;
        return new AvelPackException(message, List.of(message));
    }

    private static void readSettings(AvelManifestObject section, Map<String, String> settings, AvelOptionSet options, Map<String, String> entries, Map<String, String> constants) {
        for (String key : section.keys()) {
            String setting = settings.get(key);
            if (setting == null) {
                section.problem(key, "is not a known setting");
                continue;
            }
            String value = setting.equals(CLOUDS) ? section.string(key, null) : settingValue(section, key, options);
            if (value == null) continue;
            String expected = setting.equals(CLOUDS) ? "off, fast or fancy" : NUMBER_SETTINGS.contains(setting) ? "a number" : "true or false";
            boolean isValid = setting.equals(CLOUDS) ? CLOUD_MODES.contains(value) : NUMBER_SETTINGS.contains(setting) ? isNumber(value) : BOOLEANS.contains(value);
            if (!isValid) section.problem(key, "must be " + expected + ", got " + value);
            else if (CONSTANT_SETTINGS.contains(setting)) constants.put(setting, value);
            else entries.put(setting, value);
        }
    }

    private static String settingValue(AvelManifestObject section, String key, AvelOptionSet options) {
        if (!section.isString(key)) return section.literal(key, null);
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

    private static List<String> readDimensions(AvelManifestObject section, Map<String, String> dimensionEntries) {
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

    private static void readExpressions(AvelManifestObject section, String keyPrefix, Map<String, String> entries) {
        for (String name : section.keys()) {
            AvelManifestObject definition = section.object(name);
            definition.rejectKeysOtherThan(EXPRESSION_KEYS);
            String type = definition.string("type", null);
            String value = definition.string("value", null);
            if (!AvelManifestOptions.isName(name)) {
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
