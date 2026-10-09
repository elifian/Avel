package dev.elifian.chaoslumen.common.pack.compat;

import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.pack.compat.LumenPackCompatMapping.ElementMapping;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet.LumenOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class LumenCompatSections {
    private static final Map<String, LumenCompatSection<?>> BY_KEY = new LinkedHashMap<>();
    private static final String PROGRAM_PREFIX = "program.";
    private static final String DISABLED_PROGRAM = "false";

    public static final LumenCompatSection<List<ElementMapping>> ELEMENTS = register("elements",
            (origin, json) -> LumenPackCompatParser.elements(json), LumenCompatSections::elementsProblem);
    public static final LumenCompatSection<LumenGbufferLayout> GBUFFER = register("gbuffer",
            LumenPackCompatParser::gbuffer, (layout, packOptions) -> null);
    public static final LumenCompatSection<Map<String, String>> TEMPORAL_UPSCALE = options("temporalUpscale");
    public static final LumenCompatSection<Map<String, String>> DEFAULTS = options("defaults");
    public static final LumenCompatSection<Boolean> APPLIES_SKY_COLOR = register("appliesSkyColor",
            (origin, json) -> LumenPackCompatParser.bool("appliesSkyColor", json), (applies, packOptions) -> null);
    public static final LumenCompatSection<Map<String, List<LumenSourcePatch>>> PATCHES = register("patches",
            (origin, json) -> LumenPackCompatParser.patches(json), (patches, packOptions) -> null);

    private LumenCompatSections() {
    }

    static LumenCompatSection<?> byKey(String key) {
        return BY_KEY.get(key);
    }

    static Collection<String> keys() {
        return Collections.unmodifiableCollection(BY_KEY.keySet());
    }

    private static LumenCompatSection<Map<String, String>> options(String key) {
        return register(key, (origin, json) -> LumenPackCompatParser.optionsSection(key, json),
                LumenCompatSections::firstUnacceptedOption);
    }

    private static <T> LumenCompatSection<T> register(String key, LumenCompatSection.Parser<T> parser,
            LumenCompatSection.Validator<T> validator) {
        LumenCompatSection<T> section = new LumenCompatSection<>(key, parser, validator);
        BY_KEY.put(key, section);
        return section;
    }

    private static String elementsProblem(List<ElementMapping> elements, LumenOptionSet packOptions) {
        for (ElementMapping mapping : elements) {
            for (Map<String, String> options : mapping.optionsByMode().values()) {
                String problem = firstUnacceptedOption(options, packOptions);
                if (problem != null) {
                    return problem;
                }
            }
        }
        return firstConflictBetweenElements(elements);
    }

    private static String firstUnacceptedOption(Map<String, String> options, LumenOptionSet packOptions) {
        for (Map.Entry<String, String> option : options.entrySet()) {
            if (option.getKey().startsWith(PROGRAM_PREFIX)) {
                if (!option.getValue().equals(DISABLED_PROGRAM)) {
                    return "program toggle " + option.getKey() + " can only be 'false'";
                }
                continue;
            }
            LumenOption declared = packOptions.options().get(option.getKey());
            if (declared == null) {
                return "option " + option.getKey() + " is not declared by the pack";
            }
            if (!declared.accepts(option.getValue())) {
                return "option " + option.getKey() + " does not accept '" + option.getValue() + "'";
            }
        }
        return null;
    }

    private static String firstConflictBetweenElements(List<ElementMapping> elements) {
        Map<String, List<OptionSetting>> settingsByOption = new HashMap<>();
        for (ElementMapping mapping : elements) {
            for (Map<String, String> options : mapping.optionsByMode().values()) {
                String conflict = firstConflict(mapping.element(), options, settingsByOption);
                if (conflict != null) {
                    return conflict;
                }
            }
        }
        return null;
    }

    private static String firstConflict(LumenSkyElement element, Map<String, String> options,
            Map<String, List<OptionSetting>> settingsByOption) {
        for (Map.Entry<String, String> option : options.entrySet()) {
            OptionSetting setting = new OptionSetting(element, option.getValue());
            List<OptionSetting> earlierSettings = settingsByOption.computeIfAbsent(option.getKey(),
                    name -> new ArrayList<>());
            OptionSetting conflicting = setting.firstConflictIn(earlierSettings);
            if (conflicting != null) {
                return conflicting.element() + " and " + element + " set option " + option.getKey()
                        + " to different values";
            }
            earlierSettings.add(setting);
        }
        return null;
    }

    private record OptionSetting(LumenSkyElement element, String value) {
        OptionSetting firstConflictIn(List<OptionSetting> settings) {
            for (OptionSetting other : settings) {
                boolean canBeActiveTogether = other.element != this.element;
                if (canBeActiveTogether && !other.value.equals(this.value)) {
                    return other;
                }
            }
            return null;
        }
    }
}
