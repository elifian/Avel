package dev.elifian.avel.common.pack.load;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramId;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.pack.properties.directive.AvelPassDirectives;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AvelPackProgramsTest {
    private static final String VERTEX = "#version 330 core\nvoid main() { gl_Position = vec4(0.0); }\n";
    private static final String FRAGMENT = "#version 330 core\nvoid main() { }\n";

    @TempDir
    Path root;

    private void write(String path, String text) throws IOException {
        Path file = this.root.resolve("shaders").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private void draw(String stem) throws IOException {
        write("world0/" + stem + ".vsh", VERTEX);
        write("world0/" + stem + ".fsh", FRAGMENT);
    }

    private void compute(String stem, int sizeX) throws IOException {
        write("world0/" + stem + ".csh", "#version 430\nlayout(local_size_x = " + sizeX + ") in;\nvoid main() { }\n");
    }

    private AvelPack load() throws Exception {
        try (AvelPackSource source = AvelPackLoader.open(this.root)) {
            return AvelPackLoader.load(source, Map.of(), null);
        }
    }

    private AvelPassDirectives passes(String properties) throws Exception {
        write("shaders.properties", properties);
        draw("composite");
        return load().passes();
    }

    private static List<Integer> localSizes(AvelPack pack, String stem) {
        return pack.computeChain(AvelDimension.OVERWORLD, AvelProgramId.parse(stem))
                .stages()
                .stream()
                .map(stage -> stage.directives().localSize()[0])
                .toList();
    }

    @Test
    void slotNumbers() {
        assertEquals(new AvelProgramId(AvelProgramKind.COMPOSITE, 99), AvelProgramId.parse("composite99"));
        assertNull(AvelProgramId.parse("composite100"));
        assertNull(AvelProgramId.parse("composite01"));
        assertNull(AvelProgramId.parse("final1"));
    }

    @Test
    void lightningFallback() {
        assertEquals(AvelProgramKind.SHADOW_ENTITIES, AvelProgramKind.SHADOW_LIGHTNING.fallback());
    }

    @Test
    void setupHasNoDraw() throws Exception {
        draw("setup");
        compute("setup", 1);
        compute("setup_a", 2);
        AvelPack pack = load();
        assertNull(pack.program(AvelDimension.OVERWORLD, AvelProgramId.parse("setup")));
        assertEquals(List.of(1, 2), localSizes(pack, "setup"));
    }

    @Test
    void beginKeepsDraw() throws Exception {
        draw("begin3");
        compute("begin3_a", 1);
        AvelPack pack = load();
        assertNotNull(pack.program(AvelDimension.OVERWORLD, new AvelProgramId(AvelProgramKind.BEGIN, 3)));
        assertEquals(List.of(1), localSizes(pack, "begin3"));
    }

    @Test
    void disabledPassDropsStages() throws Exception {
        write("shaders.properties", "program.world0/composite1.enabled = false\n");
        draw("composite1");
        compute("composite1", 1);
        AvelPack pack = load();
        assertNull(pack.program(AvelDimension.OVERWORLD, AvelProgramId.parse("composite1")));
        assertNull(pack.computeChain(AvelDimension.OVERWORLD, AvelProgramId.parse("composite1")));
    }

    @Test
    void disabledLetterSkipped() throws Exception {
        write("shaders.properties", "program.composite2_a.enabled = 1 > 2\n");
        compute("composite2_a", 1);
        compute("composite2_b", 2);
        assertEquals(List.of(2), localSizes(load(), "composite2"));
    }

    @Test
    void disabledFallsBack() throws Exception {
        write("shaders.properties", "program.gbuffers_terrain.enabled = false\n");
        draw("gbuffers_terrain");
        draw("gbuffers_textured_lit");
        AvelPack pack = load();
        assertEquals(AvelProgramKind.GBUFFERS_TEXTURED_LIT, pack.resolve(AvelDimension.OVERWORLD, AvelProgramKind.GBUFFERS_TERRAIN).id().kind());
    }

    @Test
    void toggleFollowsBranch() throws Exception {
        write("shaders.properties", """
                #ifdef AVEL
                    program.world0/composite1.enabled = true
                #else
                    program.world0/composite1.enabled = false
                #endif
                """);
        draw("composite1");
        assertNotNull(load().program(AvelDimension.OVERWORLD, AvelProgramId.parse("composite1")));
    }

    @Test
    void disabledKeepsConstants() throws Exception {
        write("shaders.properties", "program.composite5.enabled = false\n");
        write("world0/composite5.vsh", VERTEX);
        write("world0/composite5.fsh", "#version 330 core\nconst int colortex4Format = RGBA16F;\nconst bool colortex4Clear = false;\nvoid main() { }\n");
        write("world0/composite6.vsh", VERTEX);
        write("world0/composite6.fsh", "#version 330 core\nconst bool colortex4Clear = true;\nvoid main() { }\n");
        AvelPack pack = load();
        assertNull(pack.program(AvelDimension.OVERWORLD, AvelProgramId.parse("composite5")));
        assertEquals("RGBA16F", pack.constants().raw("colortex4Format"));
        assertEquals("true", pack.constants().raw("colortex4Clear"));
    }

    @Test
    void computeOrder() throws Exception {
        draw("composite3");
        compute("composite3_b", 3);
        compute("composite3", 1);
        compute("composite3_a", 2);
        assertEquals(List.of(1, 2, 3), localSizes(load(), "composite3"));
    }

    @Test
    void computeNeedsDispatch() throws Exception {
        draw("gbuffers_terrain");
        compute("shadow_a", 1);
        compute("gbuffers_terrain_a", 1);
        AvelPack pack = load();
        assertNotNull(pack.computeChain(AvelDimension.OVERWORLD, AvelProgramId.of(AvelProgramKind.SHADOW)));
        assertNull(pack.computeChain(AvelDimension.OVERWORLD, AvelProgramId.of(AvelProgramKind.GBUFFERS_TERRAIN)));
    }

    @Test
    void blendFactors() throws Exception {
        AvelPassDirectives.Blend water = passes("blend.gbuffers_water = SRC_ALPHA ONE_MINUS_SRC_ALPHA ONE ONE_MINUS_SRC_ALPHA\n").blend("gbuffers_water");
        assertEquals(AvelPassDirectives.Factor.SRC_ALPHA, water.srcRgb());
        assertEquals(AvelPassDirectives.Factor.ONE_MINUS_SRC_ALPHA, water.dstAlpha());
    }

    @Test
    void bufferBlendOff() throws Exception {
        AvelPassDirectives passes = passes("blend.gbuffers_water.colortex3 = off\n");
        assertEquals(Map.of(3, AvelPassDirectives.Blend.OFF), passes.bufferBlends("gbuffers_water"));
    }

    @Test
    void gauxBlendIsColortex4() throws Exception {
        AvelPassDirectives passes = passes("blend.composite.gaux1 = ONE ONE ONE ONE\n");
        assertTrue(passes.bufferBlends("composite").get(4).isEnabled());
    }

    @Test
    void shortBlendRejected() throws Exception {
        write("shaders.properties", "blend.composite1 = ONE ONE\n");
        draw("composite");
        AvelPack pack = load();
        assertNull(pack.passes().blend("composite1"));
        assertTrue(pack.diagnostics().stream().anyMatch(line -> line.contains("blend.composite1")));
    }

    @Test
    void flipByTarget() throws Exception {
        AvelPassDirectives passes = passes("flip.composite2.colortex4 = true\nflip.deferred_pre.gaux2 = false\n");
        assertEquals(Map.of(4, true), passes.flips("composite2"));
        assertEquals(Map.of(5, false), passes.flips("deferred_pre"));
    }

    @Test
    void scaleFills() throws Exception {
        AvelPassDirectives passes = passes("scale.composite5 = 0.5 0.25 0.5\nscale.composite6 = 0.5\n");
        assertEquals(new AvelPassDirectives.Scale(0.5f, 0.25f, 0.5f), passes.scale("composite5"));
        assertEquals(new AvelPassDirectives.Scale(0.5f, 0.0f, 0.0f), passes.scale("composite6"));
    }

    @Test
    void bufferObjectBytes() throws Exception {
        AvelPassDirectives passes = passes("bufferObject.0 = 4096\nbufferObject.2 = 16 true 0.5 0.5\nbufferObject.9 = 16\n");
        assertEquals(List.of(0, 2), List.copyOf(passes.bufferObjects().keySet()));
        assertEquals(4096L, passes.bufferObjects().get(0).bytes(1920, 1080));
        assertEquals(8294400L, passes.bufferObjects().get(2).bytes(1920, 1080));
    }

    @Test
    void programBlendDefaults() throws Exception {
        AvelPassDirectives passes = passes("blend.shadow_cutout = SRC_ALPHA ONE_MINUS_SRC_ALPHA ONE ZERO\n");
        assertTrue(passes.programBlend("shadow_cutout", AvelProgramKind.SHADOW_CUTOUT).isEnabled());
        assertEquals(AvelPassDirectives.Blend.OFF, passes.programBlend("shadow_solid", AvelProgramKind.SHADOW_SOLID));
        assertEquals(AvelPassDirectives.Blend.SPIDER_EYES, passes.programBlend("gbuffers_spidereyes", AvelProgramKind.GBUFFERS_SPIDEREYES));
        assertNull(passes.programBlend("gbuffers_terrain", AvelProgramKind.GBUFFERS_TERRAIN));
    }

    @Test
    void attachmentBlends() throws Exception {
        AvelPassDirectives passes = passes("blend.composite.gaux1 = ONE ONE ONE ONE\n");
        AvelPassDirectives.Blend[] blends = passes.attachmentBlends("composite", new int[] {0, 4});
        assertNull(blends[0]);
        assertTrue(blends[1].isEnabled());
        assertNull(passes.attachmentBlends("composite", new int[] {0, 1}));
    }

    @Test
    void passFlips() throws Exception {
        AvelPassDirectives passes = passes("flip.composite2.colortex4 = true\nflip.composite2.colortex6 = true\nflip.composite3.colortex1 = false\n");
        assertArrayEquals(new int[] {4, 1, 4, 6}, passes.passFlips("composite2", new int[] {4, 1}));
        assertArrayEquals(new int[] {0}, passes.passFlips("composite3", new int[] {0, 1}));
        assertArrayEquals(new int[] {2}, passes.passFlips("composite4", new int[] {2}));
    }

    @Test
    void indirectDispatch() throws Exception {
        AvelPassDirectives passes = passes("bufferObject.0 = 64\nindirect.composite_a = 0 16\n");
        assertEquals(new AvelPassDirectives.IndirectDispatch(0, 16), passes.indirectDispatch("composite_a"));
        assertNull(passes.indirectDispatch("composite"));
    }

    @Test
    void unknownFeatureReported() throws Exception {
        write("shaders.properties", "iris.features.required = COMPUTE_SHADERS TESSELLATION_SHADERS FUTURE_FEATURE\n");
        draw("composite");
        String report = String.join("\n", load().diagnostics());
        assertTrue(report.contains("FUTURE_FEATURE"));
        assertFalse(report.contains("TESSELLATION_SHADERS"));
        assertFalse(report.contains("COMPUTE_SHADERS"));
    }

    @Test
    void unsupportedPropertyReported() throws Exception {
        write("shaders.properties", "shadowTerain = false\ndynamicHandLight = true\nbackFace.solid = true\n");
        draw("gbuffers_terrain");
        List<String> diagnostics = load().diagnostics();
        assertEquals(1, diagnostics.size());
        assertTrue(diagnostics.get(0).contains("backFace.solid"));
    }

    @Test
    void optionalFeatureMacros() throws Exception {
        write("shaders.properties", "iris.features.optional = custom_images FADE_VARIABLE\n");
        write("world0/composite.vsh", VERTEX);
        write("world0/composite.fsh", """
                #version 330 core
                #ifdef IRIS_FEATURE_custom_images
                float images;
                #endif
                #ifdef IRIS_FEATURE_SSBO
                float buffers;
                #endif
                void main() { }
                """);
        String fragment = load().program(AvelDimension.OVERWORLD, AvelProgramId.parse("composite")).stage(AvelShaderStage.FRAGMENT);
        assertTrue(fragment.contains("float images;"));
        assertFalse(fragment.contains("float buffers;"));
    }

    @Test
    void weatherSecondWord() throws Exception {
        write("shaders.properties", "weather = true false\ndynamicHandLight = false\n");
        draw("gbuffers_terrain");
        AvelPack pack = load();
        assertTrue(pack.properties().flag("weather", false));
        assertFalse(pack.properties().flag("weatherParticles", true));
        assertFalse(pack.properties().flag("dynamicHandLight", true));
    }
}
