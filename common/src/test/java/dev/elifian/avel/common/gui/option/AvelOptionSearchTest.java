package dev.elifian.avel.common.gui.option;

import dev.elifian.avel.common.gui.lang.AvelPackLang;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import java.util.List;
import java.util.Properties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class AvelOptionSearchTest {
    private static final AvelOptionSet.AvelOption SHADOW_QUALITY = new AvelOptionSet.AvelOption("SHADOW_QUALITY", AvelOptionSet.Kind.DEFINE, null, "2", List.of("1", "2", "3"), "shaders/lib/settings.glsl");
    private static final String SEARCH_TEXT = AvelOptionSearch.buildSearchText(russianLang(), SHADOW_QUALITY);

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
        return AvelOptionSearch.containsAllWords(SEARCH_TEXT, AvelOptionSearch.splitIntoWords(query));
    }

    private static AvelPackLang russianLang() {
        Properties russian = new Properties();
        russian.setProperty("option.SHADOW_QUALITY", "§eКачество теней");
        russian.setProperty("option.SHADOW_QUALITY.comment", "Разрешение карты теней.");
        Properties english = new Properties();
        english.setProperty("option.SHADOW_QUALITY", "§eShadow Quality");
        english.setProperty("option.SHADOW_QUALITY.comment", "Resolution of the shadow map.");
        english.setProperty("value.SHADOW_QUALITY.1", "Low");
        return new AvelPackLang(null, "ru_ru", russian, new Properties(), english);
    }
}
