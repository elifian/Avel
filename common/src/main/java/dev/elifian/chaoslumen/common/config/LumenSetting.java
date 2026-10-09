package dev.elifian.chaoslumen.common.config;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.elifian.chaoslumen.common.ChaosLumen;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.function.UnaryOperator;

public final class LumenSetting<T> {
    private final String key;
    private final String comment;
    private final T defaultValue;
    private final Function<JsonElement, T> reader;
    private final Function<T, JsonElement> writer;
    private final UnaryOperator<T> normalizer;

    private LumenSetting(String key, String comment, T defaultValue, Function<JsonElement, T> reader,
            Function<T, JsonElement> writer, UnaryOperator<T> normalizer) {
        this.key = key;
        this.comment = comment;
        this.defaultValue = defaultValue;
        this.reader = reader;
        this.writer = writer;
        this.normalizer = normalizer;
    }

    public static LumenSetting<Boolean> flag(String key, boolean defaultValue, String comment) {
        return new LumenSetting<>(key, comment, defaultValue, JsonElement::getAsBoolean, JsonPrimitive::new,
                UnaryOperator.identity());
    }

    public static LumenSetting<Integer> integer(String key, int defaultValue, String comment) {
        return new LumenSetting<>(key, comment, defaultValue, JsonElement::getAsInt, JsonPrimitive::new,
                UnaryOperator.identity());
    }

    public static LumenSetting<Integer> integer(String key, int defaultValue, int min, int max, String comment) {
        return integer(key, defaultValue, comment).normalizedBy(value -> Math.max(min, Math.min(max, value)));
    }

    public static LumenSetting<Float> decimal(String key, float defaultValue, String comment) {
        return new LumenSetting<>(key, comment, defaultValue, JsonElement::getAsFloat, JsonPrimitive::new,
                UnaryOperator.identity());
    }

    public static LumenSetting<String> name(String key, String comment) {
        return new LumenSetting<>(key, comment, null, json -> json.isJsonNull() ? null : json.getAsString(),
                value -> value == null ? JsonNull.INSTANCE : new JsonPrimitive(value), UnaryOperator.identity());
    }

    public static LumenSetting<Set<String>> names(String key, String comment) {
        return new LumenSetting<>(key, comment, Set.of(), LumenSetting::readNames, LumenSetting::writeNames,
                LumenSetting::sortedNames);
    }

    public static LumenSetting<Map<String, Set<String>>> namesByOwner(String key, String comment) {
        return new LumenSetting<>(key, comment, Map.of(), LumenSetting::readNamesByOwner,
                LumenSetting::writeNamesByOwner, LumenSetting::sortedNamesByOwner);
    }

    public LumenSetting<T> normalizedBy(UnaryOperator<T> normalizer) {
        return new LumenSetting<>(this.key, this.comment, this.defaultValue, this.reader, this.writer,
                value -> normalizer.apply(this.normalizer.apply(value)));
    }

    public String key() {
        return this.key;
    }

    public String comment() {
        return this.comment;
    }

    public T defaultValue() {
        return this.defaultValue;
    }

    T normalize(T value) {
        return this.normalizer.apply(value);
    }

    T read(JsonElement json) {
        try {
            return normalize(this.reader.apply(json));
        } catch (RuntimeException exception) {
            ChaosLumen.LOGGER.warn("Ignoring malformed setting {}: {}", this.key, json);
            return this.defaultValue;
        }
    }

    JsonElement write(T value) {
        return this.writer.apply(value);
    }

    private static Set<String> readNames(JsonElement json) {
        Set<String> names = new TreeSet<>();
        for (JsonElement element : json.getAsJsonArray()) {
            names.add(element.getAsString());
        }
        return names;
    }

    private static JsonElement writeNames(Set<String> names) {
        JsonArray array = new JsonArray();
        names.forEach(array::add);
        return array;
    }

    private static Set<String> sortedNames(Set<String> names) {
        return Collections.unmodifiableSet(new TreeSet<>(names));
    }

    private static Map<String, Set<String>> readNamesByOwner(JsonElement json) {
        Map<String, Set<String>> namesByOwner = new TreeMap<>();
        for (Map.Entry<String, JsonElement> owner : json.getAsJsonObject().entrySet()) {
            namesByOwner.put(owner.getKey(), readNames(owner.getValue()));
        }
        return namesByOwner;
    }

    private static JsonElement writeNamesByOwner(Map<String, Set<String>> namesByOwner) {
        JsonObject object = new JsonObject();
        namesByOwner.forEach((owner, names) -> object.add(owner, writeNames(names)));
        return object;
    }

    private static Map<String, Set<String>> sortedNamesByOwner(Map<String, Set<String>> namesByOwner) {
        Map<String, Set<String>> sorted = new TreeMap<>();
        namesByOwner.forEach((owner, names) -> {
            if (!names.isEmpty()) {
                sorted.put(owner, sortedNames(names));
            }
        });
        return Collections.unmodifiableMap(sorted);
    }
}
