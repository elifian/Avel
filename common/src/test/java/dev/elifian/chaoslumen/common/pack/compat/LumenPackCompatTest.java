package dev.elifian.chaoslumen.common.pack.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.chaoslumen.common.api.control.LumenElementMode;
import dev.elifian.chaoslumen.common.api.control.LumenSkyElement;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferChannel;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.api.surface.LumenSurfaceEncoding;
import dev.elifian.chaoslumen.common.api.surface.LumenSurfaceField;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet;
import dev.elifian.chaoslumen.common.pack.option.LumenOptionSet.LumenOption;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class LumenPackCompatTest {
    private static final String PACK_FILE = "ComplementaryReimagined_r5.8.1.zip";
    private static final String SUN_AND_MOON = """
            {"elements": {
              "SUN": {"replaced": {"options": {"SUN_MOON_STYLE_DEFINE": "1"}}},
              "MOON": {"replaced": {"options": {"SUN_MOON_STYLE_DEFINE": "1"}}}
            }}""";
    private static final LumenOptionSet PACK_OPTIONS = new LumenOptionSet(Map.of(
            "CLOUD_QUALITY", define("CLOUD_QUALITY", "0", "1", "2"),
            "BLOOM", new LumenOption("BLOOM", LumenOptionSet.Kind.TOGGLE, null, "true", List.of(), "a.glsl")),
            Map.of(), null);

    @Test
    void replacedCoversThreeModes() {
        List<LumenPackCompatMapping.ElementMapping> elements = elements("""
                {"elements": {"clouds": {
                  "replaced": {"options": {"CLOUD_QUALITY": 0}},
                  "mod": {"options": {"CLOUD_QUALITY": "1"}}
                }}}""");
        Map<LumenElementMode, Map<String, String>> optionsByMode = elements.get(0).optionsByMode();
        assertEquals(LumenSkyElement.CLOUDS, elements.get(0).element());
        assertEquals(Map.of("CLOUD_QUALITY", "0"), optionsByMode.get(LumenElementMode.HIDDEN));
        assertEquals(Map.of("CLOUD_QUALITY", "0"), optionsByMode.get(LumenElementMode.VANILLA));
        assertEquals(Map.of("CLOUD_QUALITY", "1"), optionsByMode.get(LumenElementMode.MOD));
        assertNull(optionsByMode.get(LumenElementMode.PACK));
    }

    @Test
    void unknownElementRejected() {
        assertThrows(IllegalArgumentException.class, () -> parse("{\"elements\": {\"RAINBOW\": {}}}"));
    }

    @Test
    void packModeRejected() {
        assertThrows(IllegalArgumentException.class, () -> parse("{\"elements\": {\"SUN\": {\"pack\": {\"options\": {}}}}}"));
    }

    @Test
    void optionsNeedWrapper() {
        assertThrows(IllegalArgumentException.class, () -> parse("{\"elements\": {\"SUN\": {\"hidden\": {\"CLOUD_QUALITY\": \"0\"}}}}"));
    }

    @Test
    void truncatedJsonRejected() {
        assertThrows(IllegalArgumentException.class, () -> parse("{\"elements\": "));
    }

    @Test
    void unknownSectionRejected() {
        assertThrows(IllegalArgumentException.class, () -> parse("{\"defualts\": {}}"));
    }

    @Test
    void duplicateElementRejected() {
        assertThrows(IllegalArgumentException.class, () -> parse("""
                {"elements": {"sun": {"hidden": {"options": {}}}, "SUN": {"hidden": {"options": {}}}}}"""));
    }

    @Test
    void versionMatchesPatches() {
        LumenPackCompatMapping mapping = parse("{\"versions\": [\"r5.8\"]}");
        assertNull(mapping.rejectionReason(PACK_FILE, () -> ""));
        assertNull(mapping.rejectionReason("ComplementaryReimagined_r5.8.zip", () -> ""));
    }

    @Test
    void versionMismatch() {
        LumenPackCompatMapping mapping = parse("{\"versions\": [\"r5.8\"]}");
        assertEquals("pack version 'r5.80' is not one of [r5.8]", mapping.rejectionReason("ComplementaryReimagined_r5.80.zip", () -> ""));
        assertEquals("pack version 'r5.9' is not one of [r5.8]", mapping.rejectionReason("ComplementaryReimagined_r5.9.zip", () -> ""));
    }

    @Test
    void hashMatchesLowercase() {
        LumenPackCompatMapping mapping = parse("{\"sha256\": [\"ABCD\"]}");
        assertNull(mapping.rejectionReason(PACK_FILE, () -> "abcd"));
        assertEquals("the pack file's SHA-256 is not one of [abcd]", mapping.rejectionReason(PACK_FILE, () -> "ef01"));
    }

    @Test
    void unknownOptionRejected() {
        assertEquals("option SUN_GLARE is not declared by the pack", rejection("{\"elements\": {\"SUN\": {\"hidden\": {\"options\": {\"SUN_GLARE\": \"0\"}}}}}"));
    }

    @Test
    void valueOutsideList() {
        assertEquals("option CLOUD_QUALITY does not accept '9'", rejection("{\"elements\": {\"SUN\": {\"hidden\": {\"options\": {\"CLOUD_QUALITY\": \"9\"}}}}}"));
    }

    @Test
    void toggleAcceptsBoolean() {
        assertEquals("option BLOOM does not accept '0'", rejection("{\"elements\": {\"SUN\": {\"hidden\": {\"options\": {\"BLOOM\": \"0\"}}}}}"));
        assertNull(rejection("{\"elements\": {\"SUN\": {\"hidden\": {\"options\": {\"BLOOM\": \"false\"}}}}}"));
    }

    @Test
    void defaultsUnknownOption() {
        Map<String, String> defaults = parse("{\"defaults\": {\"options\": {\"SUN_GLARE\": \"0\"}}}").section(LumenCompatSections.DEFAULTS);
        assertEquals("option SUN_GLARE is not declared by the pack", LumenCompatSections.DEFAULTS.validator().problem(defaults, PACK_OPTIONS));
    }

    @Test
    void elementsConflict() {
        String problem = rejection("""
                {"elements": {
                  "SUN": {"hidden": {"options": {"CLOUD_QUALITY": "1"}}},
                  "MOON": {"hidden": {"options": {"CLOUD_QUALITY": "2"}}}
                }}""");
        assertEquals("SUN and MOON set option CLOUD_QUALITY to different values", problem);
    }

    @Test
    void sameElementModesDiffer() {
        assertNull(rejection("""
                {"elements": {"SUN": {
                  "hidden": {"options": {"CLOUD_QUALITY": "1"}},
                  "vanilla": {"options": {"CLOUD_QUALITY": "2"}}
                }}}"""));
    }

    @Test
    void sameOverridesShareSet() {
        LumenElementVariantPlan plan = LumenElementVariantPlan.of(elements(SUN_AND_MOON));
        assertEquals(List.of(Map.of(), Map.of("SUN_MOON_STYLE_DEFINE", "1")), plan.overridesBySet());
        assertEquals(1, plan.variantSet(element -> element == LumenSkyElement.SUN ? LumenElementMode.HIDDEN : LumenElementMode.PACK));
        assertEquals(1, plan.variantSet(element -> element == LumenSkyElement.MOON ? LumenElementMode.MOD : LumenElementMode.PACK));
        assertEquals(0, plan.variantSet(element -> LumenElementMode.PACK));
    }

    @Test
    void combinationOverrides() {
        LumenElementVariantPlan plan = LumenElementVariantPlan.of(elements("""
                {"elements": {
                  "CLOUDS": {"hidden": {"options": {"CLOUD_QUALITY": "0"}}, "mod": {"options": {"CLOUD_QUALITY": "1"}}},
                  "STARS": {"replaced": {"options": {"NIGHT_STAR_AMOUNT": "0"}}}
                }}"""));
        int set = plan.variantSet(element -> element == LumenSkyElement.CLOUDS ? LumenElementMode.MOD : LumenElementMode.HIDDEN);
        assertEquals(6, plan.setCount());
        assertEquals(Map.of("CLOUD_QUALITY", "1", "NIGHT_STAR_AMOUNT", "0"), plan.overridesBySet().get(set));
    }

    @Test
    void setCap() {
        LumenElementVariantPlan plan = LumenElementVariantPlan.of(elements("""
                {"elements": {
                  "SKY": {"hidden": {"options": {"A": "0"}}},
                  "SUN": {"hidden": {"options": {"B": "0"}}},
                  "MOON": {"hidden": {"options": {"C": "0"}}},
                  "CLOUDS": {"hidden": {"options": {"E": "0"}}},
                  "STARS": {"hidden": {"options": {"D": "0"}}}
                }}"""));
        assertEquals(16, plan.setCount());
        assertEquals(List.of(LumenSkyElement.STARS), plan.droppedElements());
        assertEquals(0, plan.variantSet(element -> element == LumenSkyElement.STARS ? LumenElementMode.HIDDEN : LumenElementMode.PACK));
    }

    @Test
    void lineNumbersIgnored() {
        assertTrue(LumenSourceComparison.isSameIgnoringLineDirectives("#line 6 190\nvoid main() {}\n", "#line 6 186\nvoid main() {}\n"));
    }

    @Test
    void codeDifferenceDetected() {
        assertFalse(LumenSourceComparison.isSameIgnoringLineDirectives("#line 1 0\nfloat a;\n", "#line 1 0\nfloat b;\n"));
        assertFalse(LumenSourceComparison.isSameIgnoringLineDirectives("float a;\n", "float a;\nfloat b;"));
    }

    @Test
    void gbufferNormalChannel() {
        LumenGbufferLayout layout = gbuffer("""
                {"gbuffer": {
                  "forwardLit": false,
                  "normal": {"target": 4, "components": "RG", "encoding": "octahedral", "space": "view"}
                }}""");
        assertFalse(layout.isForwardLit());
        assertEquals(new LumenGbufferChannel(LumenSurfaceField.NORMAL, 4, "rg", LumenSurfaceEncoding.OCTAHEDRAL, true), layout.channel(LumenSurfaceField.NORMAL));
    }

    @Test
    void gbufferAlbedoDefault() {
        LumenGbufferLayout layout = gbuffer("{\"gbuffer\": {\"material_id\": {\"target\": 6, \"components\": \"g\", \"encoding\": \"unorm8_id\"}}}");
        assertEquals(LumenSurfaceEncoding.UNORM8_ID, layout.channel(LumenSurfaceField.MATERIAL_ID).encoding());
        assertEquals(0, layout.channel(LumenSurfaceField.ALBEDO).colorTarget());
        assertNull(layout.channel(LumenSurfaceField.SPECULAR));
    }

    @Test
    void gbufferUnknownField() {
        assertThrows(IllegalArgumentException.class, () -> parse("{\"gbuffer\": {\"gloss\": {}}}"));
    }

    @Test
    void gbufferNormalTwoComponents() {
        assertThrows(IllegalArgumentException.class, () -> parse("{\"gbuffer\": {\"normal\": {\"target\": 4, \"components\": \"rg\"}}}"));
    }

    @Test
    void gbufferTargetTooHigh() {
        assertThrows(IllegalArgumentException.class, () -> parse("{\"gbuffer\": {\"specular\": {\"target\": 16, \"components\": \"r\"}}}"));
    }

    @Test
    void gbufferRepeatedComponent() {
        assertThrows(IllegalArgumentException.class, () -> parse("{\"gbuffer\": {\"specular\": {\"target\": 6, \"components\": \"rr\"}}}"));
    }

    private static String rejection(String json) {
        return LumenCompatSections.ELEMENTS.validator().problem(elements(json), PACK_OPTIONS);
    }

    private static List<LumenPackCompatMapping.ElementMapping> elements(String json) {
        return parse(json).section(LumenCompatSections.ELEMENTS);
    }

    private static LumenGbufferLayout gbuffer(String json) {
        return parse(json).section(LumenCompatSections.GBUFFER);
    }

    private static LumenPackCompatMapping parse(String json) {
        return LumenPackCompatParser.parse("test", "complementaryreimagined", json);
    }

    private static LumenOption define(String name, String... allowed) {
        return new LumenOption(name, LumenOptionSet.Kind.DEFINE, null, allowed[0], List.of(allowed), "a.glsl");
    }
}
