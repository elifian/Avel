package dev.elifian.chaoslumen.common.api.particle;

import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.client.particle.ParticleRenderType;

/** Pack shading of each particle render type. Flags survive pack reloads and may be changed from any thread. */
@ChaosApi.Since("0.1.0")
public interface LumenParticleControl {
    /** Sets how particles of renderType are drawn; LumenParticleFlags.NONE restores the default. */
    void setFlags(ParticleRenderType renderType, LumenParticleFlags flags);

    /** Flags of renderType; LumenParticleFlags.NONE when none were set. */
    LumenParticleFlags flags(ParticleRenderType renderType);
}
