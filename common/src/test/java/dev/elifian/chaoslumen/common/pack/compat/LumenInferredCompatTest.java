package dev.elifian.chaoslumen.common.pack.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.elifian.chaoslumen.common.api.control.LumenElementMode;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet.LumenOption;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.Test;

final class LumenInferredCompatTest {
    private static final LumenOptionSet OPTIONS = new LumenOptionSet(Map.of(
            "CLOUDS", new LumenOption("CLOUDS", LumenOptionSet.Kind.DEFINE, null, "2",
                    List.of("0", "1", "2"), "lib/common.glsl"),
            "GBUFFERS_CLOUDS", new LumenOption("GBUFFERS_CLOUDS", LumenOptionSet.Kind.TOGGLE, null, "true",
                    List.of(), "gbuffers_clouds.fsh"),
            "TAA_MODE", new LumenOption("TAA_MODE", LumenOptionSet.Kind.DEFINE, null, "1", List.of("0", "1"),
                    "lib/common.glsl")),
            Map.of(), null);

    @Test
    void unlistedOptionUntouched() {
        Map<String, List<String>> screens = Map.of("", List.of("CLOUDS", "TAA_MODE"));

        LumenPackCompatMapping mapping = LumenInferredCompat.mapping("pack", OPTIONS, screens, new Properties());

        assertEquals(Map.of("CLOUDS", "0"), cloudOverrides(mapping));
    }

    @Test
    void noScreensExposesAll() {
        Map<String, String> expected = Map.of("CLOUDS", "0", "GBUFFERS_CLOUDS", "false");

        assertEquals(expected, cloudOverrides(LumenInferredCompat.mapping("pack", OPTIONS, Map.of(), new Properties())));
        assertEquals(expected, cloudOverrides(LumenInferredCompat.mapping("pack", OPTIONS, Map.of("", List.of("TAA_MODE"), "MORE", List.of("*")), new Properties())));
    }

    @Test
    void colorCodedOffLabel() {
        Properties lang = new Properties();
        lang.setProperty("value.TAA_MODE.0", "§cOFF [-]");
        lang.setProperty("value.TAA_MODE.1", "ON §a[+]");

        LumenPackCompatMapping mapping = LumenInferredCompat.mapping("pack", OPTIONS, Map.of("", List.of("TAA_MODE")), lang);

        assertEquals(Map.of("TAA_MODE", "0"), mapping.section(LumenCompatSections.TEMPORAL_UPSCALE));
    }

    private static Map<String, String> cloudOverrides(LumenPackCompatMapping mapping) {
        return mapping.section(LumenCompatSections.ELEMENTS).stream()
                .filter(element -> element.element() == LumenSkyElement.CLOUDS).findFirst().orElseThrow()
                .optionsByMode().get(LumenElementMode.HIDDEN);
    }
}
