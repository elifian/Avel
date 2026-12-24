package dev.elifian.avel.common.shader.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.elifian.avel.common.glsl.layout.AvelFrameLayout;
import dev.elifian.avel.common.shader.check.AvelShaderSession;
import dev.elifian.avel.common.shader.host.AvelHostUniform.Type;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

final class AvelHostPreludeTest {
    private static AvelShaderSession.Result check(String prelude, String source) {
        Map<String, String> files = Map.of(AvelHostPrelude.PATH, prelude, "main.avsl", source);
        return new AvelShaderSession(files::get, List.of(new AvelShaderSession.ImplicitImport(AvelHostPrelude.PATH, null))).check("main.avsl");
    }

    @Test
    void everyFrameMemberIsDeclaredAsAvelSlSeesIt() {
        String prelude = AvelTestPrelude.text();
        for (AvelFrameLayout.Member member : AvelFrameLayout.members()) {
            AvelHostUniform uniform = AvelHostPrelude.frameUniform(AvelHostPrelude.PATH, member.name());
            assertEquals(member.isArray(), uniform == null, member.name());
            if (uniform == null) continue;
            assertEquals(member.type().glsl(), uniform.storage().slName(), member.name());
            assertTrue(prelude.contains("\nuniform " + uniform.type().slName() + " " + member.name() + ";\n"), member.name());
        }
        assertTrue(prelude.contains("\nuniform bool firstPersonCamera;\n"));
        assertTrue(prelude.contains("\nuniform mat3 normalMatrix;\n"));
        assertTrue(prelude.contains("\nuniform int isEyeInWater;\n"));
    }

    @Test
    void stagesAndElementsKeepTheirNumbers() {
        String prelude = AvelTestPrelude.text();
        assertTrue(prelude.contains("const int MC_RENDER_STAGE_NONE = 0;\n"));
        assertTrue(prelude.contains("const int MC_RENDER_STAGE_HAND_TRANSLUCENT = 23;\n"));
        assertTrue(prelude.contains("const int AVEL_ELEMENT_SKY = 1;\n"));
        assertTrue(prelude.contains("const int AVEL_ELEMENT_WEATHER = 32;\n"));
        assertTrue(prelude.contains("const int CAT_DESERT = 12;\n"));
        assertTrue(prelude.contains("const int PPT_SNOW = 2;\n"));
        assertTrue(prelude.contains("const int BIOME_WARPED_FOREST = 2;\n"));
    }

    @Test
    void presenceConstantFollowsTheModWhileItsUniformsStayDeclared() {
        String absent = AvelHostPrelude.generate(false, AvelTestPrelude.SKY_ELEMENTS, AvelTestPrelude.BIOMES, List.of());
        String present = AvelHostPrelude.generate(true, AvelTestPrelude.SKY_ELEMENTS, AvelTestPrelude.BIOMES, List.of());
        assertTrue(absent.contains("const bool DISTANT_HORIZONS = false;"));
        assertTrue(present.contains("const bool DISTANT_HORIZONS = true;"));
        for (String prelude : List.of(absent, present)) {
            assertTrue(prelude.contains("uniform mat4 dhProjection;"));
            assertTrue(prelude.contains("texture sampler2D dhDepthTex0;"));
        }
    }

    @Test
    void modUniformsAreDeclaredByKind() {
        String prelude = AvelHostPrelude.generate(false, AvelTestPrelude.SKY_ELEMENTS, AvelTestPrelude.BIOMES, List.of(new AvelHostUniform("aurora_intensity", Type.FLOAT), new AvelHostUniform("aurora_noise", Type.SAMPLER_2D)));
        assertTrue(prelude.contains("uniform float aurora_intensity;"));
        assertTrue(prelude.contains("texture sampler2D aurora_noise;"));
    }

    @Test
    void generatedPreludeChecksCleanAndNamesBehindThePresenceConstantResolve() {
        String source = "float reach() {\n    if (DISTANT_HORIZONS && dhNearPlane > 1.0) return dhFarPlane;\n    return far + float(renderStage == MC_RENDER_STAGE_SKY);\n}\n";
        for (boolean isPresent : new boolean[] {false, true}) {
            AvelShaderSession.Result result = check(AvelHostPrelude.generate(isPresent, AvelTestPrelude.SKY_ELEMENTS, AvelTestPrelude.BIOMES, isPresent ? AvelIntegrationUniforms.DISTANT_HORIZONS : List.of()), source);
            assertEquals(List.of(), result.problems());
            assertFalse(result.modules().isEmpty());
        }
    }
}
