package dev.elifian.avel.common.api.shader;

import dev.elifian.chaoslib.common.api.ChaosApi;
import org.joml.Matrix4fc;
import org.joml.Vector2fc;
import org.joml.Vector3fc;
import org.joml.Vector4fc;
//#if MC >= 26.3
//$$ import dev.elifian.chaoslib.common.engine.gpu.ChaosGpuTexture;
//#endif

/**
 * Supplies custom uniforms and samplers to pack programs. Declarations are loaded with the pack and values update once
 * per frame.
 */
@ChaosApi.Since("0.1.0")
public interface AvelUniformProvider {
    String id();

    /**
     * Prefix of declared names, the provider id plus an underscore by default. An empty prefix publishes names packs
     * already expect, such as uniforms of another mod's shader contract.
     */
    default String prefix() {
        return id() + "_";
    }

    /** Declares the uniforms; called once per pack load. */
    void declare(Declarations declarations);

    /** Writes the current values; called once per frame before pack passes. */
    void update(Writer writer, float partialTick);

    /** Receives the uniform declarations of a provider, by name without the prefix. */
    interface Declarations {
        void floatValue(String name);

        void intValue(String name);

        void vec2(String name);

        void vec3(String name);

        void vec4(String name);

        void mat4(String name);

        /** Declares a 2D texture sampler; its texture is set every frame through Writer.sampler. */
        void sampler2D(String name);

        /**
         * Declares a texture-buffer sampler (samplerBuffer, isamplerBuffer or usamplerBuffer);
         * its texture id is set every frame through Writer.sampler.
         */
        void samplerBuffer(String name);
    }

    /** Receives the values of the declared uniforms, by name without the <id>_ prefix. */
    interface Writer {
        void floatValue(String name, float value);

        void intValue(String name, int value);

        void vec2(String name, Vector2fc value);

        void vec3(String name, Vector3fc value);

        void vec4(String name, Vector4fc value);

        void mat4(String name, Matrix4fc value);

//#if MC >= 26.3
        //$$ /** Binds a texture to a declared sampler; null binds nothing. */
        //$$ void sampler(String name, ChaosGpuTexture texture);
//#else
        /** Binds a GL texture id to a declared sampler; 0 binds nothing. */
        void sampler(String name, int textureId);
//#endif
    }
}
