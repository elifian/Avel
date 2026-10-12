package dev.elifian.chaoslumen.common.pack.compat;

import dev.elifian.chaoslumen.common.ChaosLumen;
import dev.elifian.chaoslumen.common.api.control.LumenElementMode;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet.LumenOption;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Pattern;

public final class LumenInferredCompat {
    public static final String ORIGIN = "inferred from pack options";

    private static final String LANG_DIRECTORY = "shaders/lang";
    private static final String ENGLISH_LANG_FILE = "/en_us.lang";
    private static final String VALUE_LABEL_PREFIX = "value.";
    private static final Pattern LABEL_DECORATION = Pattern.compile("§.|\\[[^]]*]|\\([^)]*\\)");
    private static final Pattern WORD_BOUNDARY = Pattern.compile("_|(?<=[a-z0-9])(?=[A-Z])");
    private static final Pattern NUMBER = Pattern.compile("\\d+[A-Z]?");
    private static final String TRUE = "true";
    private static final String FALSE = "false";
    private static final String ZERO = "0";
    private static final String ONE = "1";
    private static final String VANILLA = "VANILLA";
    private static final String TAA = "TAA";
    private static final String MAIN_SCREEN = "";
    private static final String UNPLACED_OPTIONS = "*";

    private static final Map<String, Set<LumenSkyElement>> ELEMENT_WORDS = elementWords();
    private static final Set<String> SWITCH_WORDS = Set.of("ENABLE", "ENABLED", "DRAW", "RENDER", "SHOW", "USE",
            "VOLUMETRIC", "PLANAR", "BLOCKY", "VANILLA", "GBUFFERS", "SHADER", "ROUND", "CUSTOM", "PROCEDURAL",
            "REALISTIC", "NIGHT", "SHOOTING", "LAYER", "STYLE", "MODE", "QUALITY", "AMOUNT", "TYPE", "DEFINE",
            "WEATHER", "ALWAYS", "VISIBLE", "WAY", "LENS", "DISC", "DISK", "NORMAL", "SNOW");
    private static final Set<String> TAA_WORDS = Set.of(TAA, "ENABLE", "ENABLED", "USE", "MODE", "TYPE",
            "DEFINE", "QUALITY");
    private static final Set<String> OFF_LABELS = Set.of("OFF", "NONE", "DISABLED", "DISABLE", "NEVER", "NO",
            "HIDDEN");
    private static final Set<String> ON_LABELS = Set.of("ON", "ENABLED", "ENABLE", "YES");
    private static final List<LumenElementMode> REPLACED_MODES = List.of(LumenElementMode.VANILLA,
            LumenElementMode.MOD, LumenElementMode.HIDDEN);

    private LumenInferredCompat() {
    }

    public static LumenPackCompatMapping mapping(String packKey, LumenPack pack, LumenPackSource source) {
        return mapping(packKey, pack.options(), pack.properties().screens(), englishLang(source));
    }

    static LumenPackCompatMapping mapping(String packKey, LumenOptionSet options, Map<String, List<String>> screens,
            Properties lang) {
        Map<LumenSkyElement, Map<String, String>> optionsByElement = new EnumMap<>(LumenSkyElement.class);
        Map<String, String> temporal = new LinkedHashMap<>();
        Set<String> visibleOptions = visibleOptions(options, screens);
        for (LumenOption option : options.options().values()) {
            if (option.kind() == LumenOptionSet.Kind.CONSTANT || !visibleOptions.contains(option.name())) {
                continue;
            }
            List<String> words = words(option.name());
            Set<LumenSkyElement> elements = elementsNamedBy(words);
            if (!elements.isEmpty()) {
                String value = replacedValue(option, words, lang);
                if (value != null) {
                    elements.forEach(element -> optionsByElement
                            .computeIfAbsent(element, ignored -> new LinkedHashMap<>()).put(option.name(), value));
                }
            } else if (words.contains(TAA) && TAA_WORDS.containsAll(words)) {
                String value = offValue(option, words, lang);
                if (value != null) {
                    temporal.put(option.name(), value);
                }
            }
        }
        List<LumenPackCompatMapping.ElementMapping> elements = new ArrayList<>();
        optionsByElement.forEach((element, overrides) -> elements.add(replaced(element, Map.copyOf(overrides))));
        Map<LumenCompatSection<?>, Object> sections = new LinkedHashMap<>();
        if (!elements.isEmpty()) {
            sections.put(LumenCompatSections.ELEMENTS, List.copyOf(elements));
        }
        if (!temporal.isEmpty()) {
            sections.put(LumenCompatSections.TEMPORAL_UPSCALE, Map.copyOf(temporal));
        }
        return new LumenPackCompatMapping(ORIGIN, packKey, List.of(), List.of(), sections);
    }

    private static LumenPackCompatMapping.ElementMapping replaced(LumenSkyElement element,
            Map<String, String> overrides) {
        Map<LumenElementMode, Map<String, String>> optionsByMode = new EnumMap<>(LumenElementMode.class);
        REPLACED_MODES.forEach(mode -> optionsByMode.put(mode, overrides));
        return new LumenPackCompatMapping.ElementMapping(element, optionsByMode);
    }

    private static Set<String> visibleOptions(LumenOptionSet options, Map<String, List<String>> screens) {
        Set<String> placed = new HashSet<>();
        screens.values().forEach(placed::addAll);
        if (!screens.containsKey(MAIN_SCREEN) || placed.contains(UNPLACED_OPTIONS)) {
            return options.options().keySet();
        }
        return placed;
    }

    private static Set<LumenSkyElement> elementsNamedBy(List<String> words) {
        Set<LumenSkyElement> elements = EnumSet.noneOf(LumenSkyElement.class);
        for (String word : words) {
            Set<LumenSkyElement> named = ELEMENT_WORDS.get(word);
            if (named != null) {
                elements.addAll(named);
            } else if (!SWITCH_WORDS.contains(word) && !NUMBER.matcher(word).matches()) {
                return Set.of();
            }
        }
        return elements;
    }

    private static String replacedValue(LumenOption option, List<String> words, Properties lang) {
        if (!words.contains(VANILLA)) {
            return offValue(option, words, lang);
        }
        if (option.isBoolean()) {
            return TRUE;
        }
        String labelled = labelledValue(option, lang, ON_LABELS);
        return labelled != null ? labelled : acceptedOrNull(option, ONE);
    }

    private static String offValue(LumenOption option, List<String> words, Properties lang) {
        if (option.isBoolean()) {
            return FALSE;
        }
        if (option.allowed().isEmpty()) {
            return null;
        }
        String labelled = labelledValue(option, lang, OFF_LABELS);
        if (labelled != null) {
            return labelled;
        }
        for (String value : option.allowed()) {
            if (isOffWord(value.toUpperCase(Locale.ROOT))) {
                return value;
            }
        }
        boolean namesOnlyTheFeature = words.stream().allMatch(word -> ELEMENT_WORDS.containsKey(word)
                || word.equals(TAA));
        return namesOnlyTheFeature ? acceptedOrNull(option, ZERO) : null;
    }

    private static String labelledValue(LumenOption option, Properties lang, Set<String> labels) {
        for (String value : option.allowed()) {
            String label = lang.getProperty(VALUE_LABEL_PREFIX + option.name() + "." + value);
            if (label != null && labels.contains(LABEL_DECORATION.matcher(label).replaceAll("").trim()
                    .toUpperCase(Locale.ROOT))) {
                return value;
            }
        }
        return null;
    }

    private static boolean isOffWord(String value) {
        for (String off : OFF_LABELS) {
            if (value.equals(off) || value.endsWith("_" + off)) {
                return true;
            }
        }
        return false;
    }

    private static String acceptedOrNull(LumenOption option, String value) {
        return option.accepts(value) ? value : null;
    }

    private static List<String> words(String optionName) {
        List<String> words = new ArrayList<>();
        for (String word : WORD_BOUNDARY.split(optionName)) {
            if (!word.isEmpty()) {
                words.add(word.toUpperCase(Locale.ROOT));
            }
        }
        return words;
    }

    private static Properties englishLang(LumenPackSource source) {
        Properties lang = new Properties();
        for (String path : source.list(LANG_DIRECTORY)) {
            if (!path.toLowerCase(Locale.ROOT).endsWith(ENGLISH_LANG_FILE)) {
                continue;
            }
            try {
                String text = source.read(path);
                if (text != null) {
                    lang.load(new StringReader(text));
                }
            } catch (IOException | IllegalArgumentException exception) {
                ChaosLumen.LOGGER.warn("Cannot read shader pack lang file {}: {}", path, exception.getMessage());
            }
        }
        return lang;
    }

    private static Map<String, Set<LumenSkyElement>> elementWords() {
        Map<String, Set<LumenSkyElement>> words = new LinkedHashMap<>();
        for (String word : List.of("CLOUD", "CLOUDS", "CUMULUS", "ALTOCUMULUS", "CIRRUS", "CIRROCUMULUS", "STRATUS",
                "NOCTILUCENT", "CONGESTUS")) {
            words.put(word, Set.of(LumenSkyElement.CLOUDS));
        }
        for (String word : List.of("STAR", "STARS", "AURORA", "AURORAS", "NEBULA", "NEBULAE", "GALAXY", "MILKY")) {
            words.put(word, Set.of(LumenSkyElement.STARS));
        }
        words.put("SUN", Set.of(LumenSkyElement.SUN));
        words.put("MOON", Set.of(LumenSkyElement.MOON));
        for (String word : List.of("LENSFLARE", "FLARE")) {
            words.put(word, Set.of(LumenSkyElement.SUN, LumenSkyElement.MOON));
        }
        return Map.copyOf(words);
    }
}
