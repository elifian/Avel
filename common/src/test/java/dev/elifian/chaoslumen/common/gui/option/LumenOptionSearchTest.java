package dev.elifian.chaoslumen.common.gui.option;

import dev.elifian.chaoslumen.common.gui.lang.LumenPackLang;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class LumenOptionSearchTest {
    private static final LumenOptionSet.LumenOption SHADOW_QUALITY = new LumenOptionSet.LumenOption("SHADOW_QUALITY", LumenOptionSet.Kind.DEFINE, null, "2", List.of("1", "2", "3"), "shaders/lib/settings.glsl");
    private static final String SEARCH_TEXT = LumenOptionSearch.buildSearchText(russianLang(), SHADOW_QUALITY);

    @Test
    void allWordsMatch() {
        assertTrue(matches("ТЕНЕЙ качество"));
    }

    @Test
    void missingWord() {
        assertFalse(matches("качество воды"));
    }

    @Test
    void englishFallback() {
        assertTrue(matches("resolution map low"));
    }

    @Test
    void optionId() {
        assertTrue(matches("SHADOW_Q"));
    }

    @Test
    void formattingStripped() {
        assertFalse(matches("eкачество"));
        assertTrue(matches("§eshadow"));
    }

    private static boolean matches(String query) {
        return LumenOptionSearch.containsAllWords(SEARCH_TEXT, LumenOptionSearch.splitIntoWords(query));
    }

    private static LumenPackLang russianLang() {
        Properties russian = new Properties();
        russian.setProperty("option.SHADOW_QUALITY", "§eКачество теней");
        russian.setProperty("option.SHADOW_QUALITY.comment", "Разрешение карты теней.");
        Properties english = new Properties();
        english.setProperty("option.SHADOW_QUALITY", "§eShadow Quality");
        english.setProperty("option.SHADOW_QUALITY.comment", "Resolution of the shadow map.");
        english.setProperty("value.SHADOW_QUALITY.1", "Low");
        return new LumenPackLang(null, "ru_ru", russian, new Properties(), english);
    }
}
