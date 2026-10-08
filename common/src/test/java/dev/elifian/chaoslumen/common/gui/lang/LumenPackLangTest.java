package dev.elifian.chaoslumen.common.gui.lang;

import java.util.Properties;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

final class LumenPackLangTest {
    private final LumenPackLang lang = new LumenPackLang(null, "ru_ru",
            properties("option.A", "Своё А"),
            properties("option.A", "Оверлей А", "option.B", "Оверлей Б"),
            properties("option.A", "Own A", "option.B", "English B", "option.C", "English C"));

    @Test
    void ownBeatsOverlay() {
        assertEquals("Своё А", this.lang.text("option.A"));
    }

    @Test
    void overlayBeatsEnglish() {
        assertEquals("Оверлей Б", this.lang.text("option.B"));
    }

    @Test
    void englishFallback() {
        assertEquals("English C", this.lang.text("option.C"));
        assertEquals("English B", this.lang.english("option.B"));
    }

    @Test
    void missingKey() {
        assertNull(this.lang.text("option.D"));
    }

    private static Properties properties(String... pairs) {
        Properties properties = new Properties();
        for (int i = 0; i < pairs.length; i += 2) {
            properties.setProperty(pairs[i], pairs[i + 1]);
        }
        return properties;
    }
}
