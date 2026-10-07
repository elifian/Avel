package dev.elifian.chaoslumen.common.api.shader;

import dev.elifian.chaoslumen.common.api.LumenApi;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;

/**
 * Maps a mod's custom render types and core shaders to pack program families. Register it through
 * {@link LumenApi#registerProgramProvider}. Providers are consulted in descending {@link #priority()}, ties in
 * registration order; the first non-null result wins and ChaosLumen's built-in vanilla mapping is the last fallback.
 * GLSL that should reach every program of a family, whoever draws it, belongs in a {@link LumenInjectionProvider}.
 */
public interface LumenProgramProvider {
    /** Returns the family of a vanilla or modded {@link ShaderInstance}, or {@code null} when not handled. */
    LumenProgramFamily familyFor(ShaderInstance shader);

    /**
     * Returns the family of a render type that has no shader state (for example Flywheel instancing), or
     * {@code null} when not handled.
     */
    default LumenProgramFamily familyFor(RenderType renderType) {
        return null;
    }

    /**
     * Returns the family whose pack program draws the particles of {@code renderType}, or {@code null} for the
     * default: {@link LumenProgramFamily#PARTICLES} for textured particles, the shader mapping otherwise.
     */
    default LumenProgramFamily familyFor(ParticleRenderType renderType) {
        return null;
    }

    /**
     * Returns the injection for the pack program that replaces {@code shader}, applied on top of the family
     * injections of {@link LumenInjectionProvider}s; {@link LumenShaderInjection#none()} by default. Return the same
     * injection instance every time and register its {@link LumenShaderInjection#uniformProvider()} once.
     */
    default LumenShaderInjection injection(ShaderInstance shader) {
        return LumenShaderInjection.none();
    }

    /** Ordering among providers; higher is consulted first. */
    default int priority() {
        return 0;
    }

    /** Unique id used in pipeline cache keys and diagnostics. */
    String id();
}
