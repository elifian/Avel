package dev.elifian.avel.common.shader.emit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.host.AvelTestPrelude;
import dev.elifian.avel.common.shader.ir.AvelShaderModule;
import dev.elifian.avel.common.shader.link.AvelLinkedShader;
import dev.elifian.avel.common.shader.link.AvelShaderLinker;
import dev.elifian.avel.common.shader.link.AvelShaderSpecialization;
import dev.elifian.avel.common.shader.link.AvelShaderVertexFormat;
import dev.elifian.avel.common.shader.reflect.AvelShaderReflection;
import dev.elifian.avel.common.shader.reflect.AvelShaderTarget;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** A scene program linked for the geometry formats it is drawn with: inputs a format lacks fold to defaults, the rest take the format's locations. */
final class AvelShaderVertexFormatTest {
    private static final String TERRAIN = """
            target sceneTex : RGBA8 output;
            pass terrain draws(terrain_solid) {
                vertex {
                    out vec2 uv = vertex.uv0;
                    out vec2 lightUv = vertex.uv2;
                    out float lit = vertex.uv2.y > 0.5 ? 1.0 : 0.0;
                    out vec4 tangent = vertex.tangent;
                    out vec3 bitangent = cross(vertex.normal, vertex.tangent.xyz) * vertex.tangent.w;
                    position = vertex.position;
                }
                fragment {
                    sceneTex = vec4(uv, lightUv.y * lit, 1.0) * tangent + vec4(bitangent, 0.0);
                }
            }
            """;
    /** A 1.20.1 vanilla format without texture, light and tangent elements. */
    private static final List<String> POSITION_COLOR_NORMAL = List.of("Position", "Color", "Normal");
    /** A 26.3 format whose elements bind in another order than the canonical one, with an element no input reads. */
    private static final List<String> PARTICLE_TANGENT = List.of("Position", "UV0", "Color", "UV2", "UV1", "Normal", "avel_Tangent");

    @TempDir
    Path directory;

    private static List<AvelLinkedShader> link(List<String> elementNames) {
        AvelShaderSession.Result result = new AvelShaderSession(Map.of("main.avsl", TERRAIN)::get, List.of()).check("main.avsl");
        assertTrue(result.isClean(), () -> result.problems().toString());
        AvelShaderModule module = result.modules().get("main.avsl");
        return AvelShaderLinker.link(List.of(module), module.passes().get(0).entries(), AvelShaderSpecialization.DEFAULTS.withVertexFormat(AvelShaderVertexFormat.vanilla(elementNames)));
    }

    private static List<String> inputs(AvelShaderReflection reflection) {
        return reflection.vertexInputs().stream().map(input -> input.attribute() + " " + input.type() + "@" + input.location()).toList();
    }

    @Test
    void inputsTheFormatLacksFoldToDefaultsAndAreNotDeclared() throws IOException, InterruptedException {
        List<AvelLinkedShader> program = link(POSITION_COLOR_NORMAL);
        for (AvelShaderTarget target : AvelShaderTarget.values()) {
            List<AvelEmittedShader> emitted = AvelShaderEmitter.emit(program, target, AvelTestPrelude.HOST_UNIFORMS);
            AvelEmittedShader vertex = emitted.get(0);
            assertEquals(List.of("Position vec3@0", "Normal vec3@2"), inputs(vertex.reflection()), target::name);
            assertFalse(vertex.text().contains("avel_attribute_UV0") || vertex.text().contains("avel_attribute_UV2") || vertex.text().contains("avel_attribute_avel_Tangent"), vertex::text);
            assertTrue(vertex.text().contains("avel_io_lit = 1.0;"), vertex::text);
            assertTrue(vertex.text().contains("vec4(1.0, 0.0, 0.0, 1.0)"), vertex::text);
            this.compile(target, emitted);
        }
    }

    @Test
    void suppliedInputsTakeTheLocationOfTheirElement() throws IOException, InterruptedException {
        List<AvelLinkedShader> program = link(PARTICLE_TANGENT);
        for (AvelShaderTarget target : AvelShaderTarget.values()) {
            List<AvelEmittedShader> emitted = AvelShaderEmitter.emit(program, target, AvelTestPrelude.HOST_UNIFORMS);
            AvelEmittedShader vertex = emitted.get(0);
            assertEquals(List.of("Position vec3@0", "UV0 vec2@1", "UV2 ivec2@3", "Normal vec3@5", "avel_Tangent vec4@6"), inputs(vertex.reflection()), target::name);
            assertTrue(vertex.text().contains("layout(location = 3) in ivec2 avel_attribute_UV2;"), vertex::text);
            assertTrue(vertex.text().contains("layout(location = 6) in vec4 avel_attribute_avel_Tangent;"), vertex::text);
            this.compile(target, emitted);
        }
    }

    @Test
    void theFormatIsPartOfTheVariantKey() {
        AvelLinkedShader without = link(POSITION_COLOR_NORMAL).get(0);
        AvelLinkedShader with = link(PARTICLE_TANGENT).get(0);
        assertNotEquals(without.variantKey(), with.variantKey());
        assertTrue(without.variantKey().options().contains("vertex.uv0=default"), without.variantKey()::toString);
        assertTrue(with.variantKey().toString().contains("vertex.tangent=" + AvelShaderVertexFormat.VANILLA_PATH + "@"), with.variantKey()::toString);
        assertEquals(link(List.of("Position", "Color", "Normal", "ChunkPosition")).get(0).variantKey(), without.variantKey());
        assertNotEquals(link(List.of("Color", "Position", "Normal")).get(0).variantKey(), without.variantKey());
    }

    private void compile(AvelShaderTarget target, List<AvelEmittedShader> emitted) throws IOException, InterruptedException {
        if (!AvelShaderCompilers.isAvailable()) return;
        Path folder = Files.createDirectories(this.directory.resolve(target.name() + System.nanoTime()));
        List<Path> files = new ArrayList<>();
        for (AvelEmittedShader stage : emitted) {
            Path file = AvelShaderCompilers.write(folder, "stage", stage);
            String error = AvelShaderCompilers.compile(file, target);
            assertNull(error, () -> target + ":\n" + error + AvelShaderCompilers.numbered(stage.text()));
            files.add(file);
        }
        String error = AvelShaderCompilers.link(files, target);
        assertNull(error, () -> target + " link:\n" + error);
    }
}
