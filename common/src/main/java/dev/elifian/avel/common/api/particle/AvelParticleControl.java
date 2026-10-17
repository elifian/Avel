package dev.elifian.avel.common.api.particle;

import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.client.particle.ParticleRenderType;

/** Pack shading of each particle render type. Flags survive pack reloads and may be changed from any thread. */
@ChaosApi.Since("0.1.0")
public interface AvelParticleControl {
    /** Sets how particles of renderType are drawn; AvelParticleFlags.NONE restores the default. */
    void setFlags(ParticleRenderType renderType, AvelParticleFlags flags);

    /** Flags of renderType; AvelParticleFlags.NONE when none were set. */
    AvelParticleFlags flags(ParticleRenderType renderType);
}
