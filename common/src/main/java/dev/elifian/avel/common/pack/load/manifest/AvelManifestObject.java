package dev.elifian.avel.common.pack.load.manifest;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

final class AvelManifestObject {
    private final String path;
    private final JsonObject json;
    private final List<String> problems;

    private AvelManifestObject(String path, JsonObject json, List<String> problems) {
        this.path = path;
        this.json = json;
        this.problems = problems;
    }

    static AvelManifestObject root(JsonObject json, List<String> problems) {
        return new AvelManifestObject("", json, problems);
    }

    String path() {
        return this.path;
    }

    String pathOf(String key) {
        return this.path.isEmpty() ? key : this.path + "." + key;
    }

    void problem(String key, String message) {
        this.problems.add(AvelManifestLoading.MANIFEST_FILE + ": " + pathOf(key) + " " + message);
    }

    List<String> problems() {
        return this.problems;
    }

    boolean has(String key) {
        return this.json.has(key) && !this.json.get(key).isJsonNull();
    }

    JsonElement get(String key) {
        return this.json.get(key);
    }

    Set<String> keys() {
        return this.json.keySet();
    }

    void rejectKeysOtherThan(Set<String> known) {
        for (String key : this.json.keySet()) {
            if (!known.contains(key)) problem(key, "is not a known key");
        }
    }

    AvelManifestObject object(String key) {
        if (!has(key)) return new AvelManifestObject(pathOf(key), new JsonObject(), this.problems);
        JsonElement element = this.json.get(key);
        if (!element.isJsonObject()) {
            problem(key, "must be an object");
            return new AvelManifestObject(pathOf(key), new JsonObject(), this.problems);
        }
        return new AvelManifestObject(pathOf(key), element.getAsJsonObject(), this.problems);
    }

    List<AvelManifestObject> objectList(String key) {
        if (!has(key)) return List.of();
        JsonElement element = this.json.get(key);
        if (!element.isJsonArray()) {
            problem(key, "must be a list");
            return List.of();
        }
        List<AvelManifestObject> objects = new ArrayList<>();
        JsonArray array = element.getAsJsonArray();
        for (int i = 0; i < array.size(); i++) {
            String itemPath = pathOf(key) + "[" + i + "]";
            if (array.get(i).isJsonObject()) {
                objects.add(new AvelManifestObject(itemPath, array.get(i).getAsJsonObject(), this.problems));
            } else {
                this.problems.add(AvelManifestLoading.MANIFEST_FILE + ": " + itemPath + " must be an object");
            }
        }
        return objects;
    }

    String string(String key, String fallback) {
        if (!has(key)) return fallback;
        JsonElement element = this.json.get(key);
        if (!element.isJsonPrimitive() || !element.getAsJsonPrimitive().isString()) {
            problem(key, "must be a string");
            return fallback;
        }
        return element.getAsString();
    }

    String literal(String key, String fallback) {
        if (!has(key)) return fallback;
        JsonElement element = this.json.get(key);
        if (!element.isJsonPrimitive()) {
            problem(key, "must be a string, number or boolean");
            return fallback;
        }
        return element.getAsString();
    }

    boolean bool(String key, boolean fallback) {
        if (!has(key)) return fallback;
        JsonElement element = this.json.get(key);
        if (!isBoolean(element)) {
            problem(key, "must be true or false");
            return fallback;
        }
        return element.getAsBoolean();
    }

    boolean isString(String key) {
        JsonElement element = this.json.get(key);
        return element != null && element.isJsonPrimitive() && element.getAsJsonPrimitive().isString();
    }

    List<String> strings(String key) {
        return literals(key, true);
    }

    List<String> literals(String key) {
        return literals(key, false);
    }

    private List<String> literals(String key, boolean stringsOnly) {
        if (!has(key)) return List.of();
        JsonElement element = this.json.get(key);
        if (!element.isJsonArray()) {
            problem(key, "must be a list");
            return List.of();
        }
        JsonArray array = element.getAsJsonArray();
        List<String> values = new ArrayList<>(array.size());
        for (JsonElement item : array) {
            boolean isAccepted = item.isJsonPrimitive() && (!stringsOnly || item.getAsJsonPrimitive().isString());
            if (!isAccepted) {
                problem(key, stringsOnly ? "must list strings" : "must list strings, numbers or booleans");
                return List.of();
            }
            values.add(item.getAsString());
        }
        return values;
    }

    static boolean isBoolean(JsonElement element) {
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isBoolean();
    }

    static boolean isNumber(JsonElement element) {
        return element.isJsonPrimitive() && element.getAsJsonPrimitive().isNumber();
    }

    static JsonPrimitive primitive(JsonElement element) {
        return element.isJsonPrimitive() ? element.getAsJsonPrimitive() : null;
    }
}
