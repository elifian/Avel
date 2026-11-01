package dev.elifian.avel.common.avsl.convert;

import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;
import dev.elifian.avel.common.pack.option.AvelOptionSet.Kind;
import dev.elifian.avel.common.pack.properties.AvelPackProperties;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

final class AvslClassicOptions {
    static final Pattern NUMBER = Pattern.compile("-?(\\d+\\.?\\d*|\\.\\d+)([eE][-+]?\\d+)?[fF]?");
    private static final Pattern INTEGER = Pattern.compile("-?\\d+");

    final Set<String> defineNames = new LinkedHashSet<>();
    final Set<String> constantNames = new LinkedHashSet<>();
    final Map<String, String> defaults = new HashMap<>();
    private final Map<String, AvelOption> options = new LinkedHashMap<>();
    private final Map<String, String> valueMacros = new LinkedHashMap<>();
    private final AvelPackProperties properties;
    private final Map<String, String> temporalOptions;
    private final List<String> notes;

    AvslClassicOptions(AvelPack pack, Map<String, String> temporalOptions, List<String> notes) {
        this.properties = pack.properties();
        this.temporalOptions = temporalOptions;
        this.notes = notes;
        Set<String> placed = new LinkedHashSet<>(this.properties.sliders());
        this.properties.screens().values().forEach(placed::addAll);
        this.properties.profiles().values().forEach(profile -> placed.addAll(profile.keySet()));
        for (AvelOption option : pack.options().options().values()) {
            this.defaults.put(option.name(), option.defaultValue());
            if (isUnplaced(option, placed)) continue;
            this.options.put(option.name(), option);
            if (option.kind() == Kind.CONSTANT) this.constantNames.add(option.name());
            else this.defineNames.add(option.name());
        }
    }

    private static boolean isUnplaced(AvelOption option, Set<String> placed) {
        boolean isFixed = option.kind() == Kind.TOGGLE || option.kind() == Kind.CONSTANT;
        return isFixed && !placed.isEmpty() && !placed.contains("*") && !placed.contains(option.name());
    }

    boolean contains(String name) {
        return this.options.containsKey(name);
    }

    void collectValueMacros(AvslClassicPreprocessor preprocessor) {
        for (AvelOption option : this.options.values()) {
            String value = option.defaultValue();
            String expanded = NUMBER.matcher(value).matches() ? value : preprocessor.expanded(value);
            if (!expanded.equals(value)) this.valueMacros.putIfAbsent(value, expanded);
        }
    }

    static String optionValue(String type, String value) {
        String number = value.endsWith("f") || value.endsWith("F") ? value.substring(0, value.length() - 1) : value;
        if (type.equals("float") && !number.contains(".") && !number.contains("e") && !number.contains("E")) {
            return number + ".0";
        }
        return type.equals("bool") ? value : number;
    }

    void appendDeclarations(StringBuilder text) {
        for (AvelOption option : this.options.values()) {
            List<String> values = new ArrayList<>(option.allowed());
            String defaultValue = this.temporalOptions.getOrDefault(option.name(), option.defaultValue());
            if (!values.contains(defaultValue)) values.add(0, defaultValue);
            String type = optionType(option, values);
            if (type == null) appendDefine(text, option, defaultValue);
            else appendOption(text, option, type, defaultValue, values);
        }
        if (!this.options.isEmpty()) text.append('\n');
    }

    private void appendDefine(StringBuilder text, AvelOption option, String defaultValue) {
        String valueMacro = this.valueMacros.get(defaultValue);
        if (valueMacro != null) {
            text.append("#define ").append(defaultValue).append(' ').append(valueMacro).append('\n');
        }
        text.append("#define ").append(option.name()).append(' ').append(defaultValue).append('\n');
        this.notes.add(option.sourcePath() + ": option " + option.name() + " has values AvelSL options can't hold; kept as #define " + option.name() + " " + defaultValue);
    }

    private void appendOption(StringBuilder text, AvelOption option, String type, String defaultValue, List<String> values) {
        if (!defaultValue.equals(option.defaultValue())) {
            this.notes.add(option.name() + " defaults to " + defaultValue + ": Avel's temporal upscaler does the antialiasing");
        }
        text.append("option ").append(type).append(' ').append(option.name()).append(" = ").append(optionValue(type, defaultValue));
        if (!type.equals("bool")) {
            text.append(" values(").append(String.join(", ", values.stream().map(value -> optionValue(type, value)).toList())).append(')');
            if (this.properties.sliders().contains(option.name())) text.append(" slider");
        }
        text.append(";\n");
    }

    private static String optionType(AvelOption option, List<String> values) {
        if (option.kind() == Kind.TOGGLE || option.isBoolean()) return "bool";
        boolean isInteger = true;
        for (String value : values) {
            if (!NUMBER.matcher(value).matches()) return null;
            if (!INTEGER.matcher(value).matches()) isInteger = false;
        }
        return isInteger ? "int" : "float";
    }

    private String optionType(AvelOption option) {
        List<String> values = new ArrayList<>(option.allowed());
        values.add(option.defaultValue());
        return optionType(option, values);
    }

    private boolean isAvelOption(String name) {
        AvelOption option = this.options.get(name);
        return option != null && optionType(option) != null;
    }

    String manifest() {
        JsonObject manifest = new JsonObject();
        manifest.addProperty("format", 2);
        manifest.addProperty("source", "pack.avsl");
        JsonObject profiles = profiles();
        if (profiles.size() > 0) manifest.add("profiles", profiles);
        JsonObject screens = screens(profiles.size() > 0);
        if (screens.size() > 0) manifest.add("screens", screens);
        return new GsonBuilder().setPrettyPrinting().create().toJson(manifest) + "\n";
    }

    private JsonObject profiles() {
        JsonObject profiles = new JsonObject();
        for (Map.Entry<String, Map<String, String>> profile : this.properties.profiles().entrySet()) {
            JsonObject values = new JsonObject();
            for (Map.Entry<String, String> value : profile.getValue().entrySet()) {
                AvelOption option = this.options.get(value.getKey());
                if (!isAvelOption(value.getKey()) || !option.accepts(value.getValue())) continue;
                values.add(value.getKey(), optionJson(option, this.temporalOptions.getOrDefault(value.getKey(), value.getValue())));
            }
            profiles.add(profile.getKey(), values);
        }
        return profiles;
    }

    private JsonPrimitive optionJson(AvelOption option, String value) {
        String type = optionType(option);
        if (type == null || type.equals("bool")) {
            return type == null ? new JsonPrimitive(value) : new JsonPrimitive(Boolean.parseBoolean(value));
        }
        return new JsonPrimitive(new BigDecimal(optionValue(type, value)));
    }

    private JsonObject screens(boolean hasProfiles) {
        Map<String, List<String>> classic = this.properties.screens();
        JsonObject screens = new JsonObject();
        if (!classic.containsKey("")) return screens;
        Set<String> placed = new LinkedHashSet<>();
        for (List<String> items : classic.values()) placed.addAll(items);
        for (Map.Entry<String, List<String>> screen : classic.entrySet()) {
            JsonArray items = new JsonArray();
            for (String item : screen.getValue()) addScreenItem(items, item, classic, placed, hasProfiles);
            String name = screen.getKey().isEmpty() ? "main" : screen.getKey();
            Integer columns = this.properties.screenColumns().get(screen.getKey());
            if (columns == null) {
                screens.add(name, items);
                continue;
            }
            JsonObject layout = new JsonObject();
            layout.add("items", items);
            layout.addProperty("columns", columns);
            screens.add(name, layout);
        }
        return screens;
    }

    private void addScreenItem(JsonArray items, String item, Map<String, List<String>> classic, Set<String> placed, boolean hasProfiles) {
        if (item.equals("*")) {
            for (String option : this.options.keySet()) {
                if (!placed.contains(option) && isAvelOption(option)) items.add(option);
            }
        } else if (item.equals("<empty>") || item.equals("<profile>") && hasProfiles || isAvelOption(item)) {
            items.add(item);
        } else if (item.startsWith("[") && item.endsWith("]") && classic.containsKey(item.substring(1, item.length() - 1))) {
            items.add(item);
        } else if (!item.equals("<profile>")) {
            this.notes.add("shaders.properties: screen item " + item + " names nothing; dropped");
        }
    }
}
