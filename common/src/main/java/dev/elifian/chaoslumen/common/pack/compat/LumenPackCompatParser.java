package dev.elifian.chaoslumen.common.pack.compat;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import dev.elifian.chaoslumen.common.api.control.LumenElementMode;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferChannel;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.api.surface.LumenSurfaceEncoding;
import dev.elifian.chaoslumen.common.api.surface.LumenSurfaceField;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public final class LumenPackCompatParser {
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
    private static final List<LumenElementMode> REPLACED_MODES = List.of(LumenElementMode.VANILLA,
            LumenElementMode.MOD, LumenElementMode.HIDDEN);

    private LumenPackCompatParser() {
    }

    public static LumenPackCompatMapping parse(String origin, String packKey, String json) {
        JsonObject root = object(origin, parseJson(json));
        Map<LumenCompatSection<?>, Object> sections = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> entry : root.entrySet()) {
            String key = entry.getKey();
            if (key.equals(VERSIONS_KEY) || key.equals(SHA256_KEY)) {
                continue;
            }
            LumenCompatSection<?> section = LumenCompatSections.byKey(key);
            if (section == null) {
                throw new IllegalArgumentException("unknown key '" + key + "', expected " + VERSIONS_KEY + ", "
                        + SHA256_KEY + " or one of " + LumenCompatSections.keys());
            }
            sections.put(section, section.parser().parse(origin, entry.getValue()));
        }
        return new LumenPackCompatMapping(origin, packKey, lowercaseStrings(root, VERSIONS_KEY),
                lowercaseStrings(root, SHA256_KEY), Collections.unmodifiableMap(sections));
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
        if (value == null) {
            return List.of();
        }
        if (!value.isJsonArray()) {
            throw new IllegalArgumentException("'" + key + "' must be a list of strings");
        }
        List<String> strings = new ArrayList<>();
        for (JsonElement entry : (JsonArray) value) {
            strings.add(string(key, entry).toLowerCase(Locale.ROOT));
        }
        return List.copyOf(strings);
    }

    static List<LumenPackCompatMapping.ElementMapping> elements(JsonElement value) {
        Map<LumenSkyElement, LumenPackCompatMapping.ElementMapping> elements = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> element : object(ELEMENTS_KEY, value).entrySet()) {
            LumenSkyElement skyElement = skyElement(element.getKey());
            LumenPackCompatMapping.ElementMapping mapping = new LumenPackCompatMapping.ElementMapping(skyElement,
                    optionsByMode(skyElement, object(element.getKey(), element.getValue())));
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
                throw new IllegalArgumentException(key + " has unknown key '" + sectionKey + "', expected '"
                        + OPTIONS_KEY + "'");
            }
        }
        return section.has(OPTIONS_KEY) ? options(key, section) : Map.of();
    }

    static Map<String, List<LumenSourcePatch>> patches(JsonElement value) {
        Map<String, List<LumenSourcePatch>> patchesByFile = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> file : object(PATCHES_KEY, value).entrySet()) {
            String path = PATCHES_KEY + "." + file.getKey();
            if (!file.getValue().isJsonArray()) {
                throw new IllegalArgumentException(path + " must be a JSON array");
            }
            List<LumenSourcePatch> patches = new ArrayList<>();
            for (JsonElement patch : file.getValue().getAsJsonArray()) {
                JsonObject edit = object(path, patch);
                JsonElement find = edit.get(FIND_KEY);
                JsonElement replace = edit.get(REPLACE_KEY);
                if (find == null || replace == null || edit.size() != 2) {
                    throw new IllegalArgumentException(path + " entries need exactly '" + FIND_KEY + "' and '"
                            + REPLACE_KEY + "'");
                }
                patches.add(new LumenSourcePatch(string(path, find), string(path, replace)));
            }
            patchesByFile.put(file.getKey(), List.copyOf(patches));
        }
        return Collections.unmodifiableMap(patchesByFile);
    }

    static LumenGbufferLayout gbuffer(String origin, JsonElement value) {
        boolean isForwardLit = true;
        Map<LumenSurfaceField, LumenGbufferChannel> channels = new EnumMap<>(LumenSurfaceField.class);
        for (Map.Entry<String, JsonElement> entry : object(GBUFFER_KEY, value).entrySet()) {
            if (entry.getKey().equals(FORWARD_LIT_KEY)) {
                isForwardLit = bool(GBUFFER_KEY + "." + FORWARD_LIT_KEY, entry.getValue());
                continue;
            }
            LumenSurfaceField field = surfaceField(entry.getKey());
            channels.put(field, channel(field, GBUFFER_KEY + "." + entry.getKey(), entry.getValue()));
        }
        return new LumenGbufferLayout(channels, isForwardLit, origin);
    }

    private static LumenGbufferChannel channel(LumenSurfaceField field, String path, JsonElement value) {
        JsonObject channel = object(path, value);
        for (String key : channel.keySet()) {
            if (!CHANNEL_KEYS.contains(key)) {
                throw new IllegalArgumentException(path + " has unknown key '" + key + "', expected one of "
                        + CHANNEL_KEYS);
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
            return new LumenGbufferChannel(field, integer(path + "." + TARGET_KEY, target),
                    string(path + "." + COMPONENTS_KEY, components).toLowerCase(Locale.ROOT),
                    encoding == null ? LumenSurfaceEncoding.RAW : encoding(path, string(path, encoding)),
                    space != null && isViewSpace(path, string(path + "." + SPACE_KEY, space)));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(path + ": " + exception.getMessage(), exception);
        }
    }

    private static LumenSurfaceField surfaceField(String name) {
        try {
            return LumenSurfaceField.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("unknown G-buffer field '" + name + "', expected " + FORWARD_LIT_KEY
                    + " or one of " + List.of(LumenSurfaceField.values()), exception);
        }
    }

    private static LumenSurfaceEncoding encoding(String path, String name) {
        try {
            return LumenSurfaceEncoding.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException(path + " has unknown encoding '" + name + "', expected one of "
                    + List.of(LumenSurfaceEncoding.values()), exception);
        }
    }

    private static boolean isViewSpace(String path, String space) {
        if (!space.equals(VIEW_SPACE) && !space.equals(WORLD_SPACE)) {
            throw new IllegalArgumentException(path + "." + SPACE_KEY + " must be '" + WORLD_SPACE + "' or '"
                    + VIEW_SPACE + "'");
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

    private static Map<LumenElementMode, Map<String, String>> optionsByMode(LumenSkyElement element,
            JsonObject states) {
        Map<LumenElementMode, Map<String, String>> optionsByMode = new EnumMap<>(LumenElementMode.class);
        JsonElement replaced = states.get(REPLACED_STATE);
        if (replaced != null) {
            Map<String, String> options = options(element + "." + REPLACED_STATE, replaced);
            for (LumenElementMode mode : REPLACED_MODES) {
                optionsByMode.put(mode, options);
            }
        }
        for (Map.Entry<String, JsonElement> state : states.entrySet()) {
            if (!state.getKey().equals(REPLACED_STATE)) {
                optionsByMode.put(mode(element, state.getKey()),
                        options(element + "." + state.getKey(), state.getValue()));
            }
        }
        return Collections.unmodifiableMap(optionsByMode);
    }

    private static Map<String, String> options(String path, JsonElement state) {
        JsonElement options = object(path, state).get(OPTIONS_KEY);
        if (options == null) {
            throw new IllegalArgumentException(path + " has no '" + OPTIONS_KEY + "'");
        }
        Map<String, String> valueByOption = new LinkedHashMap<>();
        for (Map.Entry<String, JsonElement> option : object(path + "." + OPTIONS_KEY, options).entrySet()) {
            valueByOption.put(option.getKey(), string(path + "." + option.getKey(), option.getValue()));
        }
        return Collections.unmodifiableMap(valueByOption);
    }

    private static LumenSkyElement skyElement(String name) {
        try {
            return LumenSkyElement.valueOf(name.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("unknown element '" + name + "', expected one of "
                    + List.of(LumenSkyElement.values()), exception);
        }
    }

    private static LumenElementMode mode(LumenSkyElement element, String state) {
        for (LumenElementMode mode : REPLACED_MODES) {
            if (mode.name().equalsIgnoreCase(state)) {
                return mode;
            }
        }
        throw new IllegalArgumentException("unknown state '" + state + "' of " + element + ", expected "
                + REPLACED_STATE + ", hidden, vanilla or mod");
    }

    private static JsonObject object(String path, JsonElement value) {
        if (!value.isJsonObject()) {
            throw new IllegalArgumentException(path + " must be a JSON object");
        }
        return value.getAsJsonObject();
    }

    private static String string(String path, JsonElement value) {
        if (!value.isJsonPrimitive()) {
            throw new IllegalArgumentException(path + " must be a string, number or boolean");
        }
        return value.getAsString();
    }
}
