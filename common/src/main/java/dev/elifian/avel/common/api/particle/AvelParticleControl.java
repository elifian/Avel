package dev.elifian.avel.common.api.particle;

import dev.elifian.chaoslib.common.api.ChaosApi;
//#if MC >= 26.3
//$$ import net.minecraft.client.particle.SingleQuadParticle;
//#else
import net.minecraft.client.particle.ParticleRenderType;
//#endif

/** Pack shading of each particle render type. Flags survive pack reloads and may be changed from any thread. */
@ChaosApi.Since("0.1.0")
public interface AvelParticleControl {
//#if MC >= 26.3
    //$$ /** Sets how particles of layer are drawn; AvelParticleFlags.NONE restores the default. */
    //$$ void setFlags(SingleQuadParticle.Layer layer, AvelParticleFlags flags);
//$$
    //$$ /** Flags of layer; AvelParticleFlags.NONE when none were set. */
    //$$ AvelParticleFlags flags(SingleQuadParticle.Layer layer);
//#else
    /** Sets how particles of renderType are drawn; AvelParticleFlags.NONE restores the default. */
    void setFlags(ParticleRenderType renderType, AvelParticleFlags flags);

    /** Flags of renderType; AvelParticleFlags.NONE when none were set. */
    AvelParticleFlags flags(ParticleRenderType renderType);
//#endif
}
