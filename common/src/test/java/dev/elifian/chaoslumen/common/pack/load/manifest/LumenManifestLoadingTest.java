package dev.elifian.chaoslumen.common.pack.load.manifest;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.chaoslumen.common.api.menu.LumenMenuColor;
import dev.elifian.chaoslumen.common.api.menu.LumenMenuLayer;
import dev.elifian.chaoslumen.common.pack.LumenPack;
import dev.elifian.chaoslumen.common.pack.LumenPackException;
import dev.elifian.chaoslumen.common.pack.load.LumenPackLoader;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenPassDirectives;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenProgramDirectives.BoundResource;
import dev.elifian.chaoslumen.common.pack.source.LumenPackSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LumenManifestLoadingTest {
    private static final String FRAGMENT = "#version 450 core\nlayout(location = 0) out vec4 color;\nvoid main() { color = vec4(1.0); }\n";
    private static final String COMPUTE = "#version 450 core\nlayout(local_size_x = 8, local_size_y = 8) in;\nvoid main() {}\n";

    @TempDir
    Path root;

    private void write(String path, String text) throws IOException {
        Path file = this.root.resolve("shaders").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private void writeManifest(String extraKeys) throws IOException {
        write("lumen.json5", "{ format: 1, targets: { sceneTex: {} }, passes: [{ type: \"final\", shader: \"final\", reads: [\"sceneTex\"] }], " + extraKeys + " }");
        write("final.fsh", FRAGMENT);
    }

    private LumenPack load(Map<String, String> values, String profile) throws Exception {
        try (LumenPackSource source = LumenPackLoader.open(this.root)) {
            return LumenPackLoader.load(source, values, profile);
        }
    }

    private String problems() {
        LumenPackException exception = assertThrows(LumenPackException.class, () -> load(Map.of(), null));
        return String.join("\n", exception.problems());
    }

    private static LumenProgramSource program(LumenPack pack, LumenProgramKind kind, int index) {
        return pack.program(LumenDimension.ROOT, new LumenProgramId(kind, index));
    }

    private static LumenProgramSource compute(LumenPack pack, LumenProgramKind kind, int index) {
        return pack.computeChain(LumenDimension.ROOT, new LumenProgramId(kind, index)).stages().get(0);
    }

    private LumenPack loadGraph() throws Exception {
        write("lumen.json5", """
                {
                    format: 1,
                    options: { BLOOM: false },
                    targets: {
                        sceneTex: { format: "RGBA16F" },
                        historyTex: { format: "R32UI", clear: false },
                    },
                    passes: [
                        { type: "gbuffers/water", shader: "water", writes: ["historyTex", "sceneTex"],
                          blend: { historyTex: "off" } },
                        { type: "composite", shader: "tonemap", reads: ["sceneTex"], writes: ["sceneTex"] },
                        { type: "composite", shader: "bloom", when: "BLOOM", writes: ["sceneTex"] },
                        { type: "composite", name: "sharpen", shader: "tonemap", reads: ["historyTex"],
                          writes: ["sceneTex"] },
                        { type: "final", shader: "final", reads: ["sceneTex"] },
                    ],
                }
                """);
        write("water.vsh", "#version 450 core\nvoid main() { gl_Position = vec4(0.0); }\n");
        write("water.fsh", FRAGMENT);
        write("tonemap.fsh", FRAGMENT);
        write("bloom.fsh", FRAGMENT);
        write("final.fsh", FRAGMENT);
        return load(Map.of(), null);
    }

    private LumenPack loadImages() throws Exception {
        write("lumen.json5", """
                {
                    format: 1,
                    targets: { sceneTex: { format: "RGBA16F" } },
                    images: {
                        cloudMap: { format: "R8", size: [64, 64], clear: false },
                        lightTex: { format: "R32UI", scale: [0.5, 0.5] },
                    },
                    passes: [
                        { type: "prepare", shader: "clouds", writes: ["cloudMap"], dispatch: { groups: [8, 8] } },
                        { type: "composite", shader: "light", writes: ["lightTex"], dispatch: { scale: [0.5, 0.5] } },
                        { type: "composite", shader: "fog", reads: ["sceneTex", "cloudMap", "lightTex"],
                          writes: ["sceneTex"] },
                        { type: "final", shader: "final", reads: ["sceneTex"] },
                    ],
                }
                """);
        write("clouds.csh", COMPUTE);
        write("light.csh", COMPUTE);
        write("fog.fsh", FRAGMENT);
        write("final.fsh", FRAGMENT);
        return load(Map.of(), null);
    }

    private LumenPack loadBuffers() throws Exception {
        write("lumen.json5", """
                {
                    format: 1,
                    targets: { sceneTex: { format: "RGBA16F" } },
                    buffers: { exposure: { size: 16 }, tiles: { size: 8, scale: [0.5, 0.25] } },
                    passes: [
                        { type: "composite", shader: "measure", reads: ["sceneTex"], writes: ["tiles", "exposure"],
                          dispatch: { groups: [1, 1] } },
                        { type: "composite", shader: "grade", reads: ["sceneTex", "exposure"], writes: ["sceneTex"] },
                        { type: "final", shader: "final", reads: ["sceneTex"] },
                    ],
                }
                """);
        write("measure.csh", COMPUTE);
        write("grade.fsh", FRAGMENT);
        write("final.fsh", FRAGMENT);
        return load(Map.of(), null);
    }

    @Test
    void passOrder() throws Exception {
        LumenPack pack = loadGraph();
        assertEquals("tonemap", program(pack, LumenProgramKind.COMPOSITE, 0).name());
        assertEquals("sharpen", program(pack, LumenProgramKind.COMPOSITE, 1).name());
        assertNull(program(pack, LumenProgramKind.COMPOSITE, 2));
    }

    @Test
    void writesBecomeDrawBuffers() throws Exception {
        LumenPack pack = loadGraph();
        assertArrayEquals(new int[] {1, 0}, pack.program(LumenDimension.ROOT, LumenProgramId.of(LumenProgramKind.GBUFFERS_WATER)).directives().drawBuffers());
        assertNull(pack.program(LumenDimension.ROOT, LumenProgramId.of(LumenProgramKind.FINAL)).directives().drawBuffers());
    }

    @Test
    void blendOffByTarget() throws Exception {
        assertEquals(LumenPassDirectives.Blend.OFF, loadGraph().passes().bufferBlends("water").get(1));
    }

    @Test
    void integerTargetSampler() throws Exception {
        BoundResource history = program(loadGraph(), LumenProgramKind.COMPOSITE, 1).directives().boundResources().get("historyTex");
        assertEquals("colortex1", history.uniform());
        assertEquals("usampler2D", history.type());
    }

    @Test
    void targetConstants() throws Exception {
        LumenPack pack = loadGraph();
        assertEquals("RGBA16F", pack.constants().raw("colortex0Format"));
        assertFalse(pack.constants().flag("colortex1Clear", true));
    }

    @Test
    void profileSelectsBranch() throws Exception {
        writeManifest("options: { QUALITY: { value: 1, values: [1, 2] } }, profiles: { HIGH: { QUALITY: 2 } }");
        write("final.fsh", "#version 450 core\n#if QUALITY == 2\nconst int steps = 2;\n#else\nconst int steps = 1;\n#endif\nvoid main() { }\n");
        String fragment = load(Map.of(), "HIGH").program(LumenDimension.ROOT, LumenProgramId.of(LumenProgramKind.FINAL)).stage(LumenShaderStage.FRAGMENT);
        assertTrue(fragment.contains("steps = 2"));
        assertFalse(fragment.contains("steps = 1"));
    }

    @Test
    void rangeValues() throws Exception {
        writeManifest("options: { SHADOW_RESOLUTION: { value: 2048, range: [512, 2048, 512] }, EXPOSURE: { value: 1.0, range: [0.50, 2.00, 0.25] } }");
        LumenPack pack = load(Map.of(), null);
        assertEquals(List.of("512", "1024", "1536", "2048"), pack.options().options().get("SHADOW_RESOLUTION").allowed());
        assertEquals("1.00", pack.options().value("EXPOSURE"));
    }

    @Test
    void optionSetsShadowResolution() throws Exception {
        writeManifest("options: { SHADOW_RESOLUTION: { value: 2048, range: [512, 2048, 512] } }, shadow: { resolution: \"SHADOW_RESOLUTION\", hardwareFiltering: true }");
        LumenPack pack = load(Map.of("SHADOW_RESOLUTION", "1024"), null);
        assertEquals(1024, pack.constants().integer("shadowMapResolution", 0));
        assertTrue(pack.constants().flag("shadowHardwareFiltering", false));
    }

    @Test
    void imageWrite() throws Exception {
        LumenPack pack = loadImages();
        BoundResource cloudMap = compute(pack, LumenProgramKind.PREPARE, 0).directives().boundResources().get("cloudMap");
        assertTrue(cloudMap.isImage());
        assertEquals("image2D", cloudMap.type());
        assertEquals("r8", cloudMap.imageFormat());
        assertEquals("uimage2D", compute(pack, LumenProgramKind.COMPOSITE, 0).directives().boundResources().get("lightTex").type());
    }

    @Test
    void imageRead() throws Exception {
        Map<String, BoundResource> reads = program(loadImages(), LumenProgramKind.COMPOSITE, 1).directives().boundResources();
        assertEquals("sampler2D", reads.get("cloudMap").type());
        assertEquals("usampler2D", reads.get("lightTex").type());
        assertFalse(reads.get("cloudMap").isImage());
    }

    @Test
    void bufferBindings() throws Exception {
        LumenPack pack = loadBuffers();
        assertEquals(Map.of("tiles", 1, "exposure", 0), compute(pack, LumenProgramKind.COMPOSITE, 0).directives().storageBuffers());
        assertEquals(Map.of("exposure", 0), program(pack, LumenProgramKind.COMPOSITE, 1).directives().storageBuffers());
    }

    @Test
    void bufferSizes() throws Exception {
        LumenPassDirectives passes = loadBuffers().passes();
        assertEquals(16, passes.bufferObjects().get(0).bytes(1920, 1080));
        assertEquals(2073600, passes.bufferObjects().get(1).bytes(1920, 1080));
    }

    @Test
    void textureSamplers() throws Exception {
        write("lumen.json5", """
                {
                    format: 1,
                    targets: { sceneTex: { format: "RGBA16F" } },
                    textures: {
                        grain: "textures/grain.png",
                        lut: { file: "textures/lut.bin", format: "RGBA8UI", size: [16, 16, 16],
                               pixelFormat: "RGBA_INTEGER", pixelType: "UNSIGNED_BYTE" },
                    },
                    passes: [
                        { type: "composite", shader: "grade", reads: ["sceneTex", "grain", "lut"], writes: ["sceneTex"] },
                        { type: "final", shader: "final", reads: ["sceneTex"] },
                    ],
                }
                """);
        write("textures/grain.png", "");
        write("textures/lut.bin", "");
        write("grade.fsh", FRAGMENT);
        write("final.fsh", FRAGMENT);
        Map<String, BoundResource> reads = program(load(Map.of(), null), LumenProgramKind.COMPOSITE, 0).directives().boundResources();
        assertEquals("sampler2D", reads.get("grain").type());
        assertEquals("usampler3D", reads.get("lut").type());
    }

    @Test
    void dimensionFolderOverrides() throws Exception {
        write("lumen.json5", """
                {
                    format: 1,
                    targets: { sceneTex: {} },
                    dimensions: { nether: ["minecraft:the_nether", "mymod:caves"] },
                    passes: [
                        { type: "composite", shader: "composite/fog", reads: ["sceneTex"], writes: ["sceneTex"] },
                        { type: "final", shader: "final", reads: ["sceneTex"] },
                    ],
                }
                """);
        write("composite/fog.fsh", FRAGMENT);
        write("nether/composite/fog.fsh", FRAGMENT.replace("vec4(1.0)", "vec4(0.5)"));
        write("final.fsh", FRAGMENT);
        LumenPack pack = load(Map.of(), null);
        LumenDimension nether = pack.dimensionFor("minecraft:the_nether");
        LumenProgramId fog = new LumenProgramId(LumenProgramKind.COMPOSITE, 0);
        LumenProgramId last = new LumenProgramId(LumenProgramKind.FINAL, 0);
        assertEquals(nether, pack.dimensionFor("mymod:caves"));
        assertTrue(pack.program(nether, fog).stage(LumenShaderStage.FRAGMENT).contains("vec4(0.5)"));
        assertFalse(pack.program(pack.dimensionFor("minecraft:the_end"), fog).stage(LumenShaderStage.FRAGMENT).contains("vec4(0.5)"));
        assertEquals(pack.program(LumenDimension.ROOT, last).stages(), pack.program(nether, last).stages());
    }

    @Test
    void menuColors() throws Exception {
        writeManifest("menu: { colors: { accent: \"#9FD8FF\", tooltip: \"#80102030\" } }");
        assertEquals(Map.of(LumenMenuColor.ACCENT, 0xFF9FD8FF, LumenMenuColor.TOOLTIP, 0x80102030), load(Map.of(), null).menu().colors());
    }

    @Test
    void gradientLayer() throws Exception {
        writeManifest("""
                options: { GLOW: true },
                screens: { main: ["GLOW", "[LAVA]"], LAVA: ["GLOW"] },
                menu: { layers: [{ color: ["#00000000", "#FF200800"], pages: ["LAVA"] }] }""");
        LumenMenuLayer gradient = load(Map.of(), null).menu().layers().get(0);
        assertEquals(0x00000000, gradient.topArgb());
        assertEquals(0xFF200800, gradient.bottomArgb());
        assertTrue(gradient.showsOn("LAVA"));
        assertFalse(gradient.showsOn("main"));
    }

    @Test
    void textureLayer() throws Exception {
        writeManifest("menu: { layers: [{ texture: \"menu/frame.png\", fit: \"cover\", place: \"overlay\", opacity: 0.5 }] }");
        byte[] png = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A};
        Files.createDirectories(this.root.resolve("shaders/menu"));
        Files.write(this.root.resolve("shaders/menu/frame.png"), png);
        LumenMenuLayer texture = load(Map.of(), null).menu().layers().get(0);
        assertArrayEquals(png, texture.image());
        assertEquals(LumenMenuLayer.Fit.COVER, texture.fit());
        assertEquals(LumenMenuLayer.Placement.OVERLAY, texture.placement());
        assertEquals(0.5f, texture.opacity());
    }

    @Test
    void shaderLayer() throws Exception {
        writeManifest("options: { GLOW: true }, menu: { layers: [{ shader: \"menu/sky\", blend: \"add\" }] }");
        write("menu/sky.fsh", "#version 410 core\n#ifdef GLOW\nconst float glow = 1.0;\n#else\nconst float glow = 0.0;\n#endif\nvoid main() { }\n");
        LumenMenuLayer shader = load(Map.of("GLOW", "false"), null).menu().layers().get(0);
        assertEquals(LumenMenuLayer.Blend.ADD, shader.blend());
        assertEquals(LumenMenuLayer.Placement.BACKGROUND, shader.placement());
        assertTrue(shader.shaderSource().contains("glow = 0.0"));
    }

    @Test
    void unknownKey() throws Exception {
        writeManifest("colours: {}");
        assertTrue(problems().contains("lumen.json5: colours is not a known key"));
    }

    @Test
    void optionValueNotListed() throws Exception {
        writeManifest("options: { QUALITY: { value: 3, values: [1, 2] } }");
        assertTrue(problems().contains("lumen.json5: options.QUALITY.value 3 is not one of the allowed values"));
    }

    @Test
    void profileUnknownOption() throws Exception {
        writeManifest("options: { QUALITY: { value: 1, values: [1, 2] } }, profiles: { LOW: { QUALTY: 1 } }");
        assertTrue(problems().contains("lumen.json5: profiles.LOW.QUALTY is not an option"));
    }

    @Test
    void sizelessBuffer() throws Exception {
        writeManifest("buffers: { sizelessBuffer: {} }");
        assertTrue(problems().contains("sizelessBuffer.size must be a whole number of bytes above zero"));
    }

    @Test
    void badTargetFormat() throws Exception {
        write("lumen.json5", "{ format: 1, targets: { sceneTex: { format: \"RGBA17\" } }, passes: [{ type: \"final\", shader: \"final\", reads: [\"sceneTex\"] }] }");
        write("final.fsh", FRAGMENT);
        assertTrue(problems().contains("RGBA17 is not a texture format"));
    }

    @Test
    void missingPassShader() throws Exception {
        write("lumen.json5", "{ format: 1, targets: { sceneTex: {} }, passes: [{ type: \"composite\", shader: \"missing\", writes: [\"sceneTex\"] }] }");
        assertTrue(problems().contains("needs missing.fsh, or missing.csh for a compute pass"));
    }

    @Test
    void badMenuColor() throws Exception {
        writeManifest("menu: { colors: { accent: \"teal\" } }");
        assertTrue(problems().contains("accent must be #RRGGBB or #AARRGGBB, got teal"));
    }

    @Test
    void opacityOutOfRange() throws Exception {
        writeManifest("menu: { layers: [{ color: \"#FFFFFF\", opacity: 2 }] }");
        assertTrue(problems().contains("opacity must be a number from 0 to 1, got 2"));
    }
}
