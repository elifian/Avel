package dev.elifian.avel.common.pack.load.manifest;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import dev.elifian.avel.common.api.menu.AvelMenuLayer;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.emit.AvelShaderCompilers;
import dev.elifian.avel.common.shader.host.AvelHostPrelude;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.ir.AvelShaderIr.LayerFill;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AvelMenuLayersTest {
    private static final List<AvelShaderSession.ImplicitImport> HOST = List.of(new AvelShaderSession.ImplicitImport("@avel/prelude.avsl", null), new AvelShaderSession.ImplicitImport("@avel/avel.avsl", "avel"));

    @Test
    void everyLayerOfThePackBecomesALayerOfItsKind() throws IOException {
        AvelShaderSession.Result result = check();
        List<AvelMenuLayer> layers = AvelMenuLayers.layers(result, path -> new byte[0]);
        assertEquals(result.layers().size(), layers.size());
        for (int i = 0; i < layers.size(); i++) {
            AvelMenuLayer layer = layers.get(i);
            AvelShaderSession.PlacedLayer placed = result.layers().get(i);
            assertEquals(kind(placed.layer().fill()), layer.kind(), placed.layer().name());
            assertEquals(placed.layer().pages(), layer.pages());
            assertEquals(placed.layer().blend().name(), layer.blend().name());
        }
    }

    @Test
    void codeLayerReadsItsOptionsThroughMenuUniforms() throws IOException {
        List<AvelMenuLayer> layers = AvelMenuLayers.layers(check(), path -> new byte[0]);
        AvelMenuLayer shafts = layers.stream().filter(layer -> layer.label().equals("shafts")).findFirst().orElseThrow();
        String source = shafts.shaderSource();
        assertTrue(source.startsWith("#version 410 core\n"), source);
        assertTrue(source.contains("layout(location = 0) in vec2 texcoord;"), source);
        assertTrue(source.contains("uniform float menuOption_GODRAY_STRENGTH;"), source);
        assertTrue(source.contains("uniform float menuOption_GODRAYS;"), source);
        assertTrue(source.contains("!= 0.0;"), source);
        assertEquals("plain", AvelMenuLayers.annotate("plain", "not a layer"));
    }

    @Test
    void codeLayersLinkWithTheMenuVertexShader(@TempDir Path directory) throws IOException, InterruptedException {
        assumeTrue(AvelShaderCompilers.isAvailable(), "glslangValidator and spirv-val are not on PATH");
        Path vertex = directory.resolve("layer.vert");
        try (InputStream stream = AvelMenuLayersTest.class.getResourceAsStream("/assets/avel/shaders/runtime/menu/layer.vsh")) {
            Files.write(vertex, stream.readAllBytes());
        }
        List<String> failures = new ArrayList<>();
        for (AvelMenuLayer layer : AvelMenuLayers.layers(check(), path -> new byte[0])) {
            if (layer.kind() != AvelMenuLayer.Kind.SHADER) continue;
            Path fragment = Files.writeString(directory.resolve(layer.label() + ".frag"), layer.shaderSource());
            String error = AvelShaderCompilers.link(List.of(vertex, fragment), AvelShaderTarget.GLSL_410);
            if (error != null) failures.add(layer.label() + ":\n" + error + AvelShaderCompilers.numbered(layer.shaderSource()));
        }
        assertEquals(List.of(), failures, () -> String.join("\n\n", failures));
    }

    private static AvelMenuLayer.Kind kind(LayerFill fill) {
        if (fill instanceof LayerFill.Gradient) return AvelMenuLayer.Kind.COLOR;
        return fill instanceof LayerFill.Picture ? AvelMenuLayer.Kind.TEXTURE : AvelMenuLayer.Kind.SHADER;
    }

    private static AvelShaderSession.Result check() {
        AvelShaderSession.Result result = new AvelShaderSession(AvelMenuLayersTest::resource, HOST).check("pack.avsl");
        assertTrue(result.isClean(), () -> result.problems().toString());
        assertFalse(result.layers().isEmpty());
        return result;
    }

    private static String resource(String path) {
        if (path.equals(AvelHostPrelude.PATH)) return AvelTestPrelude.text();
        String name = path.equals("@avel/avel.avsl") ? "/assets/avel/avelsl/avel.avsl" : "/avelsl/pack/" + path;
        try (InputStream stream = AvelMenuLayersTest.class.getResourceAsStream(name)) {
            return stream == null ? null : new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new UncheckedIOException(exception);
        }
    }
}
