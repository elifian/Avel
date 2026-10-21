package dev.elifian.avel.common.runtime.draw;

import dev.elifian.avel.common.api.material.AvelEmission;
import dev.elifian.avel.common.api.particle.AvelParticleFlags;
import dev.elifian.avel.common.api.shader.AvelProgramFamily;
import dev.elifian.avel.common.api.shader.AvelProgramProvider;
//#if MC >= 26.3
//$$ import dev.elifian.avel.common.runtime.draw.host.AvelHostPipelines;
//#endif
import dev.elifian.avel.common.world.render.AvelParticles;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
//#if MC >= 26.3
//$$ import net.minecraft.client.particle.SingleQuadParticle;
//#else
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.ShaderInstance;
//#endif

final class AvelParticleDraws {
    private static final String TEXTURE_ATTRIBUTE = "UV0";
    private static final int NO_DRAW_FLAGS = 0;

    private final Supplier<List<AvelProgramProvider>> programProviders;
    //#if MC >= 26.3
    //$$ private final Map<SingleQuadParticle.Layer, AvelProgramFamily> providedFamilies = new IdentityHashMap<>();
    //#else
    private final Map<ParticleRenderType, AvelProgramFamily> providedFamilies = new IdentityHashMap<>();
    //#endif
    private boolean hasWrittenDrawState;

    AvelParticleDraws(Supplier<List<AvelProgramProvider>> programProviders) {
        this.programProviders = programProviders;
    }

    //#if MC >= 26.3
    //$$ AvelProgramFamily familyFor(String pipelineLocation) {
        //$$ if (!AvelHostPipelines.isParticle(pipelineLocation)) return null;
        //$$ SingleQuadParticle.Layer layer = AvelParticles.drawingLayer();
        //$$ AvelProgramFamily provided = layer == null ? null : providedFamily(layer);
        //$$ return provided != null ? provided : AvelProgramFamily.PARTICLES;
    //$$ }
    //#else
    AvelProgramFamily familyFor(ShaderInstance shader) {
        ParticleRenderType renderType = AvelParticles.drawingRenderType();
        if (renderType == null) return null;
        AvelProgramFamily provided = providedFamily(renderType);
        if (provided != null) return provided;
        return drawsTexturedQuads(renderType, shader) ? AvelProgramFamily.PARTICLES : null;
    }
    //#endif

    void writeDrawState(AvelDrawUniforms drawUniforms) {
        AvelParticleFlags flags = AvelParticles.drawingFlags();
        if (flags.isDefault()) return;
        drawUniforms.writeDrawEmission(flags.emission());
        drawUniforms.writeDrawFlags(flags.isUnlit() ? AvelDrawFlag.UNLIT.mask() : NO_DRAW_FLAGS);
        this.hasWrittenDrawState = true;
    }

    void resetDrawState(AvelDrawUniforms drawUniforms) {
        if (!this.hasWrittenDrawState) return;
        drawUniforms.writeDrawEmission(AvelEmission.NONE);
        drawUniforms.writeDrawFlags(NO_DRAW_FLAGS);
        this.hasWrittenDrawState = false;
    }

    //#if MC >= 26.3
    //$$ private AvelProgramFamily providedFamily(SingleQuadParticle.Layer renderType) {
    //#else
    private AvelProgramFamily providedFamily(ParticleRenderType renderType) {
    //#endif
        if (this.providedFamilies.containsKey(renderType)) return this.providedFamilies.get(renderType);
        AvelProgramFamily family = null;
        for (AvelProgramProvider provider : this.programProviders.get()) {
            family = provider.familyFor(renderType);
            if (family != null) {
                break;
            }
        }
        this.providedFamilies.put(renderType, family);
        return family;
    }

    //#if MC < 26.3
    private static boolean drawsTexturedQuads(ParticleRenderType renderType, ShaderInstance shader) {
        boolean drawsOwnGeometry = renderType == ParticleRenderType.CUSTOM || renderType == ParticleRenderType.NO_RENDER;
        return !drawsOwnGeometry && shader.getVertexFormat().getElementAttributeNames().contains(TEXTURE_ATTRIBUTE);
    }
    //#endif
}
