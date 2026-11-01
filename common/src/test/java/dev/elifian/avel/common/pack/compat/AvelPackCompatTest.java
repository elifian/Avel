package dev.elifian.avel.common.pack.compat;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.api.control.AvelElementMode;
import dev.elifian.avel.common.api.control.AvelSkyElement;
import dev.elifian.avel.common.api.surface.AvelGbufferChannel;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.api.surface.AvelSurfaceEncoding;
import dev.elifian.avel.common.api.surface.AvelSurfaceField;
import dev.elifian.avel.common.pack.option.AvelOptionSet;
import dev.elifian.avel.common.pack.option.AvelOptionSet.AvelOption;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class AvelPackCompatTest {
    private static final String PACK_FILE = "ComplementaryReimagined_r5.8.1.zip";
    private static final String SUN_AND_MOON = """
            {"elements": {
              "SUN": {"replaced": {"options": {"SUN_MOON_STYLE_DEFINE": "1"}}},
              "MOON": {"replaced": {"options": {"SUN_MOON_STYLE_DEFINE": "1"}}}
            }}""";
    private static final AvelOptionSet PACK_OPTIONS = new AvelOptionSet(Map.of(
            "CLOUD_QUALITY", define("CLOUD_QUALITY", "0", "1", "2"),
            "BLOOM", new AvelOption("BLOOM", AvelOptionSet.Kind.TOGGLE, null, "true", List.of(), "a.glsl")),
            Map.of(), null);

    @Test
    void replacedCoversThreeModes() {
        List<AvelPackCompatMapping.ElementMapping> elements = elements("""
                {"elements": {"clouds": {
                  "replaced": {"options": {"CLOUD_QUALITY": 0}},
                  "mod": {"options": {"CLOUD_QUALITY": "1"}}
                }}}""");
        Map<AvelElementMode, Map<String, String>> optionsByMode = elements.get(0).optionsByMode();
        assertEquals(AvelSkyElement.CLOUDS, elements.get(0).element());
        assertEquals(Map.of("CLOUD_QUALITY", "0"), optionsByMode.get(AvelElementMode.HIDDEN));
        assertEquals(Map.of("CLOUD_QUALITY", "0"), optionsByMode.get(AvelElementMode.VANILLA));
        assertEquals(Map.of("CLOUD_QUALITY", "1"), optionsByMode.get(AvelElementMode.MOD));
        assertNull(optionsByMode.get(AvelElementMode.PACK));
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
        AvelPackCompatMapping mapping = parse("{\"versions\": [\"r5.8\"]}");
        assertNull(mapping.rejectionReason(PACK_FILE, () -> ""));
        assertNull(mapping.rejectionReason("ComplementaryReimagined_r5.8.zip", () -> ""));
    }

    @Test
    void versionMismatch() {
        AvelPackCompatMapping mapping = parse("{\"versions\": [\"r5.8\"]}");
        assertEquals("pack version 'r5.80' is not one of [r5.8]", mapping.rejectionReason("ComplementaryReimagined_r5.80.zip", () -> ""));
        assertEquals("pack version 'r5.9' is not one of [r5.8]", mapping.rejectionReason("ComplementaryReimagined_r5.9.zip", () -> ""));
    }

    @Test
    void hashMatchesLowercase() {
        AvelPackCompatMapping mapping = parse("{\"sha256\": [\"ABCD\"]}");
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
        Map<String, String> defaults = parse("{\"defaults\": {\"options\": {\"SUN_GLARE\": \"0\"}}}").section(AvelCompatSections.DEFAULTS);
        assertEquals("option SUN_GLARE is not declared by the pack", AvelCompatSections.DEFAULTS.validator().problem(defaults, PACK_OPTIONS));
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
        AvelElementVariantPlan plan = AvelElementVariantPlan.of(elements(SUN_AND_MOON));
        assertEquals(List.of(Map.of(), Map.of("SUN_MOON_STYLE_DEFINE", "1")), plan.overridesBySet());
        assertEquals(1, plan.variantSet(element -> element == AvelSkyElement.SUN ? AvelElementMode.HIDDEN : AvelElementMode.PACK));
        assertEquals(1, plan.variantSet(element -> element == AvelSkyElement.MOON ? AvelElementMode.MOD : AvelElementMode.PACK));
        assertEquals(0, plan.variantSet(element -> AvelElementMode.PACK));
    }

    @Test
    void combinationOverrides() {
        AvelElementVariantPlan plan = AvelElementVariantPlan.of(elements("""
                {"elements": {
                  "CLOUDS": {"hidden": {"options": {"CLOUD_QUALITY": "0"}}, "mod": {"options": {"CLOUD_QUALITY": "1"}}},
                  "STARS": {"replaced": {"options": {"NIGHT_STAR_AMOUNT": "0"}}}
                }}"""));
        int set = plan.variantSet(element -> element == AvelSkyElement.CLOUDS ? AvelElementMode.MOD : AvelElementMode.HIDDEN);
        assertEquals(6, plan.setCount());
        assertEquals(Map.of("CLOUD_QUALITY", "1", "NIGHT_STAR_AMOUNT", "0"), plan.overridesBySet().get(set));
    }

    @Test
    void setCap() {
        AvelElementVariantPlan plan = AvelElementVariantPlan.of(elements("""
                {"elements": {
                  "SKY": {"hidden": {"options": {"A": "0"}}},
                  "SUN": {"hidden": {"options": {"B": "0"}}},
                  "MOON": {"hidden": {"options": {"C": "0"}}},
                  "CLOUDS": {"hidden": {"options": {"E": "0"}}},
                  "STARS": {"hidden": {"options": {"D": "0"}}}
                }}"""));
        assertEquals(16, plan.setCount());
        assertEquals(List.of(AvelSkyElement.STARS), plan.droppedElements());
        assertEquals(0, plan.variantSet(element -> element == AvelSkyElement.STARS ? AvelElementMode.HIDDEN : AvelElementMode.PACK));
    }

    @Test
    void lineNumbersIgnored() {
        assertTrue(AvelSourceComparison.isSameIgnoringLineDirectives("#line 6 190\nvoid main() {}\n", "#line 6 186\nvoid main() {}\n"));
    }

    @Test
    void codeDifferenceDetected() {
        assertFalse(AvelSourceComparison.isSameIgnoringLineDirectives("#line 1 0\nfloat a;\n", "#line 1 0\nfloat b;\n"));
        assertFalse(AvelSourceComparison.isSameIgnoringLineDirectives("float a;\n", "float a;\nfloat b;"));
    }

    @Test
    void gbufferNormalChannel() {
        AvelGbufferLayout layout = gbuffer("""
                {"gbuffer": {
                  "forwardLit": false,
                  "normal": {"target": 4, "components": "RG", "encoding": "octahedral", "space": "view"}
                }}""");
        assertFalse(layout.isForwardLit());
        assertEquals(new AvelGbufferChannel(AvelSurfaceField.NORMAL, 4, "rg", AvelSurfaceEncoding.OCTAHEDRAL, true), layout.channel(AvelSurfaceField.NORMAL));
    }

    @Test
    void gbufferAlbedoDefault() {
        AvelGbufferLayout layout = gbuffer("{\"gbuffer\": {\"material_id\": {\"target\": 6, \"components\": \"g\", \"encoding\": \"unorm8_id\"}}}");
        assertEquals(AvelSurfaceEncoding.UNORM8_ID, layout.channel(AvelSurfaceField.MATERIAL_ID).encoding());
        assertEquals(0, layout.channel(AvelSurfaceField.ALBEDO).colorTarget());
        assertNull(layout.channel(AvelSurfaceField.SPECULAR));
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

    @Test
    void patchGlobCoversBothPackFormats() throws IOException {
        String json = """
                {"patches": {"shaders/{program/*.fsh,avsl/**/deferred4.avsl}": [
                  {"find": ["float a;"], "after": ["float b;"]}
                ]}}""";
        Map<String, String> files = Map.of("shaders/program/d4.fsh", "float a;\n", "shaders/avsl/world-1/deferred4.avsl", "float a;\n", "shaders/lib/d4.fsh", "float a;\n");
        AvelPackSource source = patched(json, files);
        assertEquals("float a;\nfloat b;\n", source.read("shaders/program/d4.fsh"));
        assertEquals("float a;\nfloat b;\n", source.read("shaders/avsl/world-1/deferred4.avsl"));
        assertEquals("float a;\n", source.read("shaders/lib/d4.fsh"));
    }

    @Test
    void regexGroupsReachEditText() throws IOException {
        String json = """
                {"patches": {"a.glsl": [
                  {"regex": true, "find": "^vec3 p = (to_view\\\\w*)\\\\(d\\\\);$", "before": "// $1\\n"},
                  {"find": "$1", "replace": "$2"}
                ]}}""";
        AvelPackSource source = patched(json, Map.of("a.glsl", "vec3 p = to_view_end(d);\nfloat x = $1;\n"));
        assertEquals("// to_view_end\nvec3 p = to_view_end(d);\nfloat x = $2;\n", source.read("a.glsl"));
    }

    @Test
    void laterMappingPatchesApplyAfterEarlier() throws IOException {
        List<AvelSourcePatch> patches = new ArrayList<>(parse("{\"patches\": {\"a.glsl\": [{\"find\": \"a\", \"replace\": \"b\"}]}}").section(AvelCompatSections.PATCHES));
        patches.addAll(parse("{\"patches\": {\"*.glsl\": [{\"find\": \"b\", \"replace\": \"c\"}]}}").section(AvelCompatSections.PATCHES));
        assertEquals("c", new AvelPatchedPackSource(new MemorySource(Map.of("a.glsl", "a")), patches).read("a.glsl"));
    }

    @Test
    void patchNeedsExactlyOneEdit() {
        assertThrows(IllegalArgumentException.class, () -> parse("{\"patches\": {\"a.glsl\": [{\"find\": \"a\", \"before\": \"b\", \"after\": \"c\"}]}}"));
        assertThrows(IllegalArgumentException.class, () -> parse("{\"patches\": {\"a.glsl\": [{\"find\": \"a\"}]}}"));
        assertThrows(IllegalArgumentException.class, () -> parse("{\"patches\": {\"{a.glsl\": [{\"find\": \"a\", \"replace\": \"b\"}]}}"));
    }

    private static AvelPackSource patched(String json, Map<String, String> files) {
        return new AvelPatchedPackSource(new MemorySource(files), parse(json).section(AvelCompatSections.PATCHES));
    }

    private record MemorySource(Map<String, String> files) implements AvelPackSource {
        @Override
        public String name() {
            return "memory";
        }

        @Override
        public boolean exists(String path) {
            return this.files.containsKey(path);
        }

        @Override
        public byte[] readBytes(String path) {
            String file = this.files.get(path);
            return file == null ? null : file.getBytes(StandardCharsets.UTF_8);
        }

        @Override
        public List<String> list(String directory) {
            return AvelPackSource.filesUnder(this.files.keySet().stream().sorted().toList(), directory);
        }

        @Override
        public void close() {
        }
    }

    private static String rejection(String json) {
        return AvelCompatSections.ELEMENTS.validator().problem(elements(json), PACK_OPTIONS);
    }

    private static List<AvelPackCompatMapping.ElementMapping> elements(String json) {
        return parse(json).section(AvelCompatSections.ELEMENTS);
    }

    private static AvelGbufferLayout gbuffer(String json) {
        return parse(json).section(AvelCompatSections.GBUFFER);
    }

    private static AvelPackCompatMapping parse(String json) {
        return AvelPackCompatParser.parse("test", "complementaryreimagined", json);
    }

    private static AvelOption define(String name, String... allowed) {
        return new AvelOption(name, AvelOptionSet.Kind.DEFINE, null, allowed[0], List.of(allowed), "a.glsl");
    }
}
