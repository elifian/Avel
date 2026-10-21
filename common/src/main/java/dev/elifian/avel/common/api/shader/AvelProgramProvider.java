package dev.elifian.avel.common.api.shader;

import dev.elifian.chaoslib.common.api.ChaosApi;
import java.util.List;
import net.minecraft.client.renderer.RenderType;
//#if MC >= 26.3
//$$ import com.mojang.renderpearl.api.pipeline.RenderPipeline;
//$$ import net.minecraft.client.particle.SingleQuadParticle;
//#else
import net.minecraft.client.particle.ParticleRenderType;
import net.minecraft.client.renderer.ShaderInstance;
//#endif

/**
 * Maps custom render types and shaders to pack program families. Providers run by priority; the first match wins.
 */
@ChaosApi.Since("0.1.0")
public interface AvelProgramProvider {
//#if MC >= 26.3
    //$$ /** Returns the family of a vanilla or modded RenderPipeline, or null when not handled. */
    //$$ AvelProgramFamily familyFor(RenderPipeline pipeline);
//#else
    /** Returns the family of a vanilla or modded ShaderInstance, or null when not handled. */
    AvelProgramFamily familyFor(ShaderInstance shader);
//#endif

    /**
     * Returns the family of a render type that has no shader state (for example Flywheel instancing), or
     * null when not handled.
     */
    default AvelProgramFamily familyFor(RenderType renderType) {
        return null;
    }

//#if MC >= 26.3
    //$$ /** Returns the family whose pack program draws the particles of layer, or null for AvelProgramFamily.PARTICLES. */
    //$$ default AvelProgramFamily familyFor(SingleQuadParticle.Layer layer) {
        //$$ return null;
    //$$ }
//#else
    /**
     * Returns the family whose pack program draws the particles of renderType, or null for the
     * default: AvelProgramFamily.PARTICLES for textured particles, the shader mapping otherwise.
     */
    default AvelProgramFamily familyFor(ParticleRenderType renderType) {
        return null;
    }
//#endif

    /**
     * Returns the injection for the pack program that replaces shader, applied on top of the family
     * injections of AvelInjectionProviders; AvelShaderInjection.none() by default. Return the same
     * injection instance every time and register its AvelShaderInjection.uniformProvider() once.
     */
//#if MC >= 26.3
    //$$ default AvelShaderInjection injection(RenderPipeline pipeline) {
//#else
    default AvelShaderInjection injection(ShaderInstance shader) {
//#endif
        return AvelShaderInjection.none();
    }

    /**
     * Returns the mod program that draws shader when the pack ships it, or null to use the family only. It must be
     * one of .programs().
     */
//#if MC >= 26.3
    //$$ default AvelModProgram programFor(RenderPipeline pipeline) {
//#else
    default AvelModProgram programFor(ShaderInstance shader) {
//#endif
        return null;
    }

    /** Every mod program .programFor can return; read once when the provider is registered. */
    default List<AvelModProgram> programs() {
        return List.of();
    }

    /** Ordering among providers; higher is consulted first. */
    default int priority() {
        return 0;
    }

    /** Unique id used in pipeline cache keys and diagnostics. */
    String id();
}
