package dev.elifian.chaoslumen.common.api.shader;

import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.RenderType;
import java.util.List;
import net.minecraft.client.renderer.ShaderInstance;

/**
 * Maps custom render types and shaders to pack program families. Providers run by priority; the first match wins.
 */
@ChaosApi.Since("0.1.0")
public interface LumenProgramProvider {
    /** Returns the family of a vanilla or modded ShaderInstance, or null when not handled. */
    LumenProgramFamily familyFor(ShaderInstance shader);

    /**
     * Returns the family of a render type that has no shader state (for example Flywheel instancing), or
     * null when not handled.
     */
    default LumenProgramFamily familyFor(RenderType renderType) {
        return null;
    }

    /**
     * Returns the family whose pack program draws the particles of renderType, or null for the
     * default: LumenProgramFamily.PARTICLES for textured particles, the shader mapping otherwise.
     */
    default LumenProgramFamily familyFor(ParticleRenderType renderType) {
        return null;
    }

    /**
     * Returns the injection for the pack program that replaces shader, applied on top of the family
     * injections of LumenInjectionProviders; LumenShaderInjection.none() by default. Return the same
     * injection instance every time and register its LumenShaderInjection.uniformProvider() once.
     */
    default LumenShaderInjection injection(ShaderInstance shader) {
        return LumenShaderInjection.none();
    }

    /**
     * Returns the mod program that draws shader when the pack ships it, or null to use the family only. It must be
     * one of .programs().
     */
    default LumenModProgram programFor(ShaderInstance shader) {
        return null;
    }

    /** Every mod program .programFor can return; read once when the provider is registered. */
    default List<LumenModProgram> programs() {
        return List.of();
    }

    /** Ordering among providers; higher is consulted first. */
    default int priority() {
        return 0;
    }

    /** Unique id used in pipeline cache keys and diagnostics. */
    String id();
}
