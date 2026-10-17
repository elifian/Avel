package dev.elifian.avel.common.glsl.transform;

import static dev.elifian.avel.common.glsl.transform.AvelGlslTransformerTest.line;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.elifian.avel.common.api.shader.AvelShaderHook;
import dev.elifian.avel.common.api.shader.AvelShaderInjection;
import dev.elifian.avel.common.api.surface.AvelGbufferChannel;
import dev.elifian.avel.common.api.surface.AvelGbufferLayout;
import dev.elifian.avel.common.api.surface.AvelSurfaceEncoding;
import dev.elifian.avel.common.api.surface.AvelSurfaceField;
import dev.elifian.avel.common.glsl.layout.AvelVertexLayouts;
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

class AvelSurfaceDefinesTest {
    private static final String VERTEX = """
            #version 120
            varying vec2 texcoord;
            void main() {
                gl_Position = ftransform();
                texcoord = (gl_TextureMatrix[0] * gl_MultiTexCoord0).xy;
            }
            """;
    private static final String THREE_TARGETS = """
            #version 120
            uniform sampler2D gtexture;
            varying vec2 texcoord;
            void main() {
                gl_FragData[0] = texture2D(gtexture, texcoord);
                gl_FragData[1] = vec4(0.5, 254.0 / 255.0, 1.0, 1.0);
                gl_FragData[2] = vec4(0.0, 1.0, 0.0, 1.0);
            }
            """;
    private static final String TWO_TARGETS = """
            #version 120
            uniform sampler2D gtexture;
            varying vec2 texcoord;
            void main() {
                gl_FragData[0] = texture2D(gtexture, texcoord);
                gl_FragData[1] = vec4(0.5, 254.0 / 255.0, 1.0, 1.0);
            }
            """;
    private static final AvelGbufferLayout FORWARD_LIT = new AvelGbufferLayout(Map.of(
            AvelSurfaceField.NORMAL, new AvelGbufferChannel(AvelSurfaceField.NORMAL, 4, "rgb", AvelSurfaceEncoding.RAW, false),
            AvelSurfaceField.SPECULAR, new AvelGbufferChannel(AvelSurfaceField.SPECULAR, 6, "r", AvelSurfaceEncoding.RAW, false),
            AvelSurfaceField.MATERIAL_ID, new AvelGbufferChannel(AvelSurfaceField.MATERIAL_ID, 6, "g", AvelSurfaceEncoding.UNORM8_ID, false)),
            true, "test");
    private static final AvelGbufferLayout DEFERRED = new AvelGbufferLayout(Map.of(
            AvelSurfaceField.NORMAL, new AvelGbufferChannel(AvelSurfaceField.NORMAL, 4, "ba", AvelSurfaceEncoding.OCTAHEDRAL, true)),
            false, "test");

    @Test
    void forwardLitChannels() {
        String fragment = transform(THREE_TARGETS, new int[] {0, 6, 4}, FORWARD_LIT);
        assertEquals("#define AVEL_SURFACE_FORWARD_LIT", line(fragment, "#define AVEL_SURFACE_FORWARD_LIT"));
        assertEquals("#define AVEL_SURFACE_ALBEDO_SOURCE avel_out_0.rgba", line(fragment, "#define AVEL_SURFACE_ALBEDO_SOURCE"));
        assertEquals("#define AVEL_SURFACE_NORMAL_SOURCE avel_out_2.rgb", line(fragment, "#define AVEL_SURFACE_NORMAL_SOURCE"));
        assertEquals("#define AVEL_SURFACE_SPECULAR_SOURCE avel_out_1.r", line(fragment, "#define AVEL_SURFACE_SPECULAR_SOURCE"));
        assertEquals("#define AVEL_SURFACE_SPECULAR_MEMBER specular.x", line(fragment, "#define AVEL_SURFACE_SPECULAR_MEMBER"));
        assertEquals("#define AVEL_SURFACE_MATERIAL_ID_SOURCE avel_out_1.g", line(fragment, "#define AVEL_SURFACE_MATERIAL_ID_SOURCE"));
        assertEquals("#define AVEL_SURFACE_MATERIAL_ID_DECODE avel_surfaceDecodeUnorm8Id", line(fragment, "#define AVEL_SURFACE_MATERIAL_ID_DECODE"));
        assertNull(line(fragment, "#define AVEL_SURFACE_NORMAL_VIEW_SPACE"));
    }

    @Test
    void unwrittenTargetSkipped() {
        String fragment = transform(TWO_TARGETS, new int[] {0, 6}, FORWARD_LIT);
        assertNull(line(fragment, "#define AVEL_SURFACE_NORMAL_SOURCE"));
        assertEquals("#define AVEL_SURFACE_SPECULAR_SOURCE avel_out_1.r", line(fragment, "#define AVEL_SURFACE_SPECULAR_SOURCE"));
    }

    @Test
    void octahedralViewNormal() {
        String fragment = transform(THREE_TARGETS, new int[] {0, 6, 4}, DEFERRED);
        assertNull(line(fragment, "#define AVEL_SURFACE_FORWARD_LIT"));
        assertEquals("#define AVEL_SURFACE_NORMAL_SOURCE avel_out_2.ba", line(fragment, "#define AVEL_SURFACE_NORMAL_SOURCE"));
        assertEquals("#define AVEL_SURFACE_NORMAL_DECODE avel_surfaceDecodeOctahedral", line(fragment, "#define AVEL_SURFACE_NORMAL_DECODE"));
        assertEquals("#define AVEL_SURFACE_NORMAL_VIEW_SPACE", line(fragment, "#define AVEL_SURFACE_NORMAL_VIEW_SPACE"));
    }

    private static String transform(String fragment, int[] drawBuffers, AvelGbufferLayout gbuffer) {
        AvelShaderInjection surfaceHook = AvelShaderInjection.builder("mod")
                .hook(AvelShaderHook.SURFACE, AvelGlslTransformerTest.testShader("surface_emission"))
                .build();
        Map<AvelShaderStage, String> stages = new EnumMap<>(AvelShaderStage.class);
        stages.put(AvelShaderStage.VERTEX, VERTEX);
        stages.put(AvelShaderStage.FRAGMENT, fragment);
        AvelProgramSource program = new AvelProgramSource(AvelDimension.OVERWORLD, AvelProgramId.of(AvelProgramKind.GBUFFERS_TERRAIN),
                "gbuffers_terrain", stages, new AvelProgramDirectives(drawBuffers, null, null, null, null, null, null, false));
        AvelTransformContext context = new AvelTransformContext(AvelProgramKind.GBUFFERS_TERRAIN, AvelVertexLayouts.vanillaBlock(), drawBuffers,
                Map.of(), List.of(surfaceHook), null, AvelGlslTransformerTest.MODERN_GLSL, Map.of(), gbuffer, true, false);
        return AvelGlslTransformer.transform(program, context).stages().get(AvelShaderStage.FRAGMENT);
    }
}
