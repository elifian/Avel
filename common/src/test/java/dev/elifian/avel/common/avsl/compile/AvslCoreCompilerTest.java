package dev.elifian.avel.common.avsl.compile;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelShaderHook;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

class AvslCoreCompilerTest {
    private static final String FILE = "shaders/core/glow.avsl";
    private static final List<String> ENTITY_FORMAT = List.of("Position", "Color", "UV0", "UV1", "UV2", "Normal");
    private static final Set<String> ENTITY_BINDINGS = Set.of("DynamicTransforms", "Projection", "Fog", "Globals", "Lighting", "Sampler0", "Sampler1", "Sampler2");

    private final Map<String, String> files = new HashMap<>();
    private final List<String> problems = new ArrayList<>();

    private AvslCoreShader compile(String avsl, List<String> attributes) throws IOException {
        this.files.put(FILE, avsl);
        return AvslCoreCompiler.compile("test:glow", FILE, this.files::get, attributes, this.problems);
    }

    private static JsonObject uniform(AvslCoreShader shader, String name) {
        for (var element : JsonParser.parseString(shader.definition()).getAsJsonObject().getAsJsonArray("uniforms")) {
            JsonObject uniform = element.getAsJsonObject();
            if (uniform.get("name").getAsString().equals(name)) return uniform;
        }
        return null;
    }

    @Test
    void uniformDefaultsReachTheVanillaDefinitionAndPackDrawsCopyThem() throws Exception {
        AvslCoreShader shader = compile("""
                uniform float Hue = 0.25;
                uniform vec3 Tint = vec3(1.0, -0.5, 0.0);
                uniform float Unused = 2.0;
                shader {
                    fragment { color.rgb *= Tint * Hue; }
                }
                """, ENTITY_FORMAT);
        assertNotNull(shader, this.problems::toString);
        JsonArray tint = uniform(shader, "Tint").getAsJsonArray("values");
        assertEquals(List.of(1.0f, -0.5f, 0.0f), List.of(tint.get(0).getAsFloat(), tint.get(1).getAsFloat(), tint.get(2).getAsFloat()));
        assertEquals("float", uniform(shader, "Hue").get("type").getAsString());
        assertNull(uniform(shader, "Unused"));
        assertEquals(Set.of(new AvslCoreShader.DrawUniform("Hue", "avsl_test_glow_Hue"), new AvslCoreShader.DrawUniform("Tint", "avsl_test_glow_Tint")), Set.copyOf(shader.drawUniforms()));
    }

    @Test
    void pipelineUniformsReadTheDeclaredBlockInDeclarationOrderOrFallBackToDefaults() throws Exception {
        String avsl = """
                uniform float Hue = 0.25;
                uniform vec3 Tint = vec3(1.0, -0.5, 0.0);
                uniform float Unused = 2.0;
                shader {
                    fragment { color.rgb *= Tint * Hue * GameTime; }
                }
                """;
        this.files.put(FILE, avsl);
        Set<String> bindings = new HashSet<>(ENTITY_BINDINGS);
        bindings.add("AvslUniforms");
        AvslCoreShader withBlock = AvslCoreCompiler.compilePipeline("test:glow", FILE, this.files::get, ENTITY_FORMAT, bindings, this.problems);
        assertNotNull(withBlock, this.problems::toString);
        assertTrue(withBlock.fragmentSource().contains("layout(std140) uniform AvslUniforms {\n    float Hue;\n    vec3 Tint;\n    float Unused;\n};"), withBlock.fragmentSource());
        assertTrue(withBlock.fragmentSource().contains("#include <minecraft:globals.glsl>"), withBlock.fragmentSource());
        assertEquals(Set.of(new AvslCoreShader.DrawUniform("AvslUniforms", "avsl_test_glow_AvslUniforms"), new AvslCoreShader.DrawUniform("Globals", "avsl_test_glow_Globals")), Set.copyOf(withBlock.drawUniforms()));
        AvslCoreShader withoutBlock = AvslCoreCompiler.compilePipeline("test:glow", FILE, this.files::get, ENTITY_FORMAT, ENTITY_BINDINGS, this.problems);
        assertNotNull(withoutBlock, this.problems::toString);
        assertTrue(withoutBlock.fragmentSource().contains("const vec3 Tint = vec3(1.0, -0.5, 0.0);"), withoutBlock.fragmentSource());
        assertFalse(withoutBlock.fragmentSource().contains("AvslUniforms"), withoutBlock.fragmentSource());
        assertEquals(Set.of(new AvslCoreShader.DrawUniform("Globals", "avsl_test_glow_Globals")), Set.copyOf(withoutBlock.drawUniforms()));
    }

    @Test
    void uniformBlockFollowsStd140Packing() throws Exception {
        this.files.put(FILE, """
                uniform float Hue = 0.25;
                uniform vec3 Tint = vec3(1.0, -0.5, 0.0);
                uniform float Strength = 1.0;
                uniform vec2 Scroll = vec2(0.0);
                uniform int Mode = 3;
                uniform vec4 Glow = vec4(1.0);
                uniform ivec3 Cell = ivec3(0);
                shader {
                    fragment { color.rgb *= Tint * Hue; }
                }
                """);
        AvslCoreShader.UniformBlock block = AvslCoreCompiler.uniformBlock("test:glow", FILE, this.files::get, this.problems);
        assertNotNull(block, this.problems::toString);
        List<String> layout = block.members().stream().map(member -> member.name() + "@" + member.offset()).toList();
        assertEquals(List.of("Hue@0", "Tint@16", "Strength@28", "Scroll@32", "Mode@40", "Glow@48", "Cell@64"), layout);
        assertEquals(80, block.size());
        assertEquals(List.of(1.0f, -0.5f, 0.0f), block.members().get(1).defaults());
        assertEquals(List.of(3.0f), block.members().get(4).defaults());
    }

    @Test
    void uniformBlockWithoutUniformsKeepsTheMinimumBufferSize() throws Exception {
        this.files.put(FILE, "shader { fragment { color.rgb *= 0.5; } }");
        AvslCoreShader.UniformBlock block = AvslCoreCompiler.uniformBlock("test:glow", FILE, this.files::get, this.problems);
        assertNotNull(block, this.problems::toString);
        assertEquals(List.of(), block.members());
        assertEquals(16, block.size());
    }

    @Test
    void pipelineShellUsesOnlyWhatTheLayoutDeclares() throws Exception {
        this.files.put(FILE, "shader { fragment { color.rgb *= GameTime; } }");
        AvslCoreShader shader = AvslCoreCompiler.compilePipeline("test:glow", FILE, this.files::get, ENTITY_FORMAT, Set.of("DynamicTransforms", "Projection", "Sampler0"), this.problems);
        assertNotNull(shader, this.problems::toString);
        String sources = shader.vertexSource() + shader.fragmentSource();
        for (String missing : List.of("Sampler1", "Sampler2", "minecraft:light.glsl", "minecraft:fog.glsl", "minecraft:globals.glsl")) assertFalse(sources.contains(missing), missing + " in\n" + sources);
        assertTrue(shader.fragmentSource().contains("const float GameTime = 0.0;"), shader.fragmentSource());
        assertTrue(shader.fragmentSource().contains("fragColor = color;"), shader.fragmentSource());
    }

    @Test
    void vanillaProgramDeclaresOnlyAttributesTheFormatHas() throws Exception {
        AvslCoreShader shader = compile("shader lighting(none) { vertex { vertex.position.y += 0.1; } }", List.of("Position", "Color", "UV0"));
        assertNotNull(shader, this.problems::toString);
        assertTrue(shader.vertexSource().contains("in vec4 Color;"));
        assertFalse(shader.vertexSource().contains("Normal;"));
        assertFalse(shader.vertexSource().contains("UV2;"));
        assertFalse(shader.programName().equals(compile("shader lighting(none) { vertex { vertex.position.y += 0.1; } }", ENTITY_FORMAT).programName()));
    }

    @Test
    void headerPicksThePackFamilyAndEmissionReachesTheSurface() throws Exception {
        AvslCoreShader shader = compile("shader family(entities_translucent) { fragment { emission = color.a; } }", ENTITY_FORMAT);
        assertNotNull(shader, this.problems::toString);
        assertEquals(AvelProgramFamily.ENTITIES_TRANSLUCENT, shader.family());
        assertTrue(shader.injection().replacesAlbedo());
        assertTrue(shader.injection().hookSource(AvelShaderHook.SURFACE).contains("avsl_test_glow_emission"));
    }

    @Test
    void outputsPassToTheFragmentUnderBothBackends() throws Exception {
        AvslCoreShader shader = compile("""
                shader {
                    vertex { out float height = vertex.position.y; }
                    fragment { color.rgb *= height; }
                }
                """, ENTITY_FORMAT);
        assertNotNull(shader, this.problems::toString);
        assertTrue(shader.fragmentSource().contains("in float height;"));
        assertTrue(shader.injection().varyings().containsKey("avsl_test_glow_height"));
    }

    @Test
    void packOnlyItemsAndUnknownFamiliesAreProblems() throws Exception {
        assertNull(compile("""
                option bool BLOOM = true;
                shader family(sparkles) { fragment { color.a = 1.0; } }
                """, ENTITY_FORMAT));
        String problems = String.join("\n", this.problems);
        assertTrue(problems.contains("option BLOOM belongs to shader packs"), problems);
        assertTrue(problems.contains("unknown family sparkles"), problems);
    }

    @Test
    void packLibraryCallsAreProblems() throws Exception {
        assertNull(compile("shader { fragment { color = avel.sky(); } }", ENTITY_FORMAT));
        assertTrue(this.problems.get(0).contains("can't call avel.sky"), this.problems.toString());
    }

    @Test
    void outputTypesThePackCannotCarryAreProblems() throws Exception {
        assertNull(compile("shader { vertex { out mat3 basis = mat3(1.0); } }", ENTITY_FORMAT));
        assertTrue(this.problems.get(0).contains("out basis is mat3"), this.problems.toString());
    }
}
