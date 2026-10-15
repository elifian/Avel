package dev.elifian.chaoslumen.common.runtime.draw;

import dev.elifian.chaoslumen.common.api.material.LumenEmission;
import dev.elifian.chaoslumen.common.api.particle.LumenParticleFlags;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramFamily;
import dev.elifian.chaoslumen.common.api.shader.LumenProgramProvider;
import dev.elifian.chaoslumen.common.world.render.LumenParticles;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.ShaderInstance;

final class LumenParticleDraws {
    private static final String TEXTURE_ATTRIBUTE = "UV0";
    private static final int NO_DRAW_FLAGS = 0;

    private final Supplier<List<LumenProgramProvider>> programProviders;
    private final Map<ParticleRenderType, LumenProgramFamily> providedFamilies = new IdentityHashMap<>();
    private boolean hasWrittenDrawState;

    LumenParticleDraws(Supplier<List<LumenProgramProvider>> programProviders) {
        this.programProviders = programProviders;
    }

    LumenProgramFamily familyFor(ShaderInstance shader) {
        ParticleRenderType renderType = LumenParticles.drawingRenderType();
        if (renderType == null) {
            return null;
        }
        LumenProgramFamily provided = providedFamily(renderType);
        if (provided != null) {
            return provided;
        }
        return drawsTexturedQuads(renderType, shader) ? LumenProgramFamily.PARTICLES : null;
    }

    void writeDrawState(LumenDrawUniforms drawUniforms) {
        LumenParticleFlags flags = LumenParticles.drawingFlags();
        if (flags.isDefault()) {
            return;
        }
        drawUniforms.writeDrawEmission(flags.emission());
        drawUniforms.writeDrawFlags(flags.isUnlit() ? LumenDrawFlag.UNLIT.mask() : NO_DRAW_FLAGS);
        this.hasWrittenDrawState = true;
    }

    void resetDrawState(LumenDrawUniforms drawUniforms) {
        if (!this.hasWrittenDrawState) {
            return;
        }
        drawUniforms.writeDrawEmission(LumenEmission.NONE);
        drawUniforms.writeDrawFlags(NO_DRAW_FLAGS);
        this.hasWrittenDrawState = false;
    }

    private LumenProgramFamily providedFamily(ParticleRenderType renderType) {
        if (this.providedFamilies.containsKey(renderType)) {
            return this.providedFamilies.get(renderType);
        }
        LumenProgramFamily family = null;
        for (LumenProgramProvider provider : this.programProviders.get()) {
            family = provider.familyFor(renderType);
            if (family != null) {
                break;
            }
        }
        this.providedFamilies.put(renderType, family);
        return family;
    }

    private static boolean drawsTexturedQuads(ParticleRenderType renderType, ShaderInstance shader) {
        boolean drawsOwnGeometry = renderType == ParticleRenderType.CUSTOM
                || renderType == ParticleRenderType.NO_RENDER;
        return !drawsOwnGeometry && shader.getVertexFormat().getElementAttributeNames().contains(TEXTURE_ATTRIBUTE);
    }
}
