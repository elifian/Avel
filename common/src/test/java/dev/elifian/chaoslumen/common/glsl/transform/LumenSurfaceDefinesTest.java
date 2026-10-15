package dev.elifian.chaoslumen.common.glsl.transform;

import static dev.elifian.chaoslumen.common.glsl.transform.LumenGlslTransformerTest.line;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import dev.elifian.chaoslumen.common.api.shader.LumenShaderHook;
import dev.elifian.chaoslumen.common.api.shader.LumenShaderInjection;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferChannel;
import dev.elifian.chaoslumen.common.api.surface.LumenGbufferLayout;
import dev.elifian.chaoslumen.common.api.surface.LumenSurfaceEncoding;
import dev.elifian.chaoslumen.common.api.surface.LumenSurfaceField;
import dev.elifian.chaoslumen.common.glsl.layout.LumenVertexLayouts;
import dev.elifian.chaoslumen.common.pack.program.LumenDimension;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramId;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramKind;
import dev.elifian.chaoslumen.common.pack.program.LumenProgramSource;
import dev.elifian.chaoslumen.common.pack.program.LumenShaderStage;
import dev.elifian.chaoslumen.common.pack.properties.directive.LumenProgramDirectives;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class LumenSurfaceDefinesTest {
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
    private static final LumenGbufferLayout FORWARD_LIT = new LumenGbufferLayout(Map.of(
            LumenSurfaceField.NORMAL, new LumenGbufferChannel(LumenSurfaceField.NORMAL, 4, "rgb", LumenSurfaceEncoding.RAW, false),
            LumenSurfaceField.SPECULAR, new LumenGbufferChannel(LumenSurfaceField.SPECULAR, 6, "r", LumenSurfaceEncoding.RAW, false),
            LumenSurfaceField.MATERIAL_ID, new LumenGbufferChannel(LumenSurfaceField.MATERIAL_ID, 6, "g", LumenSurfaceEncoding.UNORM8_ID, false)),
            true, "test");
    private static final LumenGbufferLayout DEFERRED = new LumenGbufferLayout(Map.of(
            LumenSurfaceField.NORMAL, new LumenGbufferChannel(LumenSurfaceField.NORMAL, 4, "ba", LumenSurfaceEncoding.OCTAHEDRAL, true)),
            false, "test");

    @Test
    void forwardLitChannels() {
        String fragment = transform(THREE_TARGETS, new int[] {0, 6, 4}, FORWARD_LIT);
        assertEquals("#define LUMEN_SURFACE_FORWARD_LIT", line(fragment, "#define LUMEN_SURFACE_FORWARD_LIT"));
        assertEquals("#define LUMEN_SURFACE_ALBEDO_SOURCE lumen_out_0.rgba", line(fragment, "#define LUMEN_SURFACE_ALBEDO_SOURCE"));
        assertEquals("#define LUMEN_SURFACE_NORMAL_SOURCE lumen_out_2.rgb", line(fragment, "#define LUMEN_SURFACE_NORMAL_SOURCE"));
        assertEquals("#define LUMEN_SURFACE_SPECULAR_SOURCE lumen_out_1.r", line(fragment, "#define LUMEN_SURFACE_SPECULAR_SOURCE"));
        assertEquals("#define LUMEN_SURFACE_SPECULAR_MEMBER specular.x", line(fragment, "#define LUMEN_SURFACE_SPECULAR_MEMBER"));
        assertEquals("#define LUMEN_SURFACE_MATERIAL_ID_SOURCE lumen_out_1.g", line(fragment, "#define LUMEN_SURFACE_MATERIAL_ID_SOURCE"));
        assertEquals("#define LUMEN_SURFACE_MATERIAL_ID_DECODE lumen_surfaceDecodeUnorm8Id", line(fragment, "#define LUMEN_SURFACE_MATERIAL_ID_DECODE"));
        assertNull(line(fragment, "#define LUMEN_SURFACE_NORMAL_VIEW_SPACE"));
    }

    @Test
    void unwrittenTargetSkipped() {
        String fragment = transform(TWO_TARGETS, new int[] {0, 6}, FORWARD_LIT);
        assertNull(line(fragment, "#define LUMEN_SURFACE_NORMAL_SOURCE"));
        assertEquals("#define LUMEN_SURFACE_SPECULAR_SOURCE lumen_out_1.r", line(fragment, "#define LUMEN_SURFACE_SPECULAR_SOURCE"));
    }

    @Test
    void octahedralViewNormal() {
        String fragment = transform(THREE_TARGETS, new int[] {0, 6, 4}, DEFERRED);
        assertNull(line(fragment, "#define LUMEN_SURFACE_FORWARD_LIT"));
        assertEquals("#define LUMEN_SURFACE_NORMAL_SOURCE lumen_out_2.ba", line(fragment, "#define LUMEN_SURFACE_NORMAL_SOURCE"));
        assertEquals("#define LUMEN_SURFACE_NORMAL_DECODE lumen_surfaceDecodeOctahedral", line(fragment, "#define LUMEN_SURFACE_NORMAL_DECODE"));
        assertEquals("#define LUMEN_SURFACE_NORMAL_VIEW_SPACE", line(fragment, "#define LUMEN_SURFACE_NORMAL_VIEW_SPACE"));
    }

    private static String transform(String fragment, int[] drawBuffers, LumenGbufferLayout gbuffer) {
        LumenShaderInjection surfaceHook = LumenShaderInjection.builder("mod")
                .hook(LumenShaderHook.SURFACE, LumenGlslTransformerTest.testShader("surface_emission"))
                .build();
        Map<LumenShaderStage, String> stages = new EnumMap<>(LumenShaderStage.class);
        stages.put(LumenShaderStage.VERTEX, VERTEX);
        stages.put(LumenShaderStage.FRAGMENT, fragment);
        LumenProgramSource program = new LumenProgramSource(LumenDimension.OVERWORLD, LumenProgramId.of(LumenProgramKind.GBUFFERS_TERRAIN),
                "gbuffers_terrain", stages, new LumenProgramDirectives(drawBuffers, null, null, null, null, null, null, false));
        LumenTransformContext context = new LumenTransformContext(LumenProgramKind.GBUFFERS_TERRAIN, LumenVertexLayouts.vanillaBlock(), drawBuffers,
                Map.of(), List.of(surfaceHook), null, LumenGlslTransformerTest.MODERN_GLSL, Map.of(), gbuffer, true, false);
        return LumenGlslTransformer.transform(program, context).stages().get(LumenShaderStage.FRAGMENT);
    }
}
