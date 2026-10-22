package dev.elifian.avel.common.pack.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.elifian.avel.common.api.control.AvelElementMode;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import org.junit.jupiter.api.Test;

final class AvelInferredCompatTest {
    private static final AvelOptionSet OPTIONS = new AvelOptionSet(Map.of(
            "CLOUDS", new AvelOption("CLOUDS", AvelOptionSet.Kind.DEFINE, null, "2",
                    List.of("0", "1", "2"), "lib/common.glsl"),
            "GBUFFERS_CLOUDS", new AvelOption("GBUFFERS_CLOUDS", AvelOptionSet.Kind.TOGGLE, null, "true",
                    List.of(), "gbuffers_clouds.fsh"),
            "TAA_MODE", new AvelOption("TAA_MODE", AvelOptionSet.Kind.DEFINE, null, "1", List.of("0", "1"),
                    "lib/common.glsl")),
            Map.of(), null);

    @Test
    void unlistedOptionUntouched() {
        Map<String, List<String>> screens = Map.of("", List.of("CLOUDS", "TAA_MODE"));

        AvelPackCompatMapping mapping = AvelInferredCompat.mapping("pack", OPTIONS, screens, new Properties());

        assertEquals(Map.of("CLOUDS", "0"), cloudOverrides(mapping));
    }

    @Test
    void noScreensExposesAll() {
        Map<String, String> expected = Map.of("CLOUDS", "0", "GBUFFERS_CLOUDS", "false");

        assertEquals(expected, cloudOverrides(AvelInferredCompat.mapping("pack", OPTIONS, Map.of(), new Properties())));
        assertEquals(expected, cloudOverrides(AvelInferredCompat.mapping("pack", OPTIONS, Map.of("", List.of("TAA_MODE"), "MORE", List.of("*")), new Properties())));
    }

    @Test
    void colorCodedOffLabel() {
        Properties lang = new Properties();
        lang.setProperty("value.TAA_MODE.0", "§cOFF [-]");
        lang.setProperty("value.TAA_MODE.1", "ON §a[+]");

        AvelPackCompatMapping mapping = AvelInferredCompat.mapping("pack", OPTIONS, Map.of("", List.of("TAA_MODE")), lang);

        assertEquals(Map.of("TAA_MODE", "0"), mapping.section(AvelCompatSections.TEMPORAL_UPSCALE));
    }

    private static Map<String, String> cloudOverrides(AvelPackCompatMapping mapping) {
        return mapping.section(AvelCompatSections.ELEMENTS)
                .stream()
                .filter(element -> element.element() == AvelSkyElement.CLOUDS)
                .findFirst()
                .orElseThrow()
                .optionsByMode()
                .get(AvelElementMode.HIDDEN);
    }
}
