package dev.elifian.avel.common.pack.load;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.option.AvelOptionStore;
import dev.elifian.avel.common.pack.program.AvelComputeChain;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramId;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.pack.properties.AvelPackFeature;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AvelSyntheticPackTest {
    private static final String VERTEX = "#version 330 core\nvoid main() { gl_Position = vec4(0.0); }\n";
    private static final String SETTINGS = "#define QUALITY 2 //[1 2 3]\n//#define FANCY\n#ifdef FANCY\n#endif\n";

    @TempDir
    Path root;

    private void write(String path, String text) throws IOException {
        Path file = this.root.resolve("shaders").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private void draw(String stem, String fragment) throws IOException {
        write("world0/" + stem + ".vsh", VERTEX);
        write("world0/" + stem + ".fsh", fragment);
    }

    private AvelPack load(Map<String, String> values, String profile) throws Exception {
        try (AvelPackSource source = AvelPackLoader.open(this.root)) {
            return AvelPackLoader.load(source, values, profile);
        }
    }

    private String fragment(String stem) throws Exception {
        return load(Map.of(), null).program(AvelDimension.OVERWORLD, AvelProgramId.parse(stem)).stage(AvelShaderStage.FRAGMENT);
    }

    private void writeOptionPack(String properties) throws IOException {
        write("lib/settings.glsl", SETTINGS);
        draw("composite", "#version 330 core\n#include \"/lib/settings.glsl\"\nvoid main() {}\n");
        write("shaders.properties", properties);
    }

    private static String compute(int sizeX) {
        return "#version 430\nlayout(local_size_x = " + sizeX + ") in;\nvoid main() {}\n";
    }

    @Test
    void macroSpansLines() throws Exception {
        write("lib/print.glsl", "#define PRINT(list) float printed = float list;\n");
        draw("final", """
                #version 330 core
                #include "/lib/print.glsl"
                void main() {
                    PRINT((
                        1.0 // first
                    ))
                }
                """);
        String fragment = fragment("final");
        assertTrue(fragment.replace(" ", "").contains("floatprinted=float(1.0);"));
        assertFalse(fragment.contains("PRINT"));
    }

    @Test
    void emptyMacroVanishesFromItsLine() throws Exception {
        draw("final", """
                #version 330 core
                #define QUALIFIER
                layout(std430, binding = 0) QUALIFIER buffer Data { uint values[]; };
                void main() {}
                """);
        String fragment = fragment("final");
        assertFalse(fragment.contains("QUALIFIER"));
        assertTrue(fragment.contains("buffer Data"));
    }

    @Test
    void commentHidesDirective() throws Exception {
        draw("final", """
                #version 330 core
                /* first comment
                */ float visible = 1.0; /* second comment
                #define HIDDEN 1
                */
                #ifdef HIDDEN
                float hidden = 1.0;
                #endif
                void main() {}
                """);
        String fragment = fragment("final");
        assertTrue(fragment.contains("float visible"));
        assertFalse(fragment.contains("float hidden"));
    }

    @Test
    void hexLiteralCondition() throws Exception {
        draw("final", """
                #version 330 core
                #if 0xFF == 255 && 0x1Fu == 31
                float hexadecimal = 1.0;
                #endif
                void main() {}
                """);
        assertTrue(fragment("final").contains("float hexadecimal"));
    }

    @Test
    void shaderVersionMacroIsDefined() throws Exception {
        draw("final", """
                #version 330 core
                #if __VERSION__ < 130
                float legacy = 1.0;
                #else
                float modern = 1.0;
                #endif
                void main() {}
                """);
        String fragment = fragment("final");
        assertTrue(fragment.contains("float modern"));
        assertFalse(fragment.contains("float legacy"));
    }

    @Test
    void emptyMacroOperandCountsAsDefined() throws Exception {
        draw("final", """
                #version 330 core
                #define FLAG
                #if (defined FLAG && FLAG) || 0
                float enabled = 1.0;
                #endif
                void main() {}
                """);
        assertTrue(fragment("final").contains("float enabled"));
    }

    @Test
    void looseDirectivesDoNotRefuseThePack() throws Exception {
        draw("final", """
                #version 330 core
                #error guarded by a setting that is on
                #ifdef
                float unnamedGroup = 1.0;
                #endif
                #endif
                void main() {}
                """);
        assertTrue(fragment("final").contains("float unnamedGroup"));
    }

    @Test
    void commentContinuationEnds() throws Exception {
        draw("final", "#version 330 core\r\nvoid main() {\r\n    /// ---- RAYMARCHING ---- \\\\\\\r\n\r\n    int samples = 4;\r\n}\r\n");
        assertTrue(fragment("final").lines().anyMatch(line -> line.strip().startsWith("int samples")));
    }

    @Test
    void extensionsHoisted() throws Exception {
        write("lib/ssbo.glsl", "#extension GL_ARB_shader_storage_buffer_object : enable\nint fromInclude;\n");
        draw("composite", """
                #version 330 core
                int first;
                #ifdef NEVER
                #extension GL_ARB_inactive : enable
                #endif
                #include "/lib/ssbo.glsl"
                #extension GL_ARB_shader_storage_buffer_object : enable
                void main() {}
                """);
        String fragment = fragment("composite");
        List<String> lines = fragment.lines().toList();
        assertEquals("#version 330 core", lines.get(0));
        assertEquals("#extension GL_ARB_shader_storage_buffer_object : enable", lines.get(1));
        assertEquals(1, fragment.split("#extension", -1).length - 1);
        assertFalse(fragment.contains("GL_ARB_inactive"));
    }

    @Test
    void missingInclude() throws Exception {
        draw("gbuffers_basic", "#version 330 core\n#include \"/lib/missing.glsl\"\nvoid main() {}\n");
        AvelPackException exception = assertThrows(AvelPackException.class, () -> load(Map.of(), null));
        assertTrue(exception.problems().stream().anyMatch(problem -> problem.contains("missing.glsl")));
    }

    @Test
    void macroDoublingIsBounded() throws Exception {
        StringBuilder source = new StringBuilder("#version 330 core\n#define M0 1.0\n");
        for (int level = 1; level <= 30; level++) {
            source.append("#define M")
                    .append(level)
                    .append(" M")
                    .append(level - 1)
                    .append(" + M")
                    .append(level - 1)
                    .append('\n');
        }
        draw("final", source + "float total = M30;\nvoid main() {}\n");
        AvelPackException exception = assertThrows(AvelPackException.class, () -> load(Map.of(), null));
        assertTrue(exception.problems().stream().anyMatch(problem -> problem.contains("macro expansion exceeds")));
    }

    @Test
    void includeFanOutIsBounded() throws Exception {
        for (int level = 0; level < 24; level++) {
            write("lib/level" + level + ".glsl", "#include \"/lib/level" + (level + 1) + ".glsl\"\n#include \"/lib/level" + (level + 1) + ".glsl\"\n");
        }
        write("lib/level24.glsl", "float leaf;\n");
        draw("final", "#version 330 core\n#include \"/lib/level0.glsl\"\nvoid main() {}\n");
        AvelPackException exception = assertThrows(AvelPackException.class, () -> load(Map.of(), null));
        assertTrue(exception.problems().stream().anyMatch(problem -> problem.contains("stage truncated")));
    }

    @Test
    void renderTargetsComment() throws Exception {
        draw("composite3", "#version 330 core\nvoid main() {}\n/* RENDERTARGETS: 2,5 */\n");
        AvelPack pack = load(Map.of(), null);
        assertArrayEquals(new int[] {2, 5}, pack.program(AvelDimension.OVERWORLD, AvelProgramId.parse("composite3")).directives().drawBuffers());
    }

    @Test
    void computeChainOrder() throws Exception {
        draw("composite3", "#version 330 core\nvoid main() {}\n");
        write("world0/composite3_b.csh", compute(16));
        write("world0/composite3.csh", compute(4));
        write("world0/composite3_a.csh", compute(8));
        write("shaders.properties", "program.world0/composite3_a.enabled = false\n");
        AvelComputeChain chain = load(Map.of(), null).computeChain(AvelDimension.OVERWORLD, AvelProgramId.parse("composite3"));
        assertEquals(2, chain.stages().size());
        assertArrayEquals(new int[] {4, 1, 1}, chain.stages().get(0).directives().localSize());
        assertArrayEquals(new int[] {16, 1, 1}, chain.stages().get(1).directives().localSize());
    }

    @Test
    void workGroupsConstant() throws Exception {
        draw("composite3", "#version 330 core\nvoid main() {}\n");
        write("world0/composite3.csh", "#version 430\nlayout(local_size_x = 4) in;\nconst ivec3 workGroups = ivec3(2, 3, 4);\nvoid main() {}\n");
        AvelComputeChain chain = load(Map.of(), null).computeChain(AvelDimension.OVERWORLD, AvelProgramId.parse("composite3"));
        assertArrayEquals(new int[] {2, 3, 4}, chain.stages().get(0).directives().workGroups());
    }

    @Test
    void profileFlattens() throws Exception {
        writeOptionPack("""
                profile.LOW = QUALITY=1 !program.world0/composite1
                profile.HIGH = profile.LOW QUALITY=3 FANCY
                """);
        AvelPack pack = load(Map.of(), "HIGH");
        assertEquals(Map.of("QUALITY", "3", "FANCY", "true", "program.world0/composite1", "false"), pack.properties().profiles().get("HIGH"));
    }

    @Test
    void optionInPropertyValue() throws Exception {
        writeOptionPack("""
                image.test = test RGBA \\
                    QUALITY 64
                """);
        assertEquals("test RGBA 2 64", load(Map.of(), null).properties().flags().get("image.test"));
        assertEquals("test RGBA 1 64", load(Map.of("QUALITY", "1"), null).properties().flags().get("image.test"));
    }

    @Test
    void optionInPropertyCondition() throws Exception {
        writeOptionPack("""
                profile.HIGH = QUALITY=3
                #if QUALITY >= 3
                    flagHigh = true
                #endif
                """);
        assertNull(load(Map.of(), null).properties().flags().get("flagHigh"));
        assertEquals("true", load(Map.of(), "HIGH").properties().flags().get("flagHigh"));
    }

    @Test
    void optionTogglesProgram() throws Exception {
        writeOptionPack("""
                profile.HIGH = FANCY
                program.world0/composite.enabled = FANCY
                """);
        AvelProgramId composite = AvelProgramId.parse("composite");
        AvelPack defaults = load(Map.of(), null);
        assertEquals("false", defaults.properties().programToggles().get("world0/composite"));
        assertNull(defaults.program(AvelDimension.OVERWORLD, composite));
        assertNotNull(load(Map.of(), "HIGH").program(AvelDimension.OVERWORLD, composite));
    }

    @Test
    void presetReplacesDefault() throws Exception {
        write("shaders.properties", "image.test = test RGBA QUALITY 64\n");
        draw("final", "#version 330 core\n" + SETTINGS + "void main() {}\n");
        try (AvelPackSource source = AvelPackLoader.open(this.root)) {
            AvelPack pack = AvelPackLoader.load(source, Map.of("QUALITY", "3"), Map.of(), null, Map.of(), AvelPackFeature.all());
            assertEquals("3", pack.options().options().get("QUALITY").defaultValue());
            assertEquals("test RGBA 3 64", pack.properties().flags().get("image.test"));
        }
    }

    @Test
    void playerBeatsPreset() throws Exception {
        write("shaders.properties", "image.test = test RGBA QUALITY 64\n");
        draw("final", "#version 330 core\n" + SETTINGS + "void main() {}\n");
        try (AvelPackSource source = AvelPackLoader.open(this.root)) {
            AvelPack pack = AvelPackLoader.load(source, Map.of("QUALITY", "3"), Map.of("QUALITY", "1"), null, Map.of(), AvelPackFeature.all());
            assertEquals("test RGBA 1 64", pack.properties().flags().get("image.test"));
        }
    }

    @Test
    void invalidPresetIgnored() throws Exception {
        draw("final", "#version 330 core\n" + SETTINGS + "void main() {}\n");
        try (AvelPackSource source = AvelPackLoader.open(this.root)) {
            AvelPack pack = AvelPackLoader.load(source, Map.of("QUALITY", "7"), Map.of(), null, Map.of(), AvelPackFeature.all());
            assertEquals("2", pack.options().options().get("QUALITY").defaultValue());
        }
    }

    @Test
    void storeRoundTrip(@TempDir Path shaderpacks) throws Exception {
        Path file = AvelOptionStore.settingsFile(shaderpacks, "Pack.zip");
        Map<String, String> values = Map.of("SHADOW_QUALITY", "-1", "CLOUD_STYLE", "a:b=c#d");
        AvelOptionStore.write(file, values, "LOW");
        AvelOptionStore.SavedSettings saved = AvelOptionStore.read(file);
        assertEquals(values, saved.values());
        assertEquals("LOW", saved.profile());
    }

    @Test
    void missingStoreEmpty(@TempDir Path shaderpacks) throws Exception {
        Path file = AvelOptionStore.settingsFile(shaderpacks, "Pack.zip");
        assertEquals(AvelOptionStore.SavedSettings.EMPTY, AvelOptionStore.read(file));
    }
}
