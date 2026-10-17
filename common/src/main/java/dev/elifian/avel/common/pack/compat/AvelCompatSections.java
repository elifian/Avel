package dev.elifian.avel.common.pack.compat;

import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.pack.compat.AvelPackCompatMapping.ElementMapping;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class AvelCompatSections {
    private static final Map<String, AvelCompatSection<?>> BY_KEY = new LinkedHashMap<>();
    private static final String PROGRAM_PREFIX = "program.";
    private static final String DISABLED_PROGRAM = "false";

    public static final AvelCompatSection<List<ElementMapping>> ELEMENTS = register("elements",
            (origin, json) -> AvelPackCompatParser.elements(json), AvelCompatSections::elementsProblem);
    public static final AvelCompatSection<AvelGbufferLayout> GBUFFER = register("gbuffer",
            AvelPackCompatParser::gbuffer, (layout, packOptions) -> null);
    public static final AvelCompatSection<Map<String, String>> TEMPORAL_UPSCALE = options("temporalUpscale");
    public static final AvelCompatSection<Map<String, String>> DEFAULTS = options("defaults");
    public static final AvelCompatSection<Boolean> APPLIES_SKY_COLOR = register("appliesSkyColor",
            (origin, json) -> AvelPackCompatParser.bool("appliesSkyColor", json), (applies, packOptions) -> null);
    public static final AvelCompatSection<Map<String, List<AvelSourcePatch>>> PATCHES = register("patches",
            (origin, json) -> AvelPackCompatParser.patches(json), (patches, packOptions) -> null);

    private AvelCompatSections() {
    }

    static AvelCompatSection<?> byKey(String key) {
        return BY_KEY.get(key);
    }

    static Collection<String> keys() {
        return Collections.unmodifiableCollection(BY_KEY.keySet());
    }

    private static AvelCompatSection<Map<String, String>> options(String key) {
        return register(key, (origin, json) -> AvelPackCompatParser.optionsSection(key, json),
                AvelCompatSections::firstUnacceptedOption);
    }

    private static <T> AvelCompatSection<T> register(String key, AvelCompatSection.Parser<T> parser,
            AvelCompatSection.Validator<T> validator) {
        AvelCompatSection<T> section = new AvelCompatSection<>(key, parser, validator);
        BY_KEY.put(key, section);
        return section;
    }

    private static String elementsProblem(List<ElementMapping> elements, AvelOptionSet packOptions) {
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

    private static String firstUnacceptedOption(Map<String, String> options, AvelOptionSet packOptions) {
        for (Map.Entry<String, String> option : options.entrySet()) {
            if (option.getKey().startsWith(PROGRAM_PREFIX)) {
                if (!option.getValue().equals(DISABLED_PROGRAM)) {
                    return "program toggle " + option.getKey() + " can only be 'false'";
                }
                continue;
            }
            AvelOption declared = packOptions.options().get(option.getKey());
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

    private static String firstConflict(AvelSkyElement element, Map<String, String> options,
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

    private record OptionSetting(AvelSkyElement element, String value) {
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
