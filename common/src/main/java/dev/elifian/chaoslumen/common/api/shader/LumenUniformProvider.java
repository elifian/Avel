package dev.elifian.chaoslumen.common.api.shader;

import org.joml.Matrix4fc;
import org.joml.Vector2fc;
import org.joml.Vector3fc;
import org.joml.Vector4fc;

/**
 * Supplies custom uniforms and samplers to pack programs. Declarations are loaded with the pack and values update once
 * per frame.
 */
public interface LumenUniformProvider {
    /** Unique id. */
    String id();

    /**
     * Prefix added to declared names, {@code <id>_} by default. An empty prefix publishes names that packs already
     * expect, such as uniforms of another mod's shader contract.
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

        /** Declares a 2D texture sampler; its texture id is set every frame through {@link Writer#sampler}. */
        void sampler2D(String name);

        /**
         * Declares a texture-buffer sampler ({@code samplerBuffer}, {@code isamplerBuffer} or {@code usamplerBuffer});
         * its texture id is set every frame through {@link Writer#sampler}.
         */
        void samplerBuffer(String name);
    }

    /** Receives the values of the declared uniforms, by name without the {@code <id>_} prefix. */
    interface Writer {
        void floatValue(String name, float value);

        void intValue(String name, int value);

        void vec2(String name, Vector2fc value);

        void vec3(String name, Vector3fc value);

        void vec4(String name, Vector4fc value);

        void mat4(String name, Matrix4fc value);

        /** Binds a GL texture id to a declared sampler; {@code 0} binds nothing. */
        void sampler(String name, int textureId);
    }
}
