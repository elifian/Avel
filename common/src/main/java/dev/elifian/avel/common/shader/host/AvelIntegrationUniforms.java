package dev.elifian.avel.common.shader.host;

import dev.elifian.avel.common.shader.host.AvelHostUniform.Type;
import java.util.List;

/** The uniforms each optional integration provides. They are declared whether or not the mod is installed, so a pack names them behind its presence constant. */
public final class AvelIntegrationUniforms {
    public static final List<AvelHostUniform> DISTANT_HORIZONS = List.of(
            new AvelHostUniform("dhProjection", Type.MAT4),
            new AvelHostUniform("dhProjectionInverse", Type.MAT4),
            new AvelHostUniform("dhPreviousProjection", Type.MAT4),
            new AvelHostUniform("dhNearPlane", Type.FLOAT),
            new AvelHostUniform("dhFarPlane", Type.FLOAT),
            new AvelHostUniform("dhRenderDistance", Type.INT),
            new AvelHostUniform("dhDepthTex", Type.SAMPLER_2D),
            new AvelHostUniform("dhDepthTex0", Type.SAMPLER_2D),
            new AvelHostUniform("dhDepthTex1", Type.SAMPLER_2D),
            new AvelHostUniform("avel_dhBlockAtlas", Type.SAMPLER_2D));

    /** Every integration table, in the order the prelude lists them. */
    public static final List<List<AvelHostUniform>> ALL = List.of(DISTANT_HORIZONS);

    private AvelIntegrationUniforms() {
    }
}
