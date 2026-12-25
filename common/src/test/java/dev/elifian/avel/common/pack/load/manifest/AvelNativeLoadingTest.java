package dev.elifian.avel.common.pack.load.manifest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.api.surface.AvelGbufferChannel;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.api.surface.AvelSurfaceEncoding;
import dev.elifian.avel.common.api.surface.AvelSurfaceField;
import dev.elifian.avel.common.pack.AvelPack;
import dev.elifian.avel.common.pack.AvelPackContents;
import dev.elifian.avel.common.pack.AvelPackException;
import dev.elifian.avel.common.pack.load.AvelPackLoader;
import dev.elifian.avel.common.pack.source.AvelPackSource;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AvelNativeLoadingTest {
    @TempDir
    Path root;

    private void write(String path, String text) throws IOException {
        Path file = this.root.resolve("shaders").resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, text);
    }

    private AvelPack load(Map<String, String> values) throws Exception {
        try (AvelPackSource source = AvelPackLoader.open(this.root)) {
            return AvelPackLoader.load(source, values, null);
        }
    }

    private List<String> problems(String manifest) throws IOException {
        write("avel.json5", manifest);
        return assertThrows(AvelPackException.class, () -> load(Map.of())).problems();
    }

    @Test
    void manifestOfAnotherFormatIsOneProblem() throws Exception {
        assertEquals(List.of("avel.json5: format must be 2, got 1"), problems("{ format: 1, options: {}, passes: [], }"));
        assertEquals(List.of("avel.json5: format must be 2, got null"), problems("{ source: \"pack.avsl\" }"));
    }

    @Test
    void manifestKeysAreChecked() throws Exception {
        assertEquals(List.of("avel.json5: options belongs in the AvelSL source", "avel.json5: source must name the AvelSL file, like \"pack.avsl\""), problems("{ format: 2, options: {} }"));
        assertEquals(List.of("avel.json5: source names gone.avsl, which is not in the pack"), problems("{ format: 2, source: \"gone.avsl\" }"));
    }

    @Test
    void nativeContentsFollowTheOptions() throws Exception {
        write("avel.json5", "// marker\n{ format: 2, source: \"pack.avsl\", }");
        write("pack.avsl", """
                option bool SHADOWS = true;
                target sceneTex : RGBA16F surface(color);
                pass shadow when(SHADOWS) view(shadow) draws(default) {
                    vertex { position = vertex.position; }
                    fragment { }
                }
                pass terrain draws(terrain_solid) {
                    vertex { position = vertex.position; }
                    fragment { sceneTex = vec4(1.0); }
                }
                """);
        AvelPackContents shadowed = load(Map.of()).contents();
        assertEquals(List.of(false, true, false), List.of(shadowed.hasSky(), shadowed.hasShadows(), shadowed.hasCompute()));
        AvelPackContents unshadowed = load(Map.of("SHADOWS", "false")).contents();
        assertEquals(List.of(false, false, false), List.of(unshadowed.hasSky(), unshadowed.hasShadows(), unshadowed.hasCompute()));
    }

    @Test
    void surfaceDeclarationsBecomeTheGbufferLayout() throws Exception {
        write("avel.json5", "{ format: 2, source: \"pack.avsl\", }");
        write("pack.avsl", """
                target sceneTex : RGBA16F surface(color);
                target surfaceTex : RGBA8 surface(lightmap: rg, material: b);
                pass terrain draws(terrain_solid) {
                    vertex { position = vertex.position; }
                    fragment { sceneTex = vec4(1.0); surfaceTex = vec4(0.0); }
                }
                """);
        AvelPack pack = load(Map.of());
        AvelGbufferLayout layout = pack.contents().gbuffer();
        assertEquals(List.of(), pack.diagnostics());
        assertTrue(layout.isForwardLit() && layout.isLinear());
        assertEquals(new AvelGbufferChannel(AvelSurfaceField.LIGHTMAP, 1, "rg", AvelSurfaceEncoding.RAW, false), layout.channel(AvelSurfaceField.LIGHTMAP));
        assertEquals(new AvelGbufferChannel(AvelSurfaceField.MATERIAL_ID, 1, "b", AvelSurfaceEncoding.UNORM8_ID, false), layout.channel(AvelSurfaceField.MATERIAL_ID));
    }

    @Test
    void aPackWithoutAColourTargetWarns() throws Exception {
        write("avel.json5", "{ format: 2, source: \"pack.avsl\", }");
        write("pack.avsl", """
                target sceneTex : RGBA16F;
                pass terrain draws(terrain_solid) {
                    vertex { position = vertex.position; }
                    fragment { sceneTex = vec4(1.0); }
                }
                """);
        assertEquals(List.of("no target declares surface(color), surface(gamma_color) or surface(albedo): mod shader hooks cannot read or change the colour of the frame"), load(Map.of()).diagnostics());
    }
}
