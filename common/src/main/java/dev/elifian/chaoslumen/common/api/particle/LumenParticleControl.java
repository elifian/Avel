package dev.elifian.chaoslumen.common.api.particle;

import dev.elifian.chaoslumen.common.api.shader.LumenProgramProvider;
import net.minecraft.client.particle.ParticleRenderType;

/**
 * Pack shading of particles per {@link ParticleRenderType}. Every particle render type that draws textured quads is
 * shaded by the pack's particle programs ({@code gbuffers_particles}, {@code gbuffers_particles_translucent}), modded
 * ones included; a {@link LumenProgramProvider#familyFor(ParticleRenderType)} can route a render type to another
 * program family. Flags survive pack reloads and pack switches. Thread-safe.
 */
public interface LumenParticleControl {
    /** Sets how particles of {@code renderType} are drawn; {@link LumenParticleFlags#NONE} restores the default. */
    void setFlags(ParticleRenderType renderType, LumenParticleFlags flags);

    /** Flags of {@code renderType}; {@link LumenParticleFlags#NONE} when none were set. */
    LumenParticleFlags flags(ParticleRenderType renderType);
}
