package dev.elifian.avel.common.pack.compat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.elifian.avel.common.api.control.AvelElementMode;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.api.surface.AvelGbufferChannel;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.api.surface.AvelSurfaceEncoding;
import dev.elifian.avel.common.api.surface.AvelSurfaceField;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class AvelPackCompatParser {
    private static final String VERSIONS_KEY = "versions";
    private static final String SHA256_KEY = "sha256";
    private static final String ELEMENTS_KEY = "elements";
    private static final String OPTIONS_KEY = "options";
    private static final String GBUFFER_KEY = "gbuffer";
    private static final String FORWARD_LIT_KEY = "forwardLit";
    private static final String TARGET_KEY = "target";
    private static final String COMPONENTS_KEY = "components";
    private static final String ENCODING_KEY = "encoding";
    private static final String SPACE_KEY = "space";
    private static final String VIEW_SPACE = "view";
    private static final String WORLD_SPACE = "world";
    private static final Set<String> CHANNEL_KEYS = Set.of(TARGET_KEY, COMPONENTS_KEY, ENCODING_KEY, SPACE_KEY);
    private static final String REPLACED_STATE = "replaced";
    private static final String PATCHES_KEY = "patches";
    private static final String FIND_KEY = "find";
    private static final String REPLACE_KEY = "replace";
    private static final String BEFORE_KEY = "before";
    private static final String AFTER_KEY = "after";
    private static final String REGEX_KEY = "regex";
    private static final List<String> EDIT_KEYS = List.of(REPLACE_KEY, BEFORE_KEY, AFTER_KEY);
    private static final String MATCH_REFERENCE = "$0";
    private static final List<AvelElementMode> REPLACED_MODES = List.of(AvelElementMode.VANILLA, AvelElementMode.MOD, AvelElementMode.HIDDEN);

    private AvelPackCompatParser() {
    }

    public static AvelPackCompatMapping parse(String origin, String packKey, String json) {
        JsonObject root = object(origin, parseJson(json));
        Map<AvelCompatSection<?>, Object> sections = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            String key = entry.getKey();
            if (key.equals(VERSIONS_KEY) || key.equals(SHA256_KEY)) continue;
            AvelCompatSection<?> section = AvelCompatSections.byKey(key);
            if (section == null) {
                throw new IllegalArgumentException("unknown key '" + key + "', expected " + VERSIONS_KEY + ", " + SHA256_KEY + " or one of " + AvelCompatSections.keys());
            }
            sections.put(section, section.parser().parse(origin, entry.getValue()));
        }
        return new AvelPackCompatMapping(origin, packKey, lowercaseStrings(root, VERSIONS_KEY), lowercaseStrings(root, SHA256_KEY), Collections.unmodifiableMap(sections));
    }

    private static JsonElement parseJson(String json) {
        try {
            return JsonParser.parseString(json);
        } catch (JsonParseException exception) {
            throw new IllegalArgumentException("malformed JSON: " + exception.getMessage(), exception);
        }
    }

    private static List<String> lowercaseStrings(JsonObject root, String key) {
        JsonElement value = root.get(key);
        if (value == null) return List.of();
        if (!value.isJsonArray()) throw new IllegalArgumentException("'" + key + "' must be a list of strings");
        List<String> strings = new ArrayList<>();
        for (JsonElement entry : (JsonArray) value) strings.add(string(key, entry).toLowerCase(Locale.ROOT));
        return List.copyOf(strings);
    }

    static List<AvelPackCompatMapping.ElementMapping> elements(JsonElement value) {
        Map<AvelSkyElement, AvelPackCompatMapping.ElementMapping> elements = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> element : object(ELEMENTS_KEY, value).entrySet()) {
            AvelSkyElement skyElement = skyElement(element.getKey());
            Map<AvelElementMode, Map<String, String>> optionsByMode = optionsByMode(skyElement, object(element.getKey(), element.getValue()));
            AvelPackCompatMapping.ElementMapping mapping = new AvelPackCompatMapping.ElementMapping(skyElement, optionsByMode);
            if (elements.put(skyElement, mapping) != null) {
                throw new IllegalArgumentException("element " + skyElement + " is mapped twice");
            }
        }
        return List.copyOf(elements.values());
    }

    static Map<String, String> optionsSection(String key, JsonElement value) {
        JsonObject section = object(key, value);
        for (String sectionKey : section.keySet()) {
            if (!sectionKey.equals(OPTIONS_KEY)) {
                throw new IllegalArgumentException(key + " has unknown key '" + sectionKey + "', expected '" + OPTIONS_KEY + "'");
            }
        }
        return section.has(OPTIONS_KEY) ? options(key, section) : Map.of();
    }

    static List<AvelSourcePatch> patches(JsonElement value) {
        List<AvelSourcePatch> patches = new ArrayList<>();
        for (Map.Entry<String, JsonElement> file : object(PATCHES_KEY, value).entrySet()) {
            String path = PATCHES_KEY + "." + file.getKey();
            if (!file.getValue().isJsonArray()) throw new IllegalArgumentException(path + " must be a JSON array");
            Pattern filePattern = AvelSourcePatch.glob(file.getKey());
            for (JsonElement patch : file.getValue().getAsJsonArray()) {
                patches.add(patch(path, file.getKey(), filePattern, object(path, patch)));
            }
        }
        return List.copyOf(patches);
    }

    private static AvelSourcePatch patch(String path, String files, Pattern filePattern, JsonObject patch) {
        String editKey = null;
        for (String key : patch.keySet()) {
            if (key.equals(FIND_KEY) || key.equals(REGEX_KEY)) continue;
            if (!EDIT_KEYS.contains(key)) {
                throw new IllegalArgumentException(path + " has unknown key '" + key + "', expected '" + FIND_KEY + "', '" + REGEX_KEY + "' or one of " + EDIT_KEYS);
            }
            if (editKey != null) throw new IllegalArgumentException(path + " entries take only one of " + EDIT_KEYS);
            editKey = key;
        }
        JsonElement find = patch.get(FIND_KEY);
        if (find == null || editKey == null) {
            throw new IllegalArgumentException(path + " entries need '" + FIND_KEY + "' and one of " + EDIT_KEYS);
        }
        boolean isRegex = patch.has(REGEX_KEY) && bool(path + "." + REGEX_KEY, patch.get(REGEX_KEY));
        String findText = text(path + "." + FIND_KEY, find);
        String editText = text(path + "." + editKey, patch.get(editKey));
        Pattern findPattern = isRegex ? Pattern.compile(findText, Pattern.MULTILINE) : Pattern.compile(findText, Pattern.LITERAL);
        String insertion = isRegex ? editText : Matcher.quoteReplacement(editText);
        String replacement = switch (editKey) {
            case BEFORE_KEY -> insertion + MATCH_REFERENCE;
            case AFTER_KEY -> MATCH_REFERENCE + insertion;
            default -> insertion;
        };
        return new AvelSourcePatch(files, filePattern, findPattern, replacement);
    }

    private static String text(String path, JsonElement value) {
        if (!value.isJsonArray()) return string(path, value);
        StringBuilder lines = new StringBuilder();
        for (JsonElement line : value.getAsJsonArray()) lines.append(string(path, line)).append('\n');
        return lines.toString();
    }

    static AvelGbufferLayout gbuffer(String origin, JsonElement value) {
        boolean isForwardLit = true;
        Map<AvelSurfaceField, AvelGbufferChannel> channels = new EnumMap<>(AvelSurfaceField.class);
        for (Map.Entry<String, JsonElement> entry : object(GBUFFER_KEY, value).entrySet()) {
            if (entry.getKey().equals(FORWARD_LIT_KEY)) {
                isForwardLit = bool(GBUFFER_KEY + "." + FORWARD_LIT_KEY, entry.getValue());
                continue;
            }
            AvelSurfaceField field = surfaceField(entry.getKey());
            channels.put(field, channel(field, GBUFFER_KEY + "." + entry.getKey(), entry.getValue()));
        }
        return new AvelGbufferLayout(channels, isForwardLit, false, origin);
    }

    private static AvelGbufferChannel channel(AvelSurfaceField field, String path, JsonElement value) {
        JsonObject channel = object(path, value);
        for (String key : channel.keySet()) {
            if (!CHANNEL_KEYS.contains(key)) {
                throw new IllegalArgumentException(path + " has unknown key '" + key + "', expected one of " + CHANNEL_KEYS);
            }
        }
        JsonElement target = channel.get(TARGET_KEY);
        JsonElement components = channel.get(COMPONENTS_KEY);
        if (target == null || components == null) {
            throw new IllegalArgumentException(path + " needs '" + TARGET_KEY + "' and '" + COMPONENTS_KEY + "'");
        }
        JsonElement encoding = channel.get(ENCODING_KEY);
        JsonElement space = channel.get(SPACE_KEY);
        try {
            return new AvelGbufferChannel(field, integer(path + "." + TARGET_KEY, target), string(path + "." + COMPONENTS_KEY, components).toLowerCase(Locale.ROOT), encoding == null ? AvelSurfaceEncoding.RAW : encoding(path, string(path, encoding)), space != null && isViewSpace(path, string(path + "." + SPACE_KEY, space)));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(path + ": " + exception.getMessage(), exception);
        }
    }

    private static AvelSurfaceField surfaceField(String name) {
        try {
            return AvelSurfaceField.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("unknown G-buffer field '" + name + "', expected " + FORWARD_LIT_KEY + " or one of " + List.of(AvelSurfaceField.values()), exception);
        }
    }

    private static AvelSurfaceEncoding encoding(String path, String name) {
        try {
            return AvelSurfaceEncoding.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(path + " has unknown encoding '" + name + "', expected one of " + List.of(AvelSurfaceEncoding.values()), exception);
        }
    }

    private static boolean isViewSpace(String path, String space) {
        if (!space.equals(VIEW_SPACE) && !space.equals(WORLD_SPACE)) {
            throw new IllegalArgumentException(path + "." + SPACE_KEY + " must be '" + WORLD_SPACE + "' or '" + VIEW_SPACE + "'");
        }
        return space.equals(VIEW_SPACE);
    }

    private static int integer(String path, JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(path + " must be a number");
        }
        return value.getAsInt();
    }

    static boolean bool(String path, JsonElement value) {
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException(path + " must be true or false");
        }
        return value.getAsBoolean();
    }

    private static Map<AvelElementMode, Map<String, String>> optionsByMode(AvelSkyElement element, JsonObject states) {
        Map<AvelElementMode, Map<String, String>> optionsByMode = new EnumMap<>(AvelElementMode.class);
        JsonElement replaced = states.get(REPLACED_STATE);
        if (replaced != null) {
            Map<String, String> options = options(element + "." + REPLACED_STATE, replaced);
            for (AvelElementMode mode : REPLACED_MODES) optionsByMode.put(mode, options);
        }
        for (Map.Entry<String, JsonElement> state : states.entrySet()) {
            if (!state.getKey().equals(REPLACED_STATE)) {
                optionsByMode.put(mode(element, state.getKey()), options(element + "." + state.getKey(), state.getValue()));
            }
        }
        return Collections.unmodifiableMap(optionsByMode);
    }

    private static Map<String, String> options(String path, JsonElement state) {
        JsonElement options = object(path, state).get(OPTIONS_KEY);
        if (options == null) throw new IllegalArgumentException(path + " has no '" + OPTIONS_KEY + "'");
        Map<String, String> valueByOption = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> option : object(path + "." + OPTIONS_KEY, options).entrySet()) {
            valueByOption.put(option.getKey(), string(path + "." + option.getKey(), option.getValue()));
        }
        return Collections.unmodifiableMap(valueByOption);
    }

    private static AvelSkyElement skyElement(String name) {
        try {
            return AvelSkyElement.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("unknown element '" + name + "', expected one of " + List.of(AvelSkyElement.values()), exception);
        }
    }

    private static AvelElementMode mode(AvelSkyElement element, String state) {
        for (AvelElementMode mode : REPLACED_MODES) {
            if (mode.name().equalsIgnoreCase(state)) return mode;
        }
        throw new IllegalArgumentException("unknown state '" + state + "' of " + element + ", expected " + REPLACED_STATE + ", hidden, vanilla or mod");
    }

    private static JsonObject object(String path, JsonElement value) {
        if (!value.isJsonObject()) throw new IllegalArgumentException(path + " must be a JSON object");
        return value.getAsJsonObject();
    }

    private static String string(String path, JsonElement value) {
        if (!value.isJsonPrimitive()) throw new IllegalArgumentException(path + " must be a string, number or boolean");
        return value.getAsString();
    }
}
