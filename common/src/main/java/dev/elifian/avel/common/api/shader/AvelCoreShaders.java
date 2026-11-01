package dev.elifian.avel.common.api.shader;

import dev.elifian.chaoslib.common.api.ChaosApi;
import net.minecraft.resources.ResourceLocation;

/** Uniform values and render types for the AvelSL core shaders mods ship as {@code assets/<namespace>/shaders/core/<name>.avsl}, addressed as {@code <namespace>:<name>}. */
@ChaosApi.Since("0.1.0")
public interface AvelCoreShaders {
    /** The {@code AvslUniforms} values of a shader, the same object on every call; every draw of the shader uses them. */
    AvelCoreUniforms uniforms(ResourceLocation shader);

    /** Starts a quad render type drawn with the shader; build it once and keep it. */
    AvelCoreRenderTypeBuilder renderType(ResourceLocation shader);
}
