package dev.elifian.avel.common.runtime.uniform;

import dev.elifian.avel.common.api.shader.AvelUniformProvider.Declarations;
import dev.elifian.avel.common.shader.host.AvelHostUniform;
import java.util.List;

/** Declares a static uniform table, the one the AvelSL prelude lists, through a provider's declarations. */
public final class AvelUniformTables {
    private AvelUniformTables() {
    }

    public static void declare(Declarations declarations, List<AvelHostUniform> table) {
        for (AvelHostUniform uniform : table) {
            switch (uniform.storage()) {
                case FLOAT -> declarations.floatValue(uniform.name());
                case INT -> declarations.intValue(uniform.name());
                case VEC2 -> declarations.vec2(uniform.name());
                case VEC3 -> declarations.vec3(uniform.name());
                case VEC4 -> declarations.vec4(uniform.name());
                case MAT4 -> declarations.mat4(uniform.name());
                case SAMPLER_2D -> declarations.sampler2D(uniform.name());
                case SAMPLER_BUFFER -> declarations.samplerBuffer(uniform.name());
            }
        }
    }
}
