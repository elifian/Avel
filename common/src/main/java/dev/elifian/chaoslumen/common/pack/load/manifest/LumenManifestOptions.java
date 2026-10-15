package dev.elifian.chaoslumen.common.pack.load.manifest;

import com.google.gson.JsonElement;
import com.google.gson.JsonPrimitive;
import java.math.BigDecimal;
import java.math.RoundingMode;
import dev.elifian.chaoslumen.common.api.pack.LumenOptionRole;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet.Kind;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet.LumenOption;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

record LumenManifestOptions(Map<String, LumenOption> options, Map<String, Map<String, String>> profiles,
        Map<String, String> layoutEntries) {
    private static final Pattern NAME = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");
    private static final Set<String> OPTION_KEYS = Set.of("value", "values", "range", "slider");
    private static final int RANGE_PARTS = 3;
    private static final int MAX_RANGE_VALUES = 1000;
    private static final Set<String> SCREEN_KEYS = Set.of("items", "columns");
    private static final String BOOL_TYPE = "bool";
    private static final String INT_TYPE = "int";
    private static final String FLOAT_TYPE = "float";
    private static final String MAIN_SCREEN = "main";
    private static final String PROFILE_ITEM = "<profile>";
    private static final String EMPTY_ITEM = "<empty>";
    private static final String ROLE_PREFIX = "role.";

    static LumenManifestOptions parse(LumenManifestObject root) {
        List<String> sliders = new ArrayList<>();
        Map<String, LumenOption> options = parseOptions(root.object("options"), sliders);
        Map<String, Map<String, String>> profiles = parseProfiles(root.object("profiles"), options);
        Map<String, String> layoutEntries = new LinkedHashMap<>();
        if (!sliders.isEmpty()) {
            layoutEntries.put("sliders", String.join(" ", sliders));
        }
        parseScreens(root, options, profiles, layoutEntries);
        parseRoles(root.object("roles"), options, layoutEntries);
        return new LumenManifestOptions(Collections.unmodifiableMap(options), Collections.unmodifiableMap(profiles),
                layoutEntries);
    }

    static boolean isName(String text) {
        return NAME.matcher(text).matches();
    }

    private static Map<String, LumenOption> parseOptions(LumenManifestObject section, List<String> sliders) {
        Map<String, LumenOption> options = new LinkedHashMap<>();
        for (String name : section.keys()) {
            if (!isName(name)) {
                section.problem(name, "is not a valid option name");
                continue;
            }
            JsonElement element = section.get(name);
            LumenOption option = LumenManifestObject.isBoolean(element) ? toggle(name, element.getAsString())
                    : element.isJsonObject() ? valued(section.object(name), name, sliders) : null;
            if (option == null && !element.isJsonObject()) {
                section.problem(name, "must be true, false or an object with value and values");
            }
            if (option != null) {
                options.put(name, option);
            }
        }
        return options;
    }

    private static LumenOption toggle(String name, String defaultValue) {
        return new LumenOption(name, Kind.TOGGLE, BOOL_TYPE, defaultValue, List.of(),
                LumenManifestLoading.MANIFEST_PATH);
    }

    private static LumenOption valued(LumenManifestObject definition, String name, List<String> sliders) {
        definition.rejectKeysOtherThan(OPTION_KEYS);
        JsonElement value = definition.get("value");
        if (value == null || !value.isJsonPrimitive() || value.getAsJsonPrimitive().isString()) {
            definition.problem("value", "must be a number or a boolean");
            return null;
        }
        if (definition.has("slider") && LumenManifestObject.isBoolean(definition.get("slider"))
                && definition.get("slider").getAsBoolean()) {
            sliders.add(name);
        }
        if (LumenManifestObject.isBoolean(value)) {
            if (definition.has("values")) {
                definition.problem("values", "is not used by boolean options");
            }
            return toggle(name, value.getAsString());
        }
        String type = numberType(value.getAsJsonPrimitive());
        if (definition.has("values") == definition.has("range")) {
            definition.problem("values", "and range: set exactly one of them");
            return null;
        }
        String listKey = definition.has("values") ? "values" : "range";
        for (JsonElement listed : definition.get(listKey).getAsJsonArray()) {
            boolean isSameType = LumenManifestObject.isNumber(listed)
                    && numberType(listed.getAsJsonPrimitive()).equals(type);
            if (!isSameType) {
                definition.problem(listKey, "must all be " + type + " numbers like value, got " + listed);
                return null;
            }
        }
        List<String> allowed = listKey.equals("values") ? definition.literals("values") : range(definition);
        if (allowed.isEmpty()) {
            definition.problem(listKey, "must give the values a player can pick");
            return null;
        }
        String defaultValue = listKey.equals("values") ? value.getAsString()
                : sameScale(value.getAsString(), allowed.get(0));
        if (!allowed.contains(defaultValue)) {
            definition.problem("value", value.getAsString() + " is not one of the allowed values");
        }
        return new LumenOption(name, Kind.DEFINE, type, defaultValue, List.copyOf(allowed),
                LumenManifestLoading.MANIFEST_PATH);
    }

    private static List<String> range(LumenManifestObject definition) {
        List<String> parts = definition.literals("range");
        if (parts.size() != RANGE_PARTS) {
            definition.problem("range", "must be [min, max, step]");
            return List.of();
        }
        BigDecimal min = new BigDecimal(parts.get(0));
        BigDecimal max = new BigDecimal(parts.get(1));
        BigDecimal step = new BigDecimal(parts.get(2));
        int scale = Math.max(min.scale(), Math.max(max.scale(), step.scale()));
        if (step.signum() <= 0 || max.compareTo(min) < 0
                || max.subtract(min).divide(step, 0, RoundingMode.DOWN).intValue() >= MAX_RANGE_VALUES) {
            definition.problem("range", "needs min <= max, a positive step and under " + MAX_RANGE_VALUES
                    + " values");
            return List.of();
        }
        List<String> values = new ArrayList<>();
        for (BigDecimal current = min; current.compareTo(max) <= 0; current = current.add(step)) {
            values.add(current.setScale(scale, RoundingMode.UNNECESSARY).toPlainString());
        }
        return values;
    }

    private static String sameScale(String value, String example) {
        int dot = example.indexOf('.');
        int scale = dot < 0 ? 0 : example.length() - dot - 1;
        BigDecimal number = new BigDecimal(value);
        return number.scale() > scale ? value : number.setScale(scale, RoundingMode.UNNECESSARY).toPlainString();
    }

    private static String numberType(JsonPrimitive number) {
        String text = number.getAsString();
        boolean isFloat = text.indexOf('.') >= 0 || text.indexOf('e') >= 0 || text.indexOf('E') >= 0;
        return isFloat ? FLOAT_TYPE : INT_TYPE;
    }

    private static Map<String, Map<String, String>> parseProfiles(LumenManifestObject section,
            Map<String, LumenOption> options) {
        Map<String, Map<String, String>> profiles = new LinkedHashMap<>();
        for (String profile : section.keys()) {
            Map<String, String> values = new LinkedHashMap<>();
            LumenManifestObject entries = section.object(profile);
            for (String name : entries.keys()) {
                LumenOption option = options.get(name);
                String value = entries.literal(name, null);
                if (option == null) {
                    entries.problem(name, "is not an option");
                } else if (value != null && !option.accepts(value)) {
                    entries.problem(name, value + " is not a value this option accepts");
                } else if (value != null) {
                    values.put(name, value);
                }
            }
            profiles.put(profile, Collections.unmodifiableMap(values));
        }
        return profiles;
    }

    private static void parseRoles(LumenManifestObject section, Map<String, LumenOption> options,
            Map<String, String> layoutEntries) {
        Set<String> roles = new HashSet<>();
        for (LumenOptionRole role : LumenOptionRole.values()) {
            roles.add(role.key());
        }
        for (String role : section.keys()) {
            String option = section.literal(role, null);
            if (!roles.contains(role)) {
                section.problem(role, "is not a role, use one of " + roles);
            } else if (option == null || !options.containsKey(option)) {
                section.problem(role, "must name an option, got " + option);
            } else {
                layoutEntries.put(ROLE_PREFIX + role, option);
            }
        }
    }

    private static void parseScreens(LumenManifestObject root, Map<String, LumenOption> options,
            Map<String, Map<String, String>> profiles, Map<String, String> layoutEntries) {
        LumenManifestObject screens = root.object("screens");
        if (!screens.keys().isEmpty() && !screens.has(MAIN_SCREEN)) {
            screens.problem(MAIN_SCREEN, "is missing; it is the first screen players see");
        }
        for (String screen : screens.keys()) {
            JsonElement element = screens.get(screen);
            List<String> items;
            String columns = null;
            if (element.isJsonArray()) {
                items = screens.strings(screen);
            } else {
                LumenManifestObject definition = screens.object(screen);
                definition.rejectKeysOtherThan(SCREEN_KEYS);
                items = definition.strings("items");
                columns = definition.literal("columns", null);
            }
            for (String item : items) {
                if (!isScreenItem(item, screens, options, profiles)) {
                    screens.problem(screen, "lists " + item + ", which is not an option, a screen, "
                            + PROFILE_ITEM + " or " + EMPTY_ITEM);
                }
            }
            String key = screen.equals(MAIN_SCREEN) ? "screen" : "screen." + screen;
            layoutEntries.put(key, String.join(" ", items));
            if (columns != null) {
                layoutEntries.put(key + ".columns", columns);
            }
        }
    }

    private static boolean isScreenItem(String item, LumenManifestObject screens, Map<String, LumenOption> options,
            Map<String, Map<String, String>> profiles) {
        if (item.equals(EMPTY_ITEM)) {
            return true;
        }
        if (item.equals(PROFILE_ITEM)) {
            return !profiles.isEmpty();
        }
        if (item.startsWith("[") && item.endsWith("]")) {
            String screen = item.substring(1, item.length() - 1);
            return !screen.equals(MAIN_SCREEN) && screens.has(screen);
        }
        return options.containsKey(item);
    }
}
