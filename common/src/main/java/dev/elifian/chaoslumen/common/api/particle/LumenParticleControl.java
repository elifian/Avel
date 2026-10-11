package dev.elifian.chaoslumen.common.api.particle;

import net.minecraft.client.particle.ParticleRenderType;

/**
 * Controls pack shading for each particle render type. Flags survive pack reloads and may be changed from any thread.
 */
public interface LumenParticleControl {
    /** Sets how particles of renderType are drawn; LumenParticleFlags.NONE restores the default. */
    void setFlags(ParticleRenderType renderType, LumenParticleFlags flags);

    /** Flags of renderType; LumenParticleFlags.NONE when none were set. */
    LumenParticleFlags flags(ParticleRenderType renderType);
}
