package dev.elifian.avel.common.glsl.transform;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.pack.program.AvelDimension;
import dev.elifian.avel.common.pack.program.AvelProgramId;
import dev.elifian.avel.common.pack.program.AvelProgramKind;
import dev.elifian.avel.common.pack.program.AvelProgramSource;
import dev.elifian.avel.common.pack.program.AvelShaderStage;
import dev.elifian.avel.common.pack.properties.directive.AvelProgramDirectives;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AvelTrigonometryTest {
    private static final String VERTEX = "#version 330 core\nvoid main() { gl_Position = vec4(0.0); }\n";

    private static String fragment(String body, boolean reducesTrigonometry) {
        String source = "#version 330 core\nin vec3 world;\nlayout(location = 0) out vec4 albedo;\n" + body;
        Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
        stages.put(AvelShaderStage.VERTEX, VERTEX);
        stages.put(AvelShaderStage.FRAGMENT, source);
        AvelProgramSource program = new AvelProgramSource(AvelDimension.OVERWORLD, AvelProgramId.of(AvelProgramKind.COMPOSITE), "composite", stages, new AvelProgramDirectives(new int[] {0}, null, null, null, null, null, null));
        AvelTransformContext context = new AvelTransformContext(AvelProgramKind.COMPOSITE, null, new int[] {0}, Map.of(), List.of(), null, AvelGlslTransformerTest.MODERN_GLSL, Map.of(), AvelGbufferLayout.defaults(), true, false, reducesTrigonometry);
        return AvelGlslTransformer.transform(program, context).stages().get(AvelShaderStage.FRAGMENT);
    }

    @Test
    void openGlKeepsTheDriverSineAndHash() {
        String text = fragment("void main() { float h = fract(sin(dot(world.xy, vec2(12.9898, 78.233))) * 43758.5453); albedo = vec4(sin(world.x), cos(world.y), h, 1.0); }\n", false);
        assertTrue(text.contains("fract(sin(dot(world.xy, vec2(12.9898, 78.233))) * 43758.5453)"));
        assertTrue(text.contains("sin(world.x), cos(world.y)"));
        assertFalse(text.contains("avel_sin"));
        assertFalse(text.contains("avel_hash"));
    }

    @Test
    void vulkanSendsSineAndCosineThroughTheReduction() {
        String text = fragment("#define WAVE(x) sin(x * 2.0)\nvoid main() { albedo = vec4(sin(world.x), cos(world.yz), WAVE(world.z)); }\n", true);
        assertTrue(text.contains("float avel_sin(float x)"));
        assertTrue(text.contains("albedo = vec4(avel_sin(world.x), avel_cos(world.yz), WAVE(world.z))"));
        assertTrue(text.contains("#define WAVE(x) avel_sin(x * 2.0)"));
    }

    @Test
    void reducedSineInAGlobalConstantIsNoLongerConstant() {
        String text = fragment("const float QUARTER_TURN = sin(1.0);\nvoid main() { albedo = vec4(QUARTER_TURN); }\n", true);
        assertTrue(text.contains("float QUARTER_TURN = avel_sin(1.0);"));
        assertFalse(text.contains("const float QUARTER_TURN"));
    }

    @Test
    void packDeclaredSineIsLeftAlone() {
        String text = fragment("float sin(float x, float scale) { return x * scale; }\nvoid main() { albedo = vec4(sin(world.x, 2.0), cos(world.y), 0.0, 1.0); }\n", true);
        assertTrue(text.contains("vec4(sin(world.x, 2.0), avel_cos(world.y)"));
    }

    @Test
    void goldbergHashBecomesBitHash() {
        String text = fragment("void main() { albedo = vec4(fract(sin(dot(world.xy + 1.0, vec2(12.9898, 78.233))) * 43758.5453), 0.0, 0.0, 1.0); }\n", true);
        assertTrue(text.contains("float avel_hash(vec2 p)"));
        assertTrue(text.matches("(?s).*albedo = vec4\\(avel_hash\\(\\s*world\\.xy \\+ 1\\.0\\s*\\), 0\\.0, 0\\.0, 1\\.0\\);.*"));
        assertFalse(text.contains("43758"));
    }

    @Test
    void movingHashAndOtherScalesKeepTheirSine() {
        String text = fragment("float t = 3.0;\nvoid main() { albedo = vec4(fract(sin(dot(world.xy, vec2(12.9898, 78.233 * t))) * 43758.5453), fract(sin(dot(world.xy, vec2(1.0, 2.0))) * 2.0), 0.0, 1.0); }\n", true);
        assertFalse(text.contains("avel_hash("));
        assertTrue(text.contains("fract(avel_sin(dot(world.xy, vec2(12.9898, 78.233 * t))) * 43758.5453)"));
        assertTrue(text.contains("fract(avel_sin(dot(world.xy, vec2(1.0, 2.0))) * 2.0)"));
    }
}
